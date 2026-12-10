package com.example.game.physics

import com.example.game.math.MathUtil
import com.example.game.model.ControlInput
import com.example.game.model.VehicleBodyType
import com.example.game.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

/**
 * Realistic Off-Road Drivetrain, Engine Torque Curve, 6-Speed Automatic/Manual Gearbox,
 * Torque Converter, 4H/4L Transfer Case, Center Differential, and Lockable Front/Rear Differentials.
 *
 * Distributes engine torque across driven wheels based on:
 * - Engine ON/OFF state (cuts torque & drops RPM to 0 when stopped)
 * - RPM-dependent off-road torque curve & engine braking
 * - Real gear ratios with load-aware automatic shifting OR player-controlled Manual +/- shifting
 * - 4L Low-Range reduction gear (1.95x torque multiplication for steep rocks & deep mud)
 * - 2WD vs AWD vs full Front/Center/Rear Differential Lock
 * - Separate service brake vs guarded Reverse engagement preventing accidental reverse at speed
 */
class DrivetrainSystem {
    var engineRpm: Float = IDLE_RPM
        private set
    var gearIndex: Int = 1 // -1 = Reverse, 0 = Neutral, 1..6 = Forward gears
        private set
    var currentGearLabel: String = "1"
        private set

    private var shiftCooldown: Float = 0f
    private var shiftTorqueCut: Float = 0f
    private var reverseEngageBlend: Float = 0f
    private var forwardEngageBlend: Float = 1f

    // Reusable 4-wheel output torque array in Nm (zero per-step GC)
    val wheelDriveTorques = FloatArray(4)

    fun reset(engineRunning: Boolean = true) {
        engineRpm = if (engineRunning) IDLE_RPM else 0f
        gearIndex = 1
        currentGearLabel = "1"
        shiftCooldown = 0f
        shiftTorqueCut = 0f
        reverseEngageBlend = 0f
        forwardEngageBlend = 1f
        for (i in 0..3) wheelDriveTorques[i] = 0f
    }

    fun shiftUp() {
        gearIndex = (gearIndex + 1).coerceIn(-1, 6)
        shiftCooldown = 0.28f
        shiftTorqueCut = 0.08f
        updateGearLabel(0f, 0f, 0f, manualTransmission = true)
    }

    fun shiftDown() {
        gearIndex = (gearIndex - 1).coerceIn(-1, 6)
        shiftCooldown = 0.28f
        shiftTorqueCut = 0.08f
        updateGearLabel(0f, 0f, 0f, manualTransmission = true)
    }

    fun setGear(targetGear: Int) {
        gearIndex = targetGear.coerceIn(-1, 6)
        shiftCooldown = 0.22f
        updateGearLabel(0f, 0f, 0f, manualTransmission = true)
    }

    fun step(
        wheels: Array<WheelState>,
        spec: VehicleSpec,
        input: ControlInput,
        isAwd: Boolean,
        forwardSpeedMs: Float,
        dt: Float,
        diffLock: Boolean = false,
        lowRange: Boolean = false,
        engineRunning: Boolean = true,
        manualTransmission: Boolean = false
    ) {
        if (shiftCooldown > 0f) shiftCooldown = max(0f, shiftCooldown - dt)
        if (shiftTorqueCut > 0f) shiftTorqueCut = max(0f, shiftTorqueCut - dt)

        // Compute vehicle-calibrated final drive so 6th gear at 5700 RPM matches spec.maxSpeedKmh.
        // Engaging Low-Range (4L) multiplies final drive by 1.95x for massive crawling torque.
        val maxSpeedMs = spec.maxSpeedKmh / 3.6f
        val topWheelOmega = maxSpeedMs / spec.wheelRadius
        val redlineRadPerSec = 5700f * RPM_TO_RAD
        val baseFinalDrive = (redlineRadPerSec / max(1f, topWheelOmega)) / FORWARD_GEAR_RATIOS[5]
        val finalDrive = baseFinalDrive * if (lowRange) LOW_RANGE_MULTIPLIER else 1.0f

        // Calibrate peak crank torque from spec.engineTorque so 1st gear wheel force matches spec power
        val gear1BaseTotal = FORWARD_GEAR_RATIOS[0] * baseFinalDrive
        val peakCrankTorqueNm = (spec.engineTorque * spec.wheelRadius) / (gear1BaseTotal * DRIVETRAIN_EFFICIENCY)

        // Separate dedicated reverse input vs legacy combined brakeReverse input.
        // Dedicated brake (input.brake) NEVER engages reverse.
        // Dedicated reverse (input.reverse) smoothly waits until forward speed slows below 0.35 m/s
        // before selecting R, preventing abrupt directional jolts!
        val reverseRequest = max(input.reverse, input.brakeReverse)
        val wantsReverse = reverseRequest > 0.06f && forwardSpeedMs < 0.35f && input.throttle < 0.08f && input.brake < 0.08f
        val wantsForward = input.throttle > 0.05f && forwardSpeedMs > -0.35f

        if (!manualTransmission) {
            // 1A. Automatic gear selection (R / N / 1..6) with smooth directional synchronizer hysteresis
            if (wantsReverse) {
                if (gearIndex != -1) {
                    gearIndex = -1
                    shiftCooldown = 0.24f
                    reverseEngageBlend = 0f
                }
            } else if (gearIndex == -1 && (wantsForward || (forwardSpeedMs > -0.15f && reverseRequest < 0.05f))) {
                gearIndex = 1
                shiftCooldown = 0.24f
                forwardEngageBlend = 0f
            } else if (gearIndex == 0 && (wantsForward || forwardSpeedMs > 0.6f)) {
                gearIndex = 1
                shiftCooldown = 0.20f
                forwardEngageBlend = 0.25f
            }
        } else {
            // 1B. Manual transmission: allow dedicated reverse pedal to shift into R only when nearly stopped
            if (input.reverse > 0.08f && forwardSpeedMs < 0.35f && gearIndex != -1) {
                gearIndex = -1
                shiftCooldown = 0.24f
                reverseEngageBlend = 0f
            }
        }

        // Smooth directional engagement ramps so Forward <-> Reverse transitions feel silky, never jerky
        if (gearIndex == -1) {
            reverseEngageBlend = (reverseEngageBlend + dt * 4.8f).coerceAtMost(1f)
            forwardEngageBlend = 0f
        } else {
            forwardEngageBlend = (forwardEngageBlend + dt * 5.2f).coerceAtMost(1f)
            reverseEngageBlend = 0f
        }

        // Driven axle average wheel angular speed (rad/s)
        val frontAvgOmega = (wheels[0].angularVelRad + wheels[1].angularVelRad) * 0.5f
        val rearAvgOmega = (wheels[2].angularVelRad + wheels[3].angularVelRad) * 0.5f
        val drivenAvgOmega = if (isAwd) {
            frontAvgOmega * 0.45f + rearAvgOmega * 0.55f
        } else {
            rearAvgOmega
        }

        // Automatic upshift & downshift based on driven shaft RPM and throttle load
        if (!manualTransmission && gearIndex in 1..6 && shiftCooldown <= 0f) {
            val activeRatio = FORWARD_GEAR_RATIOS[gearIndex - 1] * finalDrive
            val shaftRpm = abs(drivenAvgOmega * activeRatio) * RAD_TO_RPM
            val upshiftRpm = MathUtil.lerp(3350f, 5250f, input.throttle)
            val downshiftRpm = MathUtil.lerp(1550f, 2550f, input.throttle)

            if (gearIndex < 6 && shaftRpm > upshiftRpm && forwardSpeedMs > 2.0f) {
                gearIndex++
                shiftCooldown = 0.38f
                shiftTorqueCut = 0.11f
            } else if (gearIndex > 1 && (shaftRpm < downshiftRpm || (input.throttle > 0.75f && shaftRpm < 2800f))) {
                gearIndex--
                shiftCooldown = 0.34f
                shiftTorqueCut = 0.08f
            }
        }

        updateGearLabel(forwardSpeedMs, input.throttle, reverseRequest, manualTransmission)

        // Engine OFF: spin down to 0 RPM and deliver zero drive torque
        if (!engineRunning) {
            engineRpm = MathUtil.damp(engineRpm, 0f, 7.5f, dt)
            if (engineRpm < 18f) engineRpm = 0f
            for (i in 0..3) {
                wheelDriveTorques[i] = 0f
                wheels[i].driveTorqueNm = 0f
            }
            return
        }

        // 2. Active gear ratio & torque converter RPM coupling
        val gearRatio = when {
            gearIndex == -1 -> REVERSE_GEAR_RATIO
            gearIndex in 1..6 -> FORWARD_GEAR_RATIOS[gearIndex - 1]
            else -> 0f
        }
        val totalRatio = gearRatio * finalDrive

        // Support simultaneous multitouch throttle + brake (trail braking / rock-crawl modulation)
        // and center-clutch handbrake decoupling (front axle can still pull lightly in AWD while rear locks)
        val brakeThrottleMod = 1f - input.brake.coerceIn(0f, 1f) * 0.45f
        val effectiveThrottle = when {
            gearIndex == -1 -> {
                val rawRev = if (manualTransmission) max(input.throttle, if (wantsReverse) reverseRequest else 0f)
                else if (wantsReverse) reverseRequest else 0f
                rawRev * reverseEngageBlend
            }
            gearIndex == 0 -> 0f
            input.handbrake -> if (isAwd) input.throttle * 0.40f else 0f
            else -> input.throttle * brakeThrottleMod * forwardEngageBlend
        }

        // Driven wheel RPM reflected to the transmission input shaft
        val transInputRpm = if (abs(totalRatio) > 0.01f) {
            max(0f, drivenAvgOmega * totalRatio * RAD_TO_RPM)
        } else {
            0f
        }

        // Torque converter stall RPM rises smoothly with throttle so climbing steep rocks has immediate torque
        val freeRevThrottle = if (gearIndex == 0) input.throttle else effectiveThrottle
        val stallRpm = IDLE_RPM + freeRevThrottle * 2150f
        val targetEngineRpm = MathUtil.clamp(
            max(transInputRpm, stallRpm),
            IDLE_RPM,
            REDLINE_RPM
        )
        val rpmResponse = if (targetEngineRpm > engineRpm) 9.5f else 5.8f
        engineRpm = MathUtil.damp(engineRpm, targetEngineRpm, rpmResponse, dt)

        // 3. Engine torque curve (broad torquey 4x4 curve + rev limiter + engine braking)
        val normTorque = evaluateTorqueCurve(engineRpm)
        val revLimiter = if (engineRpm > 5900f) {
            MathUtil.clamp((REDLINE_RPM - engineRpm) / 300f, 0f, 1f)
        } else {
            1f
        }
        val cutMult = if (shiftTorqueCut > 0f) 0.25f else 1.0f

        // Torque converter multiplication when engine spins faster than gearbox input shaft
        val slipRatio = if (engineRpm > IDLE_RPM + 80f) {
            MathUtil.clamp((engineRpm - transInputRpm) / engineRpm, 0f, 1f)
        } else {
            0f
        }
        val converterMult = 1f + slipRatio * 0.42f

        val crankTorqueNm = if (effectiveThrottle > 0.02f) {
            peakCrankTorqueNm * normTorque * effectiveThrottle * converterMult * revLimiter * cutMult
        } else {
            // Engine compression braking when coasting in gear (stronger in 4L for controlled descents)
            val brakeFactor = MathUtil.clamp((engineRpm - IDLE_RPM) / 3600f, 0f, 1f)
            -peakCrankTorqueNm * (if (lowRange) 0.34f else 0.24f) * brakeFactor
        }

        val totalOutputTorqueNm = crankTorqueNm * totalRatio * DRIVETRAIN_EFFICIENCY

        // 4. Center Transfer Case + Front/Rear Limited-Slip or Locked Differentials
        for (i in 0..3) wheelDriveTorques[i] = 0f

        if (abs(totalRatio) < 0.01f) return

        val baseAxleLsd = when (spec.bodyType) {
            VehicleBodyType.ROCK_CRAWLER -> 0.88f
            VehicleBodyType.OVERLAND_TRUCK -> 0.68f
            VehicleBodyType.EXPEDITION_SUV -> 0.60f
        }
        val axleLsdLocking = if (diffLock) 0.98f else baseAxleLsd

        if (isAwd) {
            if (input.handbrake) {
                // Center-clutch disconnect under handbrake: rear axle receives zero drive torque so rear wheels lock cleanly
                distributeAxleDifferential(
                    axleTorque = totalOutputTorqueNm * 0.55f,
                    left = wheels[0],
                    right = wheels[1],
                    lsdLockFactor = if (diffLock) 0.98f else axleLsdLocking * 0.85f,
                    maxBiasNm = abs(totalOutputTorqueNm * 0.55f) * 0.70f + 420f,
                    outTorques = wheelDriveTorques,
                    leftIdx = 0,
                    rightIdx = 1
                )
                wheelDriveTorques[2] = 0f
                wheelDriveTorques[3] = 0f
                wheels[2].driveTorqueNm = 0f
                wheels[3].driveTorqueNm = 0f
                return
            }

            val centerDiffDelta = (frontAvgOmega - rearAvgOmega) * (if (gearIndex == -1) -1f else 1f)
            val centerSensitivity = if (diffLock) 0.095f else 0.045f
            val centerMaxShift = if (diffLock) 0.42f else 0.32f
            val baseFront = if (diffLock) 0.50f else 0.45f
            val centerBiasShift = MathUtil.clamp(centerDiffDelta * centerSensitivity, -centerMaxShift, centerMaxShift)
            val frontShare = MathUtil.clamp(baseFront - centerBiasShift, 0.10f, 0.90f)
            val rearShare = 1f - frontShare

            val frontAxleTorque = totalOutputTorqueNm * frontShare
            val rearAxleTorque = totalOutputTorqueNm * rearShare

            distributeAxleDifferential(
                axleTorque = frontAxleTorque,
                left = wheels[0],
                right = wheels[1],
                lsdLockFactor = if (diffLock) 0.98f else axleLsdLocking * 0.85f,
                maxBiasNm = abs(frontAxleTorque) * (if (diffLock) 0.92f else 0.65f) + (if (diffLock) 850f else 420f),
                outTorques = wheelDriveTorques,
                leftIdx = 0,
                rightIdx = 1
            )
            distributeAxleDifferential(
                axleTorque = rearAxleTorque,
                left = wheels[2],
                right = wheels[3],
                lsdLockFactor = axleLsdLocking,
                maxBiasNm = abs(rearAxleTorque) * (if (diffLock) 0.94f else 0.72f) + (if (diffLock) 920f else 520f),
                outTorques = wheelDriveTorques,
                leftIdx = 2,
                rightIdx = 3
            )
        } else {
            // 2WD Rear-Wheel Drive with rear LSD or locked rear axle when Diff Lock is engaged
            if (input.handbrake) {
                wheelDriveTorques[2] = 0f
                wheelDriveTorques[3] = 0f
                wheels[2].driveTorqueNm = 0f
                wheels[3].driveTorqueNm = 0f
                return
            }
            distributeAxleDifferential(
                axleTorque = totalOutputTorqueNm,
                left = wheels[2],
                right = wheels[3],
                lsdLockFactor = if (diffLock) 0.96f else axleLsdLocking * 0.55f,
                maxBiasNm = abs(totalOutputTorqueNm) * (if (diffLock) 0.92f else 0.45f) + (if (diffLock) 820f else 260f),
                outTorques = wheelDriveTorques,
                leftIdx = 2,
                rightIdx = 3
            )
        }
    }

    private fun updateGearLabel(
        forwardSpeedMs: Float,
        throttle: Float,
        reverseRequest: Float,
        manualTransmission: Boolean = false
    ) {
        val isAutoNeutralDisplay = !manualTransmission &&
            abs(forwardSpeedMs) < 0.25f && throttle < 0.05f && reverseRequest < 0.05f && gearIndex != -1
        currentGearLabel = when {
            gearIndex == -1 -> "R"
            gearIndex == 0 || isAutoNeutralDisplay -> "N"
            else -> gearIndex.coerceIn(1, 6).toString()
        }
    }

    private fun distributeAxleDifferential(
        axleTorque: Float,
        left: WheelState,
        right: WheelState,
        lsdLockFactor: Float,
        maxBiasNm: Float,
        outTorques: FloatArray,
        leftIdx: Int,
        rightIdx: Int
    ) {
        val halfTorque = axleTorque * 0.5f

        val speedDiff = left.angularVelRad - right.angularVelRad
        val viscousTransfer = MathUtil.clamp(speedDiff * 145f * lsdLockFactor, -maxBiasNm, maxBiasNm)

        val loadSum = left.normalLoad + right.normalLoad
        val loadBiasFraction = if (loadSum > 100f) {
            ((left.normalLoad - right.normalLoad) / loadSum) * 0.35f * lsdLockFactor
        } else {
            0f
        }
        val torsenTransfer = axleTorque * loadBiasFraction

        val leftTorque = halfTorque - viscousTransfer + torsenTransfer
        val rightTorque = halfTorque + viscousTransfer - torsenTransfer

        outTorques[leftIdx] = leftTorque
        outTorques[rightIdx] = rightTorque
        left.driveTorqueNm = leftTorque
        right.driveTorqueNm = rightTorque
    }

    private fun evaluateTorqueCurve(rpm: Float): Float {
        return when {
            rpm < 1200f -> MathUtil.lerp(0.72f, 0.84f, (rpm - IDLE_RPM) / 380f)
            rpm < 2400f -> MathUtil.lerp(0.84f, 1.00f, (rpm - 1200f) / 1200f)
            rpm < 4200f -> 1.00f - 0.04f * ((rpm - 2400f) / 1800f)
            rpm < 5600f -> MathUtil.lerp(0.96f, 0.78f, (rpm - 4200f) / 1400f)
            else -> MathUtil.lerp(0.78f, 0.45f, (rpm - 5600f) / 600f)
        }
    }

    companion object {
        const val IDLE_RPM = 820f
        const val REDLINE_RPM = 6200f
        const val LOW_RANGE_MULTIPLIER = 1.95f
        private const val DRIVETRAIN_EFFICIENCY = 0.88f
        private const val RPM_TO_RAD = (2.0 * PI / 60.0).toFloat()
        private const val RAD_TO_RPM = (60.0 / (2.0 * PI)).toFloat()

        // 6-speed off-road gear ratios + Reverse
        private val FORWARD_GEAR_RATIOS = floatArrayOf(3.65f, 2.45f, 1.75f, 1.30f, 1.00f, 0.78f)
        private const val REVERSE_GEAR_RATIO = -3.35f
    }
}
