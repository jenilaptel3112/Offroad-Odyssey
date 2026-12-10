package com.example.game.physics

import com.example.game.math.MathUtil
import com.example.game.math.Quat
import com.example.game.math.Vec3
import com.example.game.model.TerrainType
import com.example.game.model.VehicleBodyType
import com.example.game.model.VehicleSpec
import com.example.game.world.SurfaceSample
import com.example.game.world.TerrainGenerator
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class WheelState(
    val index: Int,
    val isFront: Boolean,
    val isLeft: Boolean,
    val localAttach: Vec3,
    var currentLength: Float = 0.6f,
    var compression: Float = 0f,
    var prevCompression: Float = 0f,
    var grounded: Boolean = false,
    var springForce: Float = 0f,
    var normalLoad: Float = 0f,
    var sinkage: Float = 0f,
    var compressionVel: Float = 0f,
    val worldAttach: Vec3 = Vec3(),
    val worldHubPos: Vec3 = Vec3(),
    val contactPoint: Vec3 = Vec3(),
    val contactNormal: Vec3 = Vec3(0f, 1f, 0f),
    var terrainType: TerrainType = TerrainType.GRAVEL,
    var waterDepth: Float = 0f,
    var steerAngleRad: Float = 0f,
    var spinAngleRad: Float = 0f,
    var angularVelRad: Float = 0f,
    var slipIntensity: Float = 0f,
    var longSlipRatio: Float = 0f,
    var latSlipAngleRad: Float = 0f,
    var driveTorqueNm: Float = 0f,
    var brakeTorqueNm: Float = 0f
)

/**
 * Realistic 4-Corner Independent Off-Road Suspension System:
 * - Multi-point tire footprint sweep (leading, center, trailing contact probes along wheel heading)
 *   so tires climb over rocks, boulders, and bridge approaches smoothly.
 * - Soft-soil deformable tire sinkage in mud, sand, snow, and riverbeds modulated by load & wheelspin.
 * - Progressive coilover spring rate + asymmetric bump/rebound shock damping + hydraulic bump-stops.
 * - Independent front and rear anti-roll bars (sway bars) transferring vertical load left <-> right
 *   for authentic body roll, weight transfer, and rock-crawling articulation.
 */
class SuspensionSystem(spec: VehicleSpec) {
    val wheels: Array<WheelState> = createWheels(spec)

    // Reusable zero-GC scratch buffers for tire footprint sweeps & ARB force solving
    private val sampleC = SurfaceSample()
    private val sampleF = SurfaceSample()
    private val sampleR = SurfaceSample()
    private val scratchNormal = Vec3()
    private val scratchFwd = Vec3()
    private val scratchRight = Vec3()
    private val scratchUp = Vec3()
    private val scratchDown = Vec3()
    private val scratchOffsetWorld = Vec3()
    private val scratchProbeBase = Vec3()
    private val scratchRMount = Vec3()
    private val scratchCross = Vec3()
    private val scratchDir = Vec3()
    private val scratchFVec = Vec3()

    fun reconfigure(spec: VehicleSpec) {
        val fresh = createWheels(spec)
        for (i in 0..3) {
            wheels[i].localAttach.set(fresh[i].localAttach)
            wheels[i].currentLength = spec.suspensionRestLength
            wheels[i].compression = 0f
            wheels[i].prevCompression = 0f
            wheels[i].compressionVel = 0f
            wheels[i].springForce = 0f
            wheels[i].normalLoad = 0f
            wheels[i].sinkage = 0f
            wheels[i].angularVelRad = 0f
            wheels[i].slipIntensity = 0f
            wheels[i].longSlipRatio = 0f
            wheels[i].latSlipAngleRad = 0f
        }
    }

    fun resetState(spec: VehicleSpec) {
        for (w in wheels) {
            w.currentLength = spec.suspensionRestLength
            w.compression = 0f
            w.prevCompression = 0f
            w.compressionVel = 0f
            w.grounded = false
            w.springForce = 0f
            w.normalLoad = 0f
            w.sinkage = 0f
            w.steerAngleRad = 0f
            w.angularVelRad = 0f
            w.slipIntensity = 0f
            w.longSlipRatio = 0f
            w.latSlipAngleRad = 0f
            w.driveTorqueNm = 0f
            w.brakeTorqueNm = 0f
        }
    }

    private fun createWheels(spec: VehicleSpec): Array<WheelState> {
        val x = spec.trackHalf
        val z = spec.wheelbaseHalf
        val y = 0.24f // chassis coilover mount point height
        return arrayOf(
            WheelState(0, isFront = true, isLeft = true, localAttach = Vec3(-x, y, z)),
            WheelState(1, isFront = true, isLeft = false, localAttach = Vec3(x, y, z)),
            WheelState(2, isFront = false, isLeft = true, localAttach = Vec3(-x, y, -z)),
            WheelState(3, isFront = false, isLeft = false, localAttach = Vec3(x, y, -z))
        )
    }

    fun solveSuspension(
        pos: Vec3,
        rot: Quat,
        vel: Vec3,
        omega: Vec3,
        spec: VehicleSpec,
        terrain: TerrainGenerator,
        dt: Float,
        outForce: Vec3,
        outTorque: Vec3
    ) {
        rot.forwardInto(scratchFwd)
        rot.rightInto(scratchRight)
        rot.upInto(scratchUp)
        scratchDown.set(-scratchUp.x, -scratchUp.y, -scratchUp.z)

        val radius = spec.wheelRadius
        val restLen = spec.suspensionRestLength
        val minLen = 0.08f
        val maxRay = restLen + radius

        // First pass: individual wheel-ground contact sweep, soft-terrain sinkage, spring + shock damper
        for (w in wheels) {
            rot.rotateInto(w.localAttach, scratchOffsetWorld)
            w.worldAttach.setAdd(pos, scratchOffsetWorld)

            // Steered wheel heading in XZ for leading/trailing tire patch contact sweep
            val cosS = cos(w.steerAngleRad)
            val sinS = sin(w.steerAngleRad)
            val wheelFwdX = scratchFwd.x * cosS + scratchRight.x * sinS
            val wheelFwdZ = scratchFwd.z * cosS + scratchRight.z * sinS
            val wfLen = sqrt(wheelFwdX * wheelFwdX + wheelFwdZ * wheelFwdZ).coerceAtLeast(0.001f)
            val dirX = wheelFwdX / wfLen
            val dirZ = wheelFwdZ / wfLen

            // Center ray projection along suspension axis
            val curLenClamped = w.currentLength.coerceIn(minLen, restLen)
            scratchProbeBase.setAddScaled(w.worldAttach, scratchDown, curLenClamped)
            val cx = scratchProbeBase.x
            val cz = scratchProbeBase.z

            // 3-point tire footprint sweep: center, leading contact (+0.52R), trailing contact (-0.52R)
            val sweepOff = radius * 0.52f
            val profileDrop = radius - sqrt(max(0.0001f, radius * radius - sweepOff * sweepOff))

            terrain.sampleDriveSurfaceInto(cx, cz, sampleC)
            terrain.sampleDriveSurfaceInto(cx + dirX * sweepOff, cz + dirZ * sweepOff, sampleF)
            terrain.sampleDriveSurfaceInto(cx - dirX * sweepOff, cz - dirZ * sweepOff, sampleR)

            val yC = sampleC.height; val typeC = sampleC.type
            val yF = sampleF.height; val typeF = sampleF.type
            val yR = sampleR.height; val typeR = sampleR.type

            val effC = yC
            val effF = yF - profileDrop
            val effR = yR - profileDrop

            var effectiveSurfaceY = effC
            var contactX = cx
            var contactZ = cz
            var surfaceType = typeC
            if (effF > effectiveSurfaceY) {
                effectiveSurfaceY = effF
                contactX = cx + dirX * sweepOff
                contactZ = cz + dirZ * sweepOff
                surfaceType = typeF
            }
            if (effR > effectiveSurfaceY) {
                effectiveSurfaceY = effR
                contactX = cx - dirX * sweepOff
                contactZ = cz - dirZ * sweepOff
                surfaceType = typeR
            }

            // Compute terrain normal blended with tire-chord rock slope for tactile rock climbing
            terrain.sampleNormalInto(contactX, contactZ, scratchNormal)
            val chordSlope = (yF - yR) / (2f * sweepOff)
            if (surfaceType == TerrainType.ROCK) {
                val tx = -dirX * chordSlope * 0.45f
                val tz = -dirZ * chordSlope * 0.45f
                val tInv = 1f / sqrt(tx * tx + 1f + tz * tz)
                val bx = scratchNormal.x * 0.65f + tx * tInv * 0.35f
                val by = scratchNormal.y * 0.65f + tInv * 0.35f
                val bz = scratchNormal.z * 0.65f + tz * tInv * 0.35f
                val bInv = 1f / sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(0.0001f)
                scratchNormal.set(bx * bInv, by * bInv, bz * bInv)
            }

            w.terrainType = surfaceType
            w.waterDepth = max(0f, TerrainGenerator.WATER_LEVEL - yC)

            // Soft-soil tire sinkage: mud/sand/snow deform under normal load and wheelspin digging
            val targetSinkage = if (w.grounded) {
                val loadFactor = MathUtil.clamp(w.normalLoad / (spec.massKg * 3.0f), 0.35f, 1.45f)
                val digFactor = 1f + w.slipIntensity * 0.65f
                when (surfaceType) {
                    TerrainType.MUD -> min(0.16f, 0.085f * loadFactor * digFactor)
                    TerrainType.SAND -> min(0.085f, 0.045f * loadFactor * digFactor)
                    TerrainType.SNOW -> min(0.10f, 0.055f * loadFactor * digFactor)
                    TerrainType.WATER -> min(0.07f, 0.038f * loadFactor)
                    TerrainType.GRASS -> 0.014f * loadFactor
                    TerrainType.GRAVEL -> 0.010f * loadFactor
                    TerrainType.ROCK, TerrainType.WOOD_BRIDGE -> 0f
                }
            } else {
                0f
            }
            w.sinkage = MathUtil.damp(w.sinkage, targetSinkage, if (targetSinkage > w.sinkage) 4.2f else 9.0f, dt)

            val deformableSurfaceY = effectiveSurfaceY - w.sinkage
            val attachHeightAboveGround = w.worldAttach.y - deformableSurfaceY
            val cosUp = max(0.30f, scratchUp.y)
            val projectedDist = attachHeightAboveGround / cosUp

            w.prevCompression = w.compression

            if (projectedDist < maxRay && scratchUp.y > 0.14f) {
                w.grounded = true
                val targetLen = MathUtil.clamp(projectedDist - radius, minLen, restLen)
                val rawGeomVel = (w.currentLength - targetLen) / max(0.0005f, dt)
                w.currentLength = targetLen
                val stroke = restLen - targetLen
                w.compression = stroke / restLen

                scratchRMount.setSub(w.worldAttach, pos)
                scratchCross.setCross(omega, scratchRMount)
                val mvx = vel.x + scratchCross.x
                val mvy = vel.y + scratchCross.y
                val mvz = vel.z + scratchCross.z
                val chassisCompVel = -(mvx * scratchUp.x + mvy * scratchUp.y + mvz * scratchUp.z)
                val clampedGeomVel = MathUtil.clamp(rawGeomVel, -4.5f, 4.5f)
                val compVel = chassisCompVel * 0.68f + clampedGeomVel * 0.32f
                w.compressionVel = compVel

                val progressiveStiffness = spec.suspensionStiffness * (1f + 0.42f * w.compression * w.compression)
                val springPart = stroke * progressiveStiffness
                val damperCoeff = if (compVel >= 0f) {
                    spec.suspensionDamping * 0.82f
                } else {
                    spec.suspensionDamping * 1.24f
                }
                val damperPart = compVel * damperCoeff

                val bumpStop = if (w.compression > 0.78f) {
                    val over = (w.compression - 0.78f) / 0.22f
                    val bumpSpring = over * over * spec.suspensionStiffness * restLen * 1.35f
                    val bumpDamp = max(0f, compVel) * spec.suspensionDamping * 1.15f * over
                    bumpSpring + bumpDamp
                } else {
                    0f
                }

                val surfaceCushion = when (surfaceType) {
                    TerrainType.MUD, TerrainType.SNOW -> 0.90f
                    TerrainType.SAND -> 0.94f
                    else -> 1.0f
                }

                val maxCornerForce = spec.massKg * 28f
                val forceMag = MathUtil.clamp((springPart + damperPart + bumpStop) * surfaceCushion, 0f, maxCornerForce)
                w.springForce = forceMag
                w.contactPoint.set(contactX, deformableSurfaceY, contactZ)
                w.contactNormal.set(scratchNormal)
                w.worldHubPos.setAddScaled(w.worldAttach, scratchDown, targetLen)
            } else {
                w.grounded = false
                w.currentLength = MathUtil.damp(w.currentLength, restLen, 9.5f, dt)
                w.compression = 0f
                w.compressionVel = 0f
                w.springForce = 0f
                w.contactPoint.set(cx, effectiveSurfaceY, cz)
                w.contactNormal.set(scratchNormal)
                w.worldHubPos.setAddScaled(w.worldAttach, scratchDown, w.currentLength)
            }
        }

        // Second pass: Independent Front & Rear Anti-Roll Bars (Sway Bars)
        val arbScale = when (spec.bodyType) {
            VehicleBodyType.ROCK_CRAWLER -> 0.34f
            VehicleBodyType.OVERLAND_TRUCK -> 0.62f
            VehicleBodyType.EXPEDITION_SUV -> 0.56f
        }
        val frontArbStiffness = spec.suspensionStiffness * arbScale * 0.24f * restLen
        val rearArbStiffness = spec.suspensionStiffness * arbScale * 0.20f * restLen

        applyAxleForcesWithArb(wheels[0], wheels[1], frontArbStiffness, pos, scratchUp, outForce, outTorque)
        applyAxleForcesWithArb(wheels[2], wheels[3], rearArbStiffness, pos, scratchUp, outForce, outTorque)
    }

    private fun applyAxleForcesWithArb(
        left: WheelState,
        right: WheelState,
        arbStiffness: Float,
        pos: Vec3,
        chassisUp: Vec3,
        outForce: Vec3,
        outTorque: Vec3
    ) {
        val travelDiff = left.compression - right.compression
        val arbForce = travelDiff * arbStiffness

        val leftLoad = if (left.grounded) max(0f, left.springForce + arbForce) else 0f
        val rightLoad = if (right.grounded) max(0f, right.springForce - arbForce) else 0f

        left.normalLoad = leftLoad
        right.normalLoad = rightLoad

        if (left.grounded && leftLoad > 0.1f) {
            scratchDir.set(
                chassisUp.x + (left.contactNormal.x - chassisUp.x) * 0.42f,
                chassisUp.y + (left.contactNormal.y - chassisUp.y) * 0.42f,
                chassisUp.z + (left.contactNormal.z - chassisUp.z) * 0.42f
            ).normalizeInPlace()
            scratchFVec.setScale(scratchDir, leftLoad)
            outForce.addScaled(scratchFVec, 1f)
            scratchRMount.setSub(left.worldAttach, pos)
            outTorque.addCrossScaled(scratchRMount, scratchFVec, 1f)
        }
        if (right.grounded && rightLoad > 0.1f) {
            scratchDir.set(
                chassisUp.x + (right.contactNormal.x - chassisUp.x) * 0.42f,
                chassisUp.y + (right.contactNormal.y - chassisUp.y) * 0.42f,
                chassisUp.z + (right.contactNormal.z - chassisUp.z) * 0.42f
            ).normalizeInPlace()
            scratchFVec.setScale(scratchDir, rightLoad)
            outForce.addScaled(scratchFVec, 1f)
            scratchRMount.setSub(right.worldAttach, pos)
            outTorque.addCrossScaled(scratchRMount, scratchFVec, 1f)
        }
    }
}
