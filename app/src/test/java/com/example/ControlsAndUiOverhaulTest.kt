package com.example

import com.example.game.camera.CameraController
import com.example.game.model.ControlInput
import com.example.game.model.ControlLayoutConfig
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.ControlSlotId
import com.example.game.model.ControlSlotPosition
import com.example.game.model.GameCatalog
import com.example.game.model.GameSettings
import com.example.game.model.SpeedUnit
import com.example.game.model.SteeringMode
import com.example.game.model.TransmissionMode
import com.example.game.physics.VehiclePhysics
import com.example.game.state.SaveSystem
import com.example.game.state.SavedProfile
import com.example.game.ui.applySteeringCurve
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ControlsAndUiOverhaulTest {

    @Test
    fun steeringModesAndSensitivityCurveWorkReliably() {
        assertEquals(3, SteeringMode.entries.size)
        assertTrue(SteeringMode.WHEEL in SteeringMode.entries)
        assertTrue(SteeringMode.BUTTONS in SteeringMode.entries)
        assertTrue(SteeringMode.JOYSTICK in SteeringMode.entries)

        // Deadzone suppresses micro jitter
        assertEquals(0f, applySteeringCurve(0.03f, 1.0f), 0.0001f)

        // Higher sensitivity increases steering output for same mid-deflection
        val lowSens = applySteeringCurve(0.45f, 0.7f)
        val highSens = applySteeringCurve(0.45f, 1.4f)
        assertTrue("Expected high sensitivity ($highSens) > low sensitivity ($lowSens)", highSens > lowSens)
        assertTrue(highSens <= 1.0f)
    }

    @Test
    fun dedicatedBrakeNeverEngagesReverseAndReverseProtectsForwardMotion() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)

        // Settle vehicle & accelerate forward
        val input = ControlInput(throttle = 1f)
        repeat(150) { physics.step(1f / 60f, input, weather) }
        val forwardSpeed = physics.forwardSpeedMs
        assertTrue("Vehicle should accelerate forward, got $forwardSpeed", forwardSpeed > 3.5f)

        // Hold dedicated Brake pedal well past full stop -> must NEVER enter Reverse
        input.throttle = 0f
        input.brake = 1f
        repeat(240) { physics.step(1f / 60f, input, weather) }
        assertTrue("Dedicated brake should stop vehicle without reversing, got ${physics.forwardSpeedMs}", physics.forwardSpeedMs > -0.35f)
        assertFalse("Dedicated brake must never shift into Reverse", physics.currentGear == "R")

        // Now respawn on clear road, accelerate forward, then press Reverse while still moving forward fast -> must NOT immediately reverse
        val vp = terrain.viewpoints.first()
        physics.spawnAt(vp.x, vp.z, vp.spawnYawRad)
        input.brake = 0f
        input.throttle = 1f
        repeat(150) { physics.step(1f / 60f, input, weather) }
        val cruiseSpeed = physics.forwardSpeedMs
        assertTrue("Vehicle should reach forward cruise speed, got $cruiseSpeed", cruiseSpeed > 3.0f)

        input.throttle = 0f
        input.reverse = 1f
        repeat(12) { physics.step(1f / 60f, input, weather) }
        assertFalse("Reverse should be guarded while moving forward at speed", physics.currentGear == "R")

        // Keep holding Reverse until vehicle slows and genuinely reverses
        repeat(240) { physics.step(1f / 60f, input, weather) }
        assertEquals("R", physics.currentGear)
        assertTrue("Vehicle should drive backward once stopped and holding Reverse", physics.forwardSpeedMs < -0.5f)
    }

    @Test
    fun engineStopCutsRpmAndTorqueAndRestartRestoresDrive() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)

        // Turn engine OFF
        assertFalse(physics.toggleEngine())
        val input = ControlInput(throttle = 1f)
        repeat(90) { physics.step(1f / 60f, input, weather) }
        assertTrue("RPM should drop near 0 when engine is OFF, got ${physics.rpm}", physics.rpm < 60f)
        assertTrue("Throttle should not accelerate vehicle while engine is OFF", abs(physics.forwardSpeedMs) < 0.8f)

        // Turn engine back ON -> should accelerate normally
        assertTrue(physics.toggleEngine())
        repeat(120) { physics.step(1f / 60f, input, weather) }
        assertTrue("RPM should recover above idle once engine restarts", physics.rpm > 900f)
        assertTrue("Vehicle should accelerate after restarting engine", physics.forwardSpeedMs > 2.0f)
    }

    @Test
    fun advancedControlsLowRangeDiffLockManualGearsAndWinchAreFunctional() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)

        // Manual gear shifting
        physics.manualTransmission = true
        physics.shiftUp()
        assertEquals("2", physics.currentGear)
        physics.shiftUp()
        assertEquals("3", physics.currentGear)
        physics.shiftDown()
        assertEquals("2", physics.currentGear)

        // Low-range 4L torque increase comparison
        val settleInput = ControlInput()
        repeat(40) { physics.step(1f / 60f, settleInput, weather) }
        physics.drivetrain.setGear(1)
        val driveInput = ControlInput(throttle = 1f)
        physics.lowRange = false
        physics.step(1f / 60f, driveInput, weather)
        val normalTorque = physics.drivetrain.wheelDriveTorques[2]

        physics.lowRange = true
        physics.step(1f / 60f, driveInput, weather)
        val lowRangeTorque = physics.drivetrain.wheelDriveTorques[2]
        assertTrue("4L low-range torque ($lowRangeTorque) should exceed standard torque ($normalTorque)", lowRangeTorque > normalTorque * 1.3f)

        // Diff lock & hazards toggles reflect in telemetry
        assertTrue(physics.toggleDiffLock())
        assertTrue(physics.toggleHazards())
        val telemetry = physics.buildTelemetry(60)
        assertTrue(telemetry.diffLock)
        assertTrue(telemetry.lowRange)
        assertTrue(telemetry.hazardsOn)

        // Recovery Winch finds anchor and pulls vehicle forward with zero throttle
        physics.spawnAt(terrain.viewpoints.first().x, terrain.viewpoints.first().z, terrain.viewpoints.first().spawnYawRad)
        repeat(30) { physics.step(1f / 60f, ControlInput(), weather) }
        val startX = physics.position.x
        val startZ = physics.position.z
        assertTrue(physics.toggleWinch())
        assertNotNull(physics.winchAnchorPos)
        repeat(90) { physics.step(1f / 60f, ControlInput(), weather) }
        val moved = hypot((physics.position.x - startX).toDouble(), (physics.position.z - startZ).toDouble())
        assertTrue("Winch should pull vehicle forward, moved=${moved}m", moved > 1.2)
    }

    @Test
    fun cameraSensitivityAndSpeedUnitsBehaveAccurately() {
        val cam = CameraController()
        cam.cameraSensitivity = 0.5f
        cam.addPlayOrbitDelta(100f, 0f)
        val lowYaw = cam.userOrbitYaw

        cam.resetOrbit()
        cam.cameraSensitivity = 1.5f
        cam.addPlayOrbitDelta(100f, 0f)
        val highYaw = cam.userOrbitYaw
        assertEquals(lowYaw * 3f, highYaw, 0.001f)

        assertEquals(100, SpeedUnit.KMH.formatSpeed(100f))
        assertEquals(62, SpeedUnit.MPH.formatSpeed(100f))
    }

    @Test
    fun controlLayoutSafeClampingAndSaveSystemPersistenceRoundTrip() {
        // Dragging outside safe bounds or directly onto critical HUD zones must always clamp cleanly
        val layout = ControlLayoutConfig.forPreset(ControlLayoutPreset.BALANCED)
            .withPosition(ControlSlotId.STEERING, ControlSlotPosition(-0.5f, 1.8f))
            .withPosition(ControlSlotId.ACCELERATOR, ControlSlotPosition(1.5f, -0.3f))
            .withPosition(ControlSlotId.CAMERA_BUTTON, ControlSlotPosition(0.50f, 0.05f)) // directly on Speedometer HUD
            .withPosition(ControlSlotId.HANDBRAKE, ControlSlotPosition(0.90f, 0.08f))     // directly on Mini-Map HUD
            .withSize(ControlSlotId.STEERING, 1.22f)
            .withSize(ControlSlotId.ACCELERATOR, 1.15f)
            .withSize(ControlSlotId.BRAKE, 0.92f)
            .withSize(ControlSlotId.REVERSE, 1.10f)
            .withSize(ControlSlotId.HANDBRAKE, 1.08f)
            .withSize(ControlSlotId.CAMERA_BUTTON, 1.20f)
            .copy(
                globalButtonSize = 1.06f,
                controlOpacity = 0.74f,
                buttonSpacing = 1.18f
            )
            .sanitized()

        // Zero overlap with any protected critical HUD element (Pause, Speedometer, Mini-Map)
        for (slot in ControlSlotId.entries) {
            assertFalse(
                "Control $slot should never overlap critical HUD zones at ${layout.positionFor(slot)}",
                layout.overlapsProtectedHud(slot)
            )
        }
        assertEquals(ControlLayoutPreset.CUSTOM, layout.preset)

        // Prepare 3 persistent custom save slots (Slot 1 = LH Custom, Slot 2 = RH Wide, Slot 3 = Empty)
        val slot1Layout = layout.withHandedness(com.example.game.model.ControlHandedness.LEFT_HANDED)
        val slot2Layout = ControlLayoutConfig.forPreset(
            ControlLayoutPreset.WIDE_TABLET,
            com.example.game.model.ControlHandedness.RIGHT_HANDED
        )
        val customSlots = listOf(
            com.example.game.model.CustomLayoutSlot(0, "Slot 1", slot1Layout, 1700000000001L),
            com.example.game.model.CustomLayoutSlot(1, "Slot 2", slot2Layout, 1700000000002L),
            com.example.game.model.CustomLayoutSlot(2, "Slot 3", null, 0L)
        )

        // Full persistence round-trip through SaveSystem
        val ctx = RuntimeEnvironment.getApplication()
        val saveSystem = SaveSystem(ctx)
        val customSettings = GameSettings(
            steeringMode = SteeringMode.BUTTONS,
            steeringSensitivity = 1.35f,
            cameraSensitivity = 1.45f,
            speedUnit = SpeedUnit.MPH,
            vibrationEnabled = false,
            transmissionMode = TransmissionMode.MANUAL,
            musicVolume = 0.42f,
            controlLayout = layout,
            customLayoutSlots = customSlots,
            activeCustomSlotIndex = 0
        )
        saveSystem.save(SavedProfile(settings = customSettings))

        val loaded = saveSystem.load().settings
        assertEquals(SteeringMode.BUTTONS, loaded.steeringMode)
        assertEquals(1.35f, loaded.steeringSensitivity, 0.001f)
        assertEquals(1.45f, loaded.cameraSensitivity, 0.001f)
        assertEquals(SpeedUnit.MPH, loaded.speedUnit)
        assertFalse(loaded.vibrationEnabled)
        assertEquals(TransmissionMode.MANUAL, loaded.transmissionMode)
        assertEquals(0.42f, loaded.musicVolume, 0.001f)
        assertEquals(ControlLayoutPreset.CUSTOM, loaded.controlLayout.preset)
        assertEquals(1.06f, loaded.controlLayout.globalButtonSize, 0.001f)
        assertEquals(1.22f, loaded.controlLayout.steeringSize, 0.001f)
        assertEquals(1.15f, loaded.controlLayout.acceleratorSize, 0.001f)
        assertEquals(0.92f, loaded.controlLayout.brakeSize, 0.001f)
        assertEquals(1.10f, loaded.controlLayout.reverseSize, 0.001f)
        assertEquals(1.08f, loaded.controlLayout.handbrakeSize, 0.001f)
        assertEquals(1.20f, loaded.controlLayout.cameraSize, 0.001f)
        assertEquals(0.74f, loaded.controlLayout.controlOpacity, 0.001f)
        assertEquals(1.18f, loaded.controlLayout.buttonSpacing, 0.001f)
        assertEquals(layout.steeringPos.x, loaded.controlLayout.steeringPos.x, 0.001f)
        assertEquals(layout.cameraPos.x, loaded.controlLayout.cameraPos.x, 0.001f)
        assertEquals(layout.cameraPos.y, loaded.controlLayout.cameraPos.y, 0.001f)

        // Verify custom save slots survived persistence intact
        assertEquals(3, loaded.customLayoutSlots.size)
        assertEquals(0, loaded.activeCustomSlotIndex)
        assertTrue(loaded.customLayoutSlots[0].isOccupied)
        assertEquals(
            com.example.game.model.ControlHandedness.LEFT_HANDED,
            loaded.customLayoutSlots[0].layout?.handedness
        )
        assertTrue(loaded.customLayoutSlots[1].isOccupied)
        assertEquals(ControlLayoutPreset.WIDE_TABLET, loaded.customLayoutSlots[1].layout?.preset)
        assertFalse(loaded.customLayoutSlots[2].isOccupied)
    }

    @Test
    fun allThreePresetsAndLeftRightHandedLayoutsNeverOverlapCriticalHud() {
        val presets = listOf(
            ControlLayoutPreset.BALANCED,
            ControlLayoutPreset.COMPACT_THUMB,
            ControlLayoutPreset.WIDE_TABLET
        )
        for (preset in presets) {
            val rh = ControlLayoutConfig.forPreset(preset, com.example.game.model.ControlHandedness.RIGHT_HANDED)
            val lh = ControlLayoutConfig.forPreset(preset, com.example.game.model.ControlHandedness.LEFT_HANDED)

            // Right-handed: Steering left (< 0.5), Accelerator right (> 0.5)
            assertTrue("RH $preset steering should be on left", rh.steeringPos.x < 0.5f)
            assertTrue("RH $preset gas should be on right", rh.acceleratorPos.x > 0.5f)

            // Left-handed: Steering mirrored to right (> 0.5), Accelerator mirrored to left (< 0.5)
            assertTrue("LH $preset steering should be on right", lh.steeringPos.x > 0.5f)
            assertTrue("LH $preset gas should be on left", lh.acceleratorPos.x < 0.5f)

            for (slot in ControlSlotId.entries) {
                assertFalse("RH $preset $slot must not overlap HUD", rh.overlapsProtectedHud(slot))
                assertFalse("LH $preset $slot must not overlap HUD", lh.overlapsProtectedHud(slot))
            }
        }

        // Verify custom layout mirroring + Reset to Default
        val customRh = ControlLayoutConfig.forPreset(ControlLayoutPreset.BALANCED)
            .withPosition(ControlSlotId.STEERING, ControlSlotPosition(0.18f, 0.72f))
            .withSpacing(1.25f)
        val customLh = customRh.withHandedness(com.example.game.model.ControlHandedness.LEFT_HANDED)
        assertEquals(com.example.game.model.ControlHandedness.LEFT_HANDED, customLh.handedness)
        assertTrue("Custom mirrored steering should move to right half", customLh.steeringPos.x > 0.5f)
        for (slot in ControlSlotId.entries) {
            assertFalse("Mirrored custom $slot must not overlap HUD", customLh.overlapsProtectedHud(slot))
        }

        // Reset to Default produces Balanced Right-Handed
        val resetDefault = ControlLayoutConfig.forPreset(
            ControlLayoutPreset.BALANCED,
            com.example.game.model.ControlHandedness.RIGHT_HANDED
        )
        assertEquals(ControlLayoutPreset.BALANCED, resetDefault.preset)
        assertEquals(com.example.game.model.ControlHandedness.RIGHT_HANDED, resetDefault.handedness)
        assertEquals(1.0f, resetDefault.globalButtonSize, 0.001f)
    }
}
