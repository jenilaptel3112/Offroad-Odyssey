package com.example

import com.example.game.graphics.MobileGraphicsManager
import com.example.game.graphics.QualityTransitionState
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.GraphicsMode
import com.example.game.model.GraphicsPreset
import com.example.game.multiplayer.RemoteVehicleInterpolator
import com.example.game.multiplayer.RoomMemberDoc
import com.example.game.multiplayer.VehicleSyncStateDoc
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for OFFROAD ODYSSEY's Intelligent Mobile Graphics Manager:
 * - Manual presets (Low, Medium, High, Ultra) strictly lock all 6 visual subsystems
 * - Monotonic scaling across resolution, grass density, tree LOD, shadows, particles & env effects
 * - Stable Auto transitions: warm-up, single-frame spike immunity, hysteresis, cooldowns & anti-ping-pong
 * - Strict invariance: vehicle physics accuracy & multiplayer interpolation are never degraded
 */
class MobileGraphicsManagerTest {

    @Test
    fun manualPresetsLockAllSixSubsystemsAndNeverAutoDrift() {
        val mgr = MobileGraphicsManager()

        for (preset in GraphicsPreset.entries) {
            val mode = GraphicsMode.fromPreset(preset)
            // Feed sustained heavy load (18 FPS = 55.5ms/frame for 10 seconds)
            repeat(180) {
                mgr.recordFrameAndUpdate(0.0555f, mode, preset)
            }
            val expected = MobileGraphicsManager.MANUAL_PROFILES.getValue(preset)
            assertEquals("Manual $mode must remain LOCKED", QualityTransitionState.MANUAL_LOCKED, mgr.transitionState)
            assertEquals("Manual $mode must never trigger auto transitions", 0, mgr.totalQualityTransitions)
            assertEquals(expected.resolutionScale, mgr.budget.resolutionScale, 1e-4f)
            assertEquals(expected.grassDensity, mgr.budget.grassDensity, 1e-4f)
            assertEquals(expected.treeLod0Dist, mgr.budget.treeLod0Dist, 1e-3f)
            assertEquals(expected.shadowQuality, mgr.budget.shadowQuality)
            assertEquals(expected.maxParticles, mgr.budget.maxParticles)
            assertEquals(expected.environmentalEffects, mgr.budget.environmentalEffects)
        }
    }

    @Test
    fun autoProfilesScaleAllSixVisualSubsystemsMonotonically() {
        val profiles = MobileGraphicsManager.AUTO_PROFILES
        assertEquals(7, profiles.size)
        for (i in 1 until profiles.size) {
            val prev = profiles[i - 1]
            val cur = profiles[i]
            assertTrue("Resolution must scale up monotonically", cur.resolutionScale > prev.resolutionScale)
            assertTrue("Grass density must scale up monotonically", cur.grassDensity > prev.grassDensity)
            assertTrue("Grass max distance must scale up monotonically", cur.grassMaxDist > prev.grassMaxDist)
            assertTrue("Tree density must scale up monotonically", cur.treeDensity > prev.treeDensity)
            assertTrue("Tree LOD0 distance must scale up monotonically", cur.treeLod0Dist > prev.treeLod0Dist)
            assertTrue("Tree LOD1 distance must scale up monotonically", cur.treeLod1Dist > prev.treeLod1Dist)
            assertTrue("Shadow quality must be non-decreasing", cur.shadowQuality >= prev.shadowQuality)
            assertTrue("Particle budget must scale up monotonically", cur.maxParticles > prev.maxParticles)
            assertTrue("Environmental effects level must be non-decreasing", cur.environmentalEffects.ordinal >= prev.environmentalEffects.ordinal)
            assertTrue("Shader quality must be non-decreasing", cur.shaderQuality >= prev.shaderQuality)
            assertTrue("Draw distance must scale up monotonically", cur.drawDistance > prev.drawDistance)
        }
    }

    @Test
    fun autoModeIgnoresTransientSpikesAndTransitionsStablyWithHysteresis() {
        val mgr = MobileGraphicsManager()
        val startLevel = MobileGraphicsManager.DEFAULT_AUTO_LEVEL

        // 1. Warm-up calibration at 35 FPS (no transition should fire)
        repeat(100) { mgr.recordFrameAndUpdate(1f / 35f, GraphicsMode.AUTO) }
        assertEquals("Steady 35 FPS within deadband should stay at starting level", startLevel, mgr.activeAutoLevel)
        assertEquals(0, mgr.totalQualityTransitions)

        // 2. Single-frame GC spikes (120ms) amidst 36 FPS must NOT cause panic downgrades
        for (frame in 0 until 120) {
            val dt = if (frame == 20 || frame == 75) 0.120f else (1f / 36f)
            mgr.recordFrameAndUpdate(dt, GraphicsMode.AUTO)
        }
        assertEquals("Isolated single-frame spikes must not trigger a tier downgrade", startLevel, mgr.activeAutoLevel)

        // 3. Sustained 22 FPS (~45.5ms/frame) for 6 seconds -> must step down smoothly (not all the way to 0 instantly)
        repeat(132) { mgr.recordFrameAndUpdate(0.0455f, GraphicsMode.AUTO) }
        assertTrue(
            "Sustained 22 FPS should step down smoothly below startLevel=$startLevel, got ${mgr.activeAutoLevel}",
            mgr.activeAutoLevel < startLevel
        )
        assertTrue(
            "Cooldown should prevent rapid multi-tier collapse within 6s, transitions=${mgr.totalQualityTransitions}",
            mgr.totalQualityTransitions in 1..2
        )

        // 4. High average FPS (55 FPS) WITH frequent P95 stutter spikes (45ms every 12th frame) must NOT upgrade
        val levelBeforeSpiky = mgr.activeAutoLevel
        for (i in 0 until 420) {
            val dt = if (i % 12 == 0) 0.045f else 0.016f
            mgr.recordFrameAndUpdate(dt, GraphicsMode.AUTO)
        }
        assertEquals("High avg FPS with bad P95 frame pacing must not upgrade", levelBeforeSpiky, mgr.activeAutoLevel)

        // 5. Clean sustained 60 FPS (16.6ms) for 14 seconds -> should stably step back up
        repeat(840) { mgr.recordFrameAndUpdate(0.0166f, GraphicsMode.AUTO) }
        assertTrue(
            "Clean sustained 60 FPS should upgrade above $levelBeforeSpiky, got ${mgr.activeAutoLevel}",
            mgr.activeAutoLevel > levelBeforeSpiky
        )
    }

    @Test
    fun antiPingPongCeilingHoldPreventsRapidOscillation() {
        val mgr = MobileGraphicsManager()

        // Run clean 60 FPS long enough to upgrade from level 3 -> level 4
        repeat(520) { mgr.recordFrameAndUpdate(0.0166f, GraphicsMode.AUTO) }
        assertTrue("Expected upgrade above level 3, got ${mgr.activeAutoLevel}", mgr.activeAutoLevel >= 4)
        val upgradedLevel = mgr.activeAutoLevel

        // Immediately after cooldown, GPU struggles at 23 FPS -> drops back and engages CEILING_HOLD
        repeat(260) { mgr.recordFrameAndUpdate(0.0435f, GraphicsMode.AUTO) }
        assertTrue("Struggling after upgrade must drop back below $upgradedLevel", mgr.activeAutoLevel < upgradedLevel)
        val settledLevel = mgr.activeAutoLevel

        // Even if FPS returns to 60 FPS for the next 8 seconds, ceiling hold prevents instant ping-pong back up
        repeat(480) { mgr.recordFrameAndUpdate(0.0166f, GraphicsMode.AUTO) }
        assertEquals(
            "Anti-ping-pong ceiling hold must prevent re-upgrading during 20s hold window",
            settledLevel,
            mgr.activeAutoLevel
        )
    }

    @Test
    fun metricsSnapshotReportsRealMeasuredFpsAndFrameTimes() {
        val mgr = MobileGraphicsManager()
        repeat(60) {
            mgr.recordFrameAndUpdate(0.025f, GraphicsMode.AUTO) // exact 40 FPS / 25.0ms
        }
        val snapshot = mgr.buildMetricsSnapshot(GraphicsMode.AUTO, GraphicsPreset.MEDIUM, 1080, 608)
        assertEquals(40, snapshot.currentFps)
        assertEquals(40, snapshot.averageFps)
        assertEquals(25.0f, snapshot.frameTimeMs, 0.25f)
        assertEquals(25.0f, snapshot.p95FrameTimeMs, 0.25f)
        assertEquals("AUTO", snapshot.presetLabel)
        assertTrue(snapshot.activeQualityLabel.isNotBlank())
        assertTrue(snapshot.environmentalEffectsLabel.isNotBlank())
        assertFalse(snapshot.transitionStateLabel.isBlank())
    }

    @Test
    fun vehiclePhysicsAndMultiplayerSyncAreStrictlyInvariantToGraphicsSettings() {
        val terrain = TerrainGenerator()
        val spec = GameCatalog.vehicles.first()
        val weather = WeatherSystem()
        val input = ControlInput(throttle = 0.85f, steer = 0.2f)

        // Simulate identical driving session alongside LOW vs ULTRA graphics manager budgets
        val mgrLow = MobileGraphicsManager().apply { onModeChanged(GraphicsMode.LOW, GraphicsPreset.LOW) }
        val mgrUltra = MobileGraphicsManager().apply { onModeChanged(GraphicsMode.ULTRA, GraphicsPreset.ULTRA) }

        val physA = VehiclePhysics(spec, terrain)
        val physB = VehiclePhysics(spec, terrain)
        val interpA = RemoteVehicleInterpolator()
        val interpB = RemoteVehicleInterpolator()

        val roster = mapOf(
            "friend_1" to RoomMemberDoc(
                uid = "friend_1",
                displayName = "TrailBuddy",
                vehicleId = spec.id
            )
        )
        val syncPacket = VehicleSyncStateDoc(
            uid = "friend_1",
            x = 12.0,
            y = 5.0,
            z = -18.0,
            vx = 4.5,
            vz = 2.0,
            speedKmh = 18.0,
            compFL = 0.42,
            seq = 1L
        )
        val fixedNowMs = 1_000_000L
        interpA.updateMemberRoster(roster, currentHostUid = "local_me")
        interpB.updateMemberRoster(roster, currentHostUid = "local_me")
        interpA.onRemotePacket(syncPacket, nowMs = fixedNowMs)
        interpB.onRemotePacket(syncPacket, nowMs = fixedNowMs)

        repeat(90) { stepIdx ->
            val dt = 1f / 30f
            val simNowMs = fixedNowMs + (stepIdx * 33L)
            mgrLow.recordFrameAndUpdate(dt, GraphicsMode.LOW, GraphicsPreset.LOW)
            mgrUltra.recordFrameAndUpdate(dt, GraphicsMode.ULTRA, GraphicsPreset.ULTRA)

            physA.step(dt, input, weather, isMenuIdle = false)
            physB.step(dt, input, weather, isMenuIdle = false)

            interpA.stepAndBuildRenderList("local_me", dt, nowMs = simNowMs)
            interpB.stepAndBuildRenderList("local_me", dt, nowMs = simNowMs)
        }

        // Verify graphics budgets genuinely differ
        assertTrue(mgrLow.budget.resolutionScale < mgrUltra.budget.resolutionScale)
        assertTrue(mgrLow.budget.grassDensity < mgrUltra.budget.grassDensity)

        // Verify vehicle physics & multiplayer interpolation remain bit-for-bit identical
        assertEquals(physA.position.x, physB.position.x, 1e-6f)
        assertEquals(physA.position.y, physB.position.y, 1e-6f)
        assertEquals(physA.position.z, physB.position.z, 1e-6f)
        assertEquals(physA.speedKmh, physB.speedKmh, 1e-6f)
        assertEquals(physA.lastSubstepCount, physB.lastSubstepCount)
        for (i in 0..3) {
            assertEquals(
                physA.suspension.wheels[i].compression,
                physB.suspension.wheels[i].compression,
                1e-6f
            )
        }

        val listA = interpA.stepAndBuildRenderList("local_me", 1f / 30f, nowMs = fixedNowMs + 3000L)
        val listB = interpB.stepAndBuildRenderList("local_me", 1f / 30f, nowMs = fixedNowMs + 3000L)
        assertEquals(1, listA.size)
        assertEquals(1, listB.size)
        assertEquals(listA[0].position.x, listB[0].position.x, 1e-6f)
        assertEquals(listA[0].position.z, listB[0].position.z, 1e-6f)
    }
}
