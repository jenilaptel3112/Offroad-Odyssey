package com.example

import com.example.game.camera.CameraController
import com.example.game.model.CameraMode
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.ScreenMode
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Comprehensive verification of Offroad Odyssey's driving feel physics,
 * configurable steering sensitivity, progressive acceleration/braking,
 * smooth reverse transitions, handbrake oversteer & hill-hold, simultaneous
 * multitouch steer+gas+brake handling, and subtle physics-driven camera follow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DrivingFeelTest {

    private fun createSettledVehicle(): Triple<TerrainGenerator, WeatherSystem, VehiclePhysics> {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val vehicle = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        val idle = ControlInput()
        repeat(90) { vehicle.step(1f / 60f, idle, weather, false) }
        return Triple(terrain, weather, vehicle)
    }

    private fun headingRad(vehicle: VehiclePhysics): Float {
        val fwd = vehicle.orientation.forward()
        return atan2(fwd.x, fwd.z)
    }

    private fun angleDeltaAbs(a: Float, b: Float): Float {
        var d = a - b
        while (d > PI) d -= (2.0 * PI).toFloat()
        while (d < -PI) d += (2.0 * PI).toFloat()
        return abs(d)
    }

    @Test
    fun progressiveAcceleration_rampsSmoothlyAndSquatsChassisPhysically() {
        val (_, weather, vehicle) = createSettledVehicle()
        val fullGas = ControlInput(throttle = 1f)

        // Single frame of full throttle should ramp progressively, not snap instantly to 1.0
        vehicle.step(1f / 60f, fullGas, weather, false)
        val earlyThrottle = vehicle.conditionedThrottle
        assertTrue(
            "Throttle should engage immediately above dead floor yet ramp progressively (got $earlyThrottle)",
            earlyThrottle in 0.22f..0.65f
        )

        // Continue accelerating and verify smooth ramp toward full throttle + real rear squat load transfer
        var maxRearWeightBias = 0f
        repeat(80) {
            vehicle.step(1f / 60f, fullGas, weather, false)
            val frontLoad = vehicle.suspension.wheels[0].normalLoad + vehicle.suspension.wheels[1].normalLoad
            val rearLoad = vehicle.suspension.wheels[2].normalLoad + vehicle.suspension.wheels[3].normalLoad
            if (rearLoad - frontLoad > maxRearWeightBias) {
                maxRearWeightBias = rearLoad - frontLoad
            }
        }
        assertTrue("Conditioned throttle should reach near-full output (got ${vehicle.conditionedThrottle})", vehicle.conditionedThrottle > 0.92f)
        assertTrue("Vehicle should accelerate briskly (got ${vehicle.speedKmh} km/h)", vehicle.speedKmh > 18f)
        assertTrue("Acceleration should produce real positive longitudinal acceleration (got ${vehicle.longitudinalAccelMs2})", vehicle.longitudinalAccelMs2 > 0.5f)
        assertTrue("Physical acceleration should transfer weight rearward (squat bias=$maxRearWeightBias N)", maxRearWeightBias > 500f)
    }

    @Test
    fun realisticBraking_rampsProgressivelyAndTransfersWeightForward() {
        val (_, weather, vehicle) = createSettledVehicle()
        val gas = ControlInput(throttle = 1f)
        repeat(140) { vehicle.step(1f / 60f, gas, weather, false) }
        val speedBeforeBrake = vehicle.forwardSpeedMs
        assertTrue("Expected forward cruise speed > 7 m/s (got $speedBeforeBrake)", speedBeforeBrake > 7f)

        val brake = ControlInput(brake = 1f)
        vehicle.step(1f / 60f, brake, weather, false)
        val firstBrakePressure = vehicle.conditionedBrake
        assertTrue(
            "Hydraulic brake should bite smoothly on first frame rather than snapping to 1.0 (got $firstBrakePressure)",
            firstBrakePressure in 0.25f..0.70f
        )

        var maxFrontWeightBias = 0f
        repeat(90) {
            vehicle.step(1f / 60f, brake, weather, false)
            val frontLoad = vehicle.suspension.wheels[0].normalLoad + vehicle.suspension.wheels[1].normalLoad
            val rearLoad = vehicle.suspension.wheels[2].normalLoad + vehicle.suspension.wheels[3].normalLoad
            if (frontLoad - rearLoad > maxFrontWeightBias) {
                maxFrontWeightBias = frontLoad - rearLoad
            }
        }

        assertTrue("Braking must transfer weight to front axle (nose-dive bias=$maxFrontWeightBias N)", maxFrontWeightBias > 800f)
        assertTrue("Vehicle should slow down decisively (before=$speedBeforeBrake, after=${vehicle.forwardSpeedMs})", vehicle.forwardSpeedMs < speedBeforeBrake * 0.35f)
        assertTrue("Service brake must never engage Reverse gear (gear=${vehicle.currentGear})", vehicle.currentGear != "R")
    }

    @Test
    fun smoothReverseTransitions_brakeBeforeReversingAndSmoothlyResumeForward() {
        val (_, weather, vehicle) = createSettledVehicle()
        val gas = ControlInput(throttle = 1f)
        repeat(95) { vehicle.step(1f / 60f, gas, weather, false) }
        assertTrue("Should be moving forward before reverse test", vehicle.forwardSpeedMs > 5f)

        val rev = ControlInput(reverse = 1f)
        // First 12 frames at speed should stay out of R while braking down smoothly
        repeat(12) { vehicle.step(1f / 60f, rev, weather, false) }
        assertTrue("Should not slam into R while still moving fast forward (v=${vehicle.forwardSpeedMs}, gear=${vehicle.currentGear})", vehicle.currentGear != "R")

        // Continuing to hold Reverse brings vehicle cleanly to stop and smoothly into R
        repeat(200) { vehicle.step(1f / 60f, rev, weather, false) }
        assertEquals("Vehicle should cleanly enter Reverse gear once slowed", "R", vehicle.currentGear)
        assertTrue("Vehicle should be moving smoothly in reverse (v=${vehicle.forwardSpeedMs})", vehicle.forwardSpeedMs < -2.0f)

        // Pressing Gas while reversing smoothly brakes down and transitions back to 1st gear
        repeat(150) { vehicle.step(1f / 60f, gas, weather, false) }
        assertTrue("Vehicle should transition smoothly back to forward gear (gear=${vehicle.currentGear})", vehicle.currentGear != "R")
        assertTrue("Vehicle should resume forward travel (v=${vehicle.forwardSpeedMs})", vehicle.forwardSpeedMs > 2.5f)
    }

    @Test
    fun handbrakeBehaviour_cutsRearDriveInducesOversteerAndHoldsAtLowSpeed() {
        val (_, weatherA, vehNormal) = createSettledVehicle()
        val (_, weatherB, vehHandbrake) = createSettledVehicle()
        val gas = ControlInput(throttle = 1f)
        repeat(130) {
            vehNormal.step(1f / 60f, gas, weatherA, false)
            vehHandbrake.step(1f / 60f, gas, weatherB, false)
        }

        val yawBeforeB = headingRad(vehHandbrake)
        val steerOnly = ControlInput(steer = 0.85f)
        val steerHandbrake = ControlInput(steer = 0.85f, handbrake = true)

        var maxYawRateHandbrake = 0f
        repeat(55) {
            vehNormal.step(1f / 60f, steerOnly, weatherA, false)
            vehHandbrake.step(1f / 60f, steerHandbrake, weatherB, false)
            maxYawRateHandbrake = maxOf(maxYawRateHandbrake, abs(vehHandbrake.angularVelocity.y))
        }

        // Rear wheels under handbrake must lock/slow sharply and produce strong yaw/slip response
        val rearAvgSpinHb = (abs(vehHandbrake.suspension.wheels[2].angularVelRad) + abs(vehHandbrake.suspension.wheels[3].angularVelRad)) * 0.5f
        val rearAvgSpinNorm = (abs(vehNormal.suspension.wheels[2].angularVelRad) + abs(vehNormal.suspension.wheels[3].angularVelRad)) * 0.5f
        val yawDeltaHb = angleDeltaAbs(headingRad(vehHandbrake), yawBeforeB)
        assertTrue(
            "Handbrake must lock/slow rear wheels sharply (hb=$rearAvgSpinHb vs normal=$rearAvgSpinNorm)",
            rearAvgSpinHb < rearAvgSpinNorm * 0.55f
        )
        assertTrue(
            "Handbrake turn should rotate vehicle cleanly (yawDeltaHb=$yawDeltaHb, peakYawRate=$maxYawRateHandbrake)",
            maxYawRateHandbrake > 0.35f && yawDeltaHb > 0.15f
        )

        // Straight-line comparison on identical flat/straight road segment: handbrake must decelerate much faster than coasting
        val (_, weatherS1, vehCoast) = createSettledVehicle()
        val (_, weatherS2, vehHbStop) = createSettledVehicle()
        repeat(70) {
            vehCoast.step(1f / 60f, gas, weatherS1, false)
            vehHbStop.step(1f / 60f, gas, weatherS2, false)
        }
        val initialSpeed = vehHbStop.speedKmh
        assertTrue("Expected initial speed > 18 km/h before handbrake pull (got $initialSpeed)", initialSpeed > 18f)
        val coastInput = ControlInput()
        val straightHb = ControlInput(handbrake = true)
        repeat(40) {
            vehCoast.step(1f / 60f, coastInput, weatherS1, false)
            vehHbStop.step(1f / 60f, straightHb, weatherS2, false)
        }
        assertTrue(
            "Straight-line handbrake must decelerate much faster than coasting (initial=$initialSpeed, hb=${vehHbStop.speedKmh} vs coast=${vehCoast.speedKmh})",
            vehHbStop.speedKmh < vehCoast.speedKmh * 0.72f
        )

        // Low-speed parking / hill hold keeps stationary vehicle locked even on full throttle in 2WD
        val (_, weatherC, vehHold) = createSettledVehicle()
        vehHold.isAwd = false // Rear-wheel drive
        val startPos = vehHold.position.copy()
        val parkedWithGas = ControlInput(throttle = 1f, handbrake = true)
        repeat(60) { vehHold.step(1f / 60f, parkedWithGas, weatherC, false) }
        val driftDist = (vehHold.position - startPos).length()
        assertTrue("Handbrake should hold RWD vehicle firmly with rear drive disconnected (drift=${driftDist}m)", driftDist < 0.65f)
    }

    @Test
    fun configurableSteeringSensitivity_scalesPhysicalTurnInAndSelfCenters() {
        val (_, weatherLow, vehLow) = createSettledVehicle()
        val (_, weatherHigh, vehHigh) = createSettledVehicle()
        vehLow.steeringSensitivity = 0.55f
        vehHigh.steeringSensitivity = 1.65f

        val steerInput = ControlInput(throttle = 0.7f, steer = 0.75f)
        // Short crisp burst (8 frames ~ 133ms) where turn-in response rate is clearly measurable
        repeat(8) {
            vehLow.step(1f / 60f, steerInput, weatherLow, false)
            vehHigh.step(1f / 60f, steerInput, weatherHigh, false)
        }

        val lowSteerAngle = abs(vehLow.suspension.wheels[0].steerAngleRad)
        val highSteerAngle = abs(vehHigh.suspension.wheels[0].steerAngleRad)
        assertTrue(
            "Higher steering sensitivity must turn physical front wheels faster (high=$highSteerAngle vs low=$lowSteerAngle)",
            highSteerAngle > lowSteerAngle * 1.18f
        )
        assertTrue(
            "Visual steering must reflect real physical front wheel angle (highVisual=${vehHigh.currentSteerVisual})",
            vehHigh.currentSteerVisual > 0.25f
        )

        // Release steering and verify smooth physical self-centering
        val straight = ControlInput(throttle = 0.5f, steer = 0f)
        repeat(35) { vehHigh.step(1f / 60f, straight, weatherHigh, false) }
        assertTrue(
            "Front wheels should self-center cleanly on release (angle=${vehHigh.suspension.wheels[0].steerAngleRad})",
            abs(vehHigh.suspension.wheels[0].steerAngleRad) < 0.04f
        )
    }

    @Test
    fun simultaneousMultitouch_steerAccelerateAndBrakeWorkTogetherCleanly() {
        val (_, weather, vehicle) = createSettledVehicle()
        repeat(80) { vehicle.step(1f / 60f, ControlInput(throttle = 1f), weather, false) }
        val preTrailBrakeSpeed = vehicle.forwardSpeedMs

        // Simultaneously hold Steer + Accelerator + Brake (trail braking / rock-crawl modulation)
        val multiTouchInput = ControlInput(throttle = 1f, brake = 0.85f, steer = 0.8f)
        repeat(45) { vehicle.step(1f / 60f, multiTouchInput, weather, false) }

        assertTrue("Position must remain finite under simultaneous inputs", vehicle.position.x.isFinite() && vehicle.position.y.isFinite())
        assertTrue("Front wheels must actively steer while gas and brake are both held", vehicle.suspension.wheels[0].steerAngleRad > 0.2f)
        assertTrue("Simultaneous throttle should stay active (conditioned=${vehicle.conditionedThrottle})", vehicle.conditionedThrottle > 0.8f)
        assertTrue("Simultaneous brake should stay active (conditioned=${vehicle.conditionedBrake})", vehicle.conditionedBrake > 0.8f)
        assertTrue(
            "Trail braking should reduce forward speed compared to pre-brake cruise ($preTrailBrakeSpeed -> ${vehicle.forwardSpeedMs})",
            vehicle.forwardSpeedMs < preTrailBrakeSpeed
        )
    }

    @Test
    fun subtleCameraFollow_respondsDynamicallyToMotionAndStaysAboveTerrain() {
        val (terrain, weather, vehicle) = createSettledVehicle()
        val camera = CameraController()
        camera.mode = CameraMode.CHASE

        // Settle camera at idle
        val idle = ControlInput()
        repeat(60) {
            vehicle.step(1f / 60f, idle, weather, false)
            camera.update(1f / 60f, ScreenMode.PLAYING, vehicle, terrain, 16f / 9f, 520f)
        }
        val idleFov = camera.currentFov

        // Accelerate and carve a turn
        val driveTurn = ControlInput(throttle = 1f, steer = 0.85f)
        repeat(90) {
            vehicle.step(1f / 60f, driveTurn, weather, false)
            camera.update(1f / 60f, ScreenMode.PLAYING, vehicle, terrain, 16f / 9f, 520f)
            val groundH = terrain.sampleDriveSurfaceHeight(camera.position.x, camera.position.z)
            assertTrue("Chase camera must stay above terrain (${camera.position.y} >= ${groundH + 0.8f})", camera.position.y >= groundH + 0.8f)
            assertTrue("Camera position must remain finite", camera.position.x.isFinite() && camera.position.y.isFinite() && camera.position.z.isFinite())
        }
        val accelFov = camera.currentFov
        assertTrue("Dynamic FOV should widen subtly under acceleration ($idleFov -> $accelFov)", accelFov > idleFov + 0.8f)

        // Verify close chase, cockpit/dashboard, and hood modes also remain finite with subtle G-force inertia
        for (mode in listOf(CameraMode.CLOSE_CHASE, CameraMode.DASHBOARD, CameraMode.HOOD)) {
            camera.mode = mode
            camera.update(1f / 60f, ScreenMode.PLAYING, vehicle, terrain, 16f / 9f, 520f)
            assertTrue("$mode camera must remain finite", camera.position.x.isFinite() && camera.lookAt.z.isFinite())
        }
    }
}
