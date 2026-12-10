package com.example.game.physics

import com.example.game.math.MathUtil
import com.example.game.math.Quat
import com.example.game.math.Vec3
import com.example.game.model.ControlInput
import com.example.game.model.TerrainType
import com.example.game.model.VehicleSpec
import com.example.game.world.WeatherSystem
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pacejka-Inspired Combined-Slip Off-Road Tire & Steering Physics System:
 * - Ackermann front steering geometry with speed-sensitive steering curve.
 * - Per-wheel rotational inertia integration coupled to DrivetrainSystem engine/differential torques.
 * - Realistic hydraulic service brake bias (65% front / 35% rear) + rear locking handbrake.
 * - Combined longitudinal slip ratio & lateral slip angle friction ellipse with load sensitivity.
 * - Distinct terrain traction, peak slip curves, rolling/plowing drag, and deep mud/water resistance.
 * - Physical contact lever-arm torque generation producing natural squat, nose-dive, and body roll.
 */
class WheelSystem {

    private data class SurfaceTireProfile(
        val bLong: Float,        // Pacejka longitudinal stiffness
        val cLong: Float,        // Pacejka longitudinal shape
        val eLong: Float,        // Pacejka longitudinal curvature
        val bLat: Float,         // Pacejka lateral stiffness
        val cLat: Float,         // Pacejka lateral shape
        val peakSlipRatio: Float,
        val peakSlipAngleRad: Float,
        val rollingCoeff: Float,
        val sinkPlowDrag: Float  // Extra viscous/plowing drag per meter of sinkage
    )

    private val profileBridge = SurfaceTireProfile(11.5f, 1.45f, 0.35f, 9.8f, 1.40f, 0.12f, 0.16f, 0.016f, 0f)
    private val profileRock = SurfaceTireProfile(10.8f, 1.48f, 0.30f, 9.4f, 1.42f, 0.13f, 0.17f, 0.022f, 0f)
    private val profileGrass = SurfaceTireProfile(9.2f, 1.42f, 0.42f, 7.8f, 1.38f, 0.15f, 0.21f, 0.036f, 420f)
    private val profileGravel = SurfaceTireProfile(8.2f, 1.40f, 0.48f, 6.8f, 1.35f, 0.18f, 0.24f, 0.044f, 550f)
    private val profileSand = SurfaceTireProfile(6.4f, 1.32f, 0.52f, 5.4f, 1.30f, 0.22f, 0.28f, 0.088f, 1950f)
    private val profileMud = SurfaceTireProfile(5.0f, 1.28f, 0.58f, 4.4f, 1.25f, 0.28f, 0.33f, 0.135f, 3400f)
    private val profileWater = SurfaceTireProfile(5.6f, 1.30f, 0.55f, 4.8f, 1.28f, 0.24f, 0.30f, 0.095f, 2100f)
    private val profileSnow = SurfaceTireProfile(4.6f, 1.25f, 0.62f, 4.0f, 1.22f, 0.20f, 0.32f, 0.068f, 1500f)

    private fun profileFor(type: TerrainType): SurfaceTireProfile = when (type) {
        TerrainType.WOOD_BRIDGE -> profileBridge
        TerrainType.ROCK -> profileRock
        TerrainType.GRASS -> profileGrass
        TerrainType.GRAVEL -> profileGravel
        TerrainType.SAND -> profileSand
        TerrainType.MUD -> profileMud
        TerrainType.WATER -> profileWater
        TerrainType.SNOW -> profileSnow
    }

    // Reusable zero-GC scratch vectors for hot tire-force loop
    private val scratchChassisFwd = Vec3()
    private val scratchChassisRight = Vec3()
    private val scratchChassisUp = Vec3()
    private val scratchWheelFwd = Vec3()
    private val scratchWheelRight = Vec3()
    private val scratchRContact = Vec3()
    private val scratchCross = Vec3()
    private val scratchLongVec = Vec3()
    private val scratchLatVec = Vec3()
    private val scratchAttachOffset = Vec3()
    private val scratchArm = Vec3()

    private fun pacejka(x: Float, b: Float, c: Float, e: Float): Float {
        val bx = b * x
        return sin(c * atan(bx - e * (bx - atan(bx))))
    }

    fun applyWheelForces(
        wheels: Array<WheelState>,
        pos: Vec3,
        rot: Quat,
        vel: Vec3,
        omega: Vec3,
        spec: VehicleSpec,
        input: ControlInput,
        drivetrain: DrivetrainSystem,
        isAwd: Boolean,
        weather: WeatherSystem,
        forwardSpeed: Float,
        dt: Float,
        outForce: Vec3,
        outTorque: Vec3,
        steeringSensitivity: Float = 1.0f
    ) {
        rot.forwardInto(scratchChassisFwd)
        rot.rightInto(scratchChassisRight)
        rot.upInto(scratchChassisUp)
        val weatherGrip = weather.surfaceGripMultiplier()
        val radius = spec.wheelRadius

        // Effective wheel + halfshaft rotational inertia (kg*m^2)
        val wheelInertia = (2.1f + spec.massKg * 0.00045f) * (radius / 0.48f) * (radius / 0.48f)

        // Speed-sensitive Ackermann steering geometry (crisp tight low-speed lock, planted high-speed precision)
        val speedFactor = MathUtil.clamp(abs(forwardSpeed) / 26f, 0f, 1f)
        val maxCenterSteer = MathUtil.lerp(0.62f, 0.24f, speedFactor)
        val centerSteerTarget = input.steer * maxCenterSteer

        val wheelbase = spec.wheelbaseHalf * 2f
        val track = spec.trackHalf * 2f
        var targetLeftSteer = 0f
        var targetRightSteer = 0f
        if (abs(centerSteerTarget) > 0.002f) {
            val turnRadius = wheelbase / tan(abs(centerSteerTarget))
            val innerAngle = atan(wheelbase / max(0.8f, turnRadius - track * 0.5f))
            val outerAngle = atan(wheelbase / (turnRadius + track * 0.5f))
            if (centerSteerTarget > 0f) {
                targetRightSteer = min(0.68f, innerAngle)
                targetLeftSteer = min(0.62f, outerAngle)
            } else {
                targetLeftSteer = -min(0.68f, innerAngle)
                targetRightSteer = -min(0.62f, outerAngle)
            }
        }

        // Hydraulic service brake vs guarded directional transitions:
        // - Dedicated brake pedal ALWAYS applies progressive service brakes (never engages reverse)
        // - Dedicated reverse pedal smoothly brakes the vehicle down to < 0.35 m/s before selecting R
        // - Pressing throttle while rolling backward in R smoothly brakes before engaging 1st gear
        // - Legacy brakeReverse continues working seamlessly for keyboard & tests
        val legacyBraking = if (input.brakeReverse > 0.05f && drivetrain.gearIndex != -1) input.brakeReverse else 0f
        val reverseGuardBrake = if (input.reverse > 0.05f && forwardSpeed > 0.32f) input.reverse * 0.95f else 0f
        val forwardGuardBrake = if (input.throttle > 0.05f && forwardSpeed < -0.35f && drivetrain.gearIndex == -1) {
            input.throttle * 0.90f
        } else {
            0f
        }
        val serviceBrakeInput = max(
            input.brake,
            max(legacyBraking, max(reverseGuardBrake, forwardGuardBrake))
        ).coerceIn(0f, 1f)
        val isServiceBraking = serviceBrakeInput > 0.04f
        val maxServiceBrakeTorqueTotal = spec.massKg * 10.4f * radius

        val sensClamped = steeringSensitivity.coerceIn(0.5f, 1.8f)

        for (i in 0..3) {
            val w = wheels[i]

            // Smooth Ackermann steering actuator with sensitivity-scaled turn-in & natural caster self-centering
            w.steerAngleRad = if (w.isFront) {
                val target = if (w.isLeft) targetLeftSteer else targetRightSteer
                val centering = abs(target) < abs(w.steerAngleRad) || (target * w.steerAngleRad < 0f)
                val actRate = if (centering) {
                    16.5f + speedFactor * 4.5f
                } else {
                    (11.5f * sensClamped).coerceIn(7.5f, 19.5f)
                }
                MathUtil.damp(w.steerAngleRad, target, actRate, dt)
            } else {
                0f
            }

            val driveTorque = drivetrain.wheelDriveTorques[i]
            val isPowered = isAwd || !w.isFront

            // Hydraulic brake torque (68% front / 32% rear bias -> authentic braking nose-dive!)
            val serviceBrakeShare = if (w.isFront) 0.34f else 0.16f
            var brakeTorque = if (isServiceBraking) {
                maxServiceBrakeTorqueTotal * serviceBrakeShare * serviceBrakeInput
            } else {
                0f
            }
            if (input.handbrake && !w.isFront) {
                // Decisive rear mechanical parking/drift brake lock
                brakeTorque = max(brakeTorque, spec.massKg * 7.4f * radius)
            }
            w.brakeTorqueNm = brakeTorque

            // Airborne wheel: spins freely under drivetrain & brake torques
            if (!w.grounded || w.normalLoad <= 1f) {
                val netAirTorque = if (isPowered) driveTorque else 0f
                var newOmega = w.angularVelRad + (netAirTorque / wheelInertia) * dt
                val airDrag = (brakeTorque + 18f) / wheelInertia * dt
                if (abs(newOmega) <= airDrag) {
                    newOmega = 0f
                } else {
                    newOmega -= sign(newOmega) * airDrag
                }
                w.angularVelRad = MathUtil.clamp(newOmega, -72f, 92f)
                w.spinAngleRad += w.angularVelRad * dt
                w.longSlipRatio = 0f
                w.latSlipAngleRad = 0f
                w.slipIntensity = if (abs(w.angularVelRad) > 12f) 0.35f else 0f
                continue
            }

            // Steered wheel basis vectors projected onto ground contact tangent plane (zero allocation)
            val cosS = cos(w.steerAngleRad)
            val sinS = sin(w.steerAngleRad)
            val rawFwdX = scratchChassisFwd.x * cosS + scratchChassisRight.x * sinS
            val rawFwdY = scratchChassisFwd.y * cosS + scratchChassisRight.y * sinS
            val rawFwdZ = scratchChassisFwd.z * cosS + scratchChassisRight.z * sinS
            val cn = w.contactNormal
            val fwdDotN = rawFwdX * cn.x + rawFwdY * cn.y + rawFwdZ * cn.z
            scratchWheelFwd.set(
                rawFwdX - cn.x * fwdDotN,
                rawFwdY - cn.y * fwdDotN,
                rawFwdZ - cn.z * fwdDotN
            ).normalizeInPlace()

            scratchWheelRight.setCross(cn, scratchWheelFwd).normalizeInPlace()
            scratchWheelRight.x = -scratchWheelRight.x
            scratchWheelRight.y = -scratchWheelRight.y
            scratchWheelRight.z = -scratchWheelRight.z
            val expRightX = scratchChassisRight.x * cosS - scratchChassisFwd.x * sinS
            val expRightY = scratchChassisRight.y * cosS - scratchChassisFwd.y * sinS
            val expRightZ = scratchChassisRight.z * cosS - scratchChassisFwd.z * sinS
            if (scratchWheelRight.x * expRightX + scratchWheelRight.y * expRightY + scratchWheelRight.z * expRightZ < 0f) {
                scratchWheelRight.x = -scratchWheelRight.x
                scratchWheelRight.y = -scratchWheelRight.y
                scratchWheelRight.z = -scratchWheelRight.z
            }

            // Contact patch linear velocity
            scratchRContact.setSub(w.contactPoint, pos)
            scratchCross.setCross(omega, scratchRContact)
            val pvx = vel.x + scratchCross.x
            val pvy = vel.y + scratchCross.y
            val pvz = vel.z + scratchCross.z
            val vLong = pvx * scratchWheelFwd.x + pvy * scratchWheelFwd.y + pvz * scratchWheelFwd.z
            val vLat = pvx * scratchWheelRight.x + pvy * scratchWheelRight.y + pvz * scratchWheelRight.z

            val surface = w.terrainType
            val prof = profileFor(surface)

            val refCornerLoad = spec.massKg * 2.8f
            val loadRatio = MathUtil.clamp(w.normalLoad / max(1f, refCornerLoad), 0.1f, 2.6f)
            val loadSensitivity = MathUtil.clamp(1.06f - 0.075f * loadRatio, 0.84f, 1.06f)

            val wetPenalty = when (surface) {
                TerrainType.MUD -> 1f - weather.wetness * 0.16f
                TerrainType.ROCK, TerrainType.WOOD_BRIDGE -> 1f - weather.wetness * 0.12f
                else -> weatherGrip
            }
            val effectiveMu = surface.grip * spec.gripBonus * wetPenalty * loadSensitivity * 1.16f
            val peakTireForce = w.normalLoad * effectiveMu

            // 1. Advance wheel angular velocity tentatively by drive torque before ground reaction
            val syncOmega = vLong / radius
            val driveDelta = (if (isPowered) driveTorque else 0f) / wheelInertia * dt
            var omegaTrial = w.angularVelRad + driveDelta

            val absScale = if (isServiceBraking && !(input.handbrake && !w.isFront) && abs(vLong) > 2.2f) {
                if (w.longSlipRatio < -prof.peakSlipRatio * 1.45f) 0.58f else 1.0f
            } else {
                1.0f
            }
            val effectiveBrakeTorque = brakeTorque * absScale

            if (effectiveBrakeTorque > 0.1f) {
                val brakeDelta = (effectiveBrakeTorque / wheelInertia) * dt
                if (abs(omegaTrial) <= brakeDelta) {
                    omegaTrial = 0f
                } else {
                    omegaTrial -= sign(omegaTrial) * brakeDelta
                }
            }

            // 2. Longitudinal slip ratio (kappa) & lateral slip angle (alpha)
            val vLongRef = max(abs(vLong), 1.65f)
            val vLatRef = max(abs(vLong), 1.35f)
            val kappa = MathUtil.clamp((omegaTrial * radius - vLong) / vLongRef, -2.0f, 2.0f)
            val alpha = atan2(vLat, vLatRef)
            w.longSlipRatio = kappa
            w.latSlipAngleRad = alpha

            // 3. Combined-slip Pacejka friction ellipse
            val normLong = kappa / prof.peakSlipRatio
            val normLat = alpha / prof.peakSlipAngleRad
            val combinedSlip = hypot(normLong, normLat)

            var longForce: Float
            var latForce: Float

            if (combinedSlip > 0.0005f) {
                val longWeight = abs(normLong) / combinedSlip
                val latWeight = abs(normLat) / combinedSlip
                val bEff = prof.bLong * longWeight + prof.bLat * latWeight
                val cEff = prof.cLong * longWeight + prof.cLat * latWeight
                val eEff = prof.eLong * longWeight + 0.35f * latWeight

                val scaledSlip = combinedSlip * (prof.peakSlipRatio * longWeight + prof.peakSlipAngleRad * latWeight)
                val muCurve = pacejka(scaledSlip, bEff, cEff, eEff)
                val totalFrictionMag = peakTireForce * muCurve

                longForce = totalFrictionMag * (normLong / combinedSlip)
                latForce = -totalFrictionMag * (normLat / combinedSlip)
            } else {
                longForce = 0f
                latForce = 0f
            }

            if (input.handbrake && !w.isFront) {
                // Kinetic sliding friction when rear wheels lock at speed:
                // Keep decisive longitudinal sliding deceleration while reducing lateral grip
                // for authentic handbrake turns / controlled oversteer!
                val slideRetention = when (surface) {
                    TerrainType.ROCK, TerrainType.WOOD_BRIDGE -> 0.32f
                    else -> 0.26f
                }
                latForce *= if (abs(vLong) > 1.4f) slideRetention else 0.78f
                if (abs(vLong) > 0.5f) {
                    val lockedSlideDrag = -sign(vLong) * peakTireForce * 0.82f
                    if (abs(lockedSlideDrag) > abs(longForce)) {
                        longForce = lockedSlideDrag
                    }
                }
            }

            val cornerMass = spec.massKg * 0.25f
            val holdThreshold = if (input.handbrake && !w.isFront) 2.2f else 1.65f
            if (brakeTorque > 20f && abs(vLong) < holdThreshold) {
                val maxHoldForce = min(peakTireForce * 0.98f, brakeTorque / radius)
                val stopGain = if (input.handbrake && !w.isFront) 0.65f else 0.48f
                val stopForce = -vLong * cornerMass / max(0.004f, dt) * stopGain
                val holdForce = MathUtil.clamp(stopForce, -maxHoldForce, maxHoldForce)
                if (abs(holdForce) > abs(longForce)) {
                    longForce = holdForce
                }
            }

            if (abs(vLat) < 1.2f) {
                val maxNoFlipLat = abs(vLat) * cornerMass / max(0.004f, dt) * 0.55f + peakTireForce * 0.18f
                latForce = MathUtil.clamp(latForce, -maxNoFlipLat, maxNoFlipLat)
            }

            // 4. Rolling resistance, mud/sand/snow sinkage plowing drag & water wading tire drag
            val rollingMag = w.normalLoad * prof.rollingCoeff
            val rollingDrag = if (abs(vLong) > 0.05f) {
                -sign(vLong) * min(rollingMag, abs(vLong) * 1400f)
            } else {
                0f
            }
            val sinkPlowForce = -vLong * w.sinkage * prof.sinkPlowDrag
            val waterTireDrag = if (w.waterDepth > 0.04f) {
                -vLong * w.waterDepth * (480f + abs(vLong) * 95f)
            } else {
                0f
            }
            val lateralSinkDrag = -vLat * w.sinkage * prof.sinkPlowDrag * 0.42f

            val totalLongForce = longForce + rollingDrag + sinkPlowForce + waterTireDrag
            val totalLatForce = latForce + lateralSinkDrag

            // 5. Semi-implicit wheel angular velocity update
            val groundReactionDelta = (longForce * radius / wheelInertia) * dt
            var finalOmega = omegaTrial - groundReactionDelta

            if ((omegaTrial > syncOmega && finalOmega < syncOmega) ||
                (omegaTrial < syncOmega && finalOmega > syncOmega)
            ) {
                finalOmega = syncOmega
            }
            if (input.handbrake && !w.isFront) {
                finalOmega = MathUtil.damp(finalOmega, 0f, 38f, dt)
            }
            w.angularVelRad = MathUtil.clamp(finalOmega, -68f, 96f)
            w.spinAngleRad += w.angularVelRad * dt

            // 6. Compute slip intensity for audio & particles
            val excessSlip = MathUtil.clamp((combinedSlip - 0.55f) / 1.45f, 0f, 1f)
            val spinVelDiff = abs(w.angularVelRad * radius - vLong)
            val spinSlip = MathUtil.clamp(spinVelDiff / 7.5f, 0f, 1f)
            w.slipIntensity = MathUtil.clamp(max(excessSlip, spinSlip), 0f, 1f)

            // 7. Apply linear tire forces & physically accurate weight-transfer torques (zero allocation)
            scratchLongVec.setScale(scratchWheelFwd, totalLongForce)
            scratchLatVec.setScale(scratchWheelRight, totalLatForce)
            outForce.x += scratchLongVec.x + scratchLatVec.x
            outForce.y += scratchLongVec.y + scratchLatVec.y
            outForce.z += scratchLongVec.z + scratchLatVec.z

            scratchAttachOffset.setSub(w.worldAttach, pos)
            // Physical CG-to-contact-patch lever arms generate real acceleration squat, braking nose-dive, & cornering roll
            scratchArm.setAddScaled(scratchAttachOffset, scratchChassisUp, -1.04f)
            outTorque.addCrossScaled(scratchArm, scratchLongVec, 1f)
            scratchArm.setAddScaled(scratchAttachOffset, scratchChassisUp, -0.70f)
            outTorque.addCrossScaled(scratchArm, scratchLatVec, 1f)
        }

        // Subtle high-speed trail yaw stability assist (automatically disengages during handbrake slides)
        if (!input.handbrake && abs(forwardSpeed) > 5.0f) {
            val groundedCount = wheels.count { it.grounded }
            if (groundedCount >= 3) {
                val desiredYaw = input.steer * (forwardSpeed / max(3.5f, spec.wheelbaseHalf * 2.2f)) * 0.42f
                val yawError = omega.y - desiredYaw
                val stabGain = spec.massKg * MathUtil.clamp((abs(forwardSpeed) - 5.0f) / 14f, 0f, 1f) * 0.52f
                outTorque.y -= yawError * stabGain
            }
        }
    }
}
