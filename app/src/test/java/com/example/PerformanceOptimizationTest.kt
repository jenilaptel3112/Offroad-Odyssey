package com.example

import com.example.game.graphics.AdaptiveQualityController
import com.example.game.graphics.InstancedLodBatch
import com.example.game.graphics.MeshBuilder
import com.example.game.graphics.TerrainChunkedMesh
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.GraphicsPreset
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Automated JVM performance benchmarks & regression tests verifying our mobile FPS optimizations:
 * 1. 64-chunk frustum-culled 2-tier LOD terrain triangle reduction
 * 2. Sparse wet-only water mesh triangle reduction
 * 3. 3-tier Pine & Grass LOD + deterministic distance-based density thinning
 * 4. Fixed-timestep 90Hz physics accumulator stability across 20/30/60 FPS & menu idle sleep
 * 5. Hysteresis-stabilized AdaptiveQualityController step-down and recovery
 */
class PerformanceOptimizationTest {

    @Test
    fun chunkedTerrainCullingAndLodSignificantlyReduceTriangles() {
        val terrain = TerrainGenerator()
        val (chunks, _) = TerrainChunkedMesh.buildChunkMetadataAndIndices(terrain)
        assertEquals("Should partition terrain into 8x8 = 64 spatial chunks", 64, chunks.size)

        val fullTerrainTris = TerrainGenerator.GRID_RES * TerrainGenerator.GRID_RES * 2 // 51,200
        val vp = terrain.viewpoints.first()
        val res = TerrainChunkedMesh.evaluateVisibleChunks(
            chunks = chunks,
            camX = vp.x,
            camY = 22f,
            camZ = vp.z,
            fwdX = 0f,
            fwdY = -0.15f,
            fwdZ = 1f,
            cosHalfCone = 0.56f,
            maxDist = 240f,
            lodSwitchDist = 82f
        )
        val visibleChunks = res[0]
        val lod0Chunks = res[1]
        val drawnTris = res[2]

        assertTrue("Expected visible terrain chunks to be culled well below 64, got $visibleChunks", visibleChunks in 8..36)
        assertTrue("Expected distant chunks to switch to LOD1 (lod0=$lod0Chunks, total=$visibleChunks)", lod0Chunks < visibleChunks)
        assertTrue(
            "Expected chunked LOD terrain triangles ($drawnTris) to cut >55% vs full $fullTerrainTris",
            drawnTris < (fullTerrainTris * 0.45f).toInt()
        )
    }

    @Test
    fun sparseWetWaterMeshEliminatesDryUndergroundTriangles() {
        val terrain = TerrainGenerator()
        val fullGridWaterTris = 80 * 80 * 2 // 12,800
        val wetWaterTris = MeshBuilder.countWetWaterTriangles(terrain)
        assertTrue("Water mesh must still emit visible lake/river quads, got $wetWaterTris", wetWaterTris > 400)
        assertTrue(
            "Sparse wet water ($wetWaterTris tris) should cut >55% vs full grid ($fullGridWaterTris tris)",
            wetWaterTris < (fullGridWaterTris * 0.45f).toInt()
        )
    }

    @Test
    fun threeTierLodAndGrassDistanceThinningCutFoliageWorkload() {
        val terrain = TerrainGenerator()
        val vp = terrain.viewpoints.first()

        val pineCounts = InstancedLodBatch.countVisibleLod(
            instances = terrain.pineTrees,
            camX = vp.x,
            camY = 20f,
            camZ = vp.z,
            fwdX = 0f,
            fwdY = -0.1f,
            fwdZ = 1f,
            cosHalfCone = 0.56f,
            maxDist = 250f,
            lodSwitchDist = 40f,
            boundingRadius = 5.0f,
            lod2SwitchDist = 94f
        )
        val totalVisiblePines = pineCounts[0] + pineCounts[1] + pineCounts[2]
        assertTrue("Expected 3-tier pine culling to keep visible pines well below total ${terrain.pineTrees.size}, got $totalVisiblePines", totalVisiblePines < terrain.pineTrees.size / 2)
        assertTrue("Expected distant pines to use LOD2 ultra-light tier, got lod2=${pineCounts[2]}", pineCounts[2] > 0)

        val grassUnthinned = InstancedLodBatch.countVisibleLod(
            instances = terrain.grassTufts,
            camX = vp.x,
            camY = 20f,
            camZ = vp.z,
            fwdX = 0f,
            fwdY = -0.1f,
            fwdZ = 1f,
            cosHalfCone = 0.56f,
            maxDist = 72f,
            lodSwitchDist = 24f,
            boundingRadius = 1.6f,
            lod2SwitchDist = 47f
        )
        val grassThinned = InstancedLodBatch.countVisibleLod(
            instances = terrain.grassTufts,
            camX = vp.x,
            camY = 20f,
            camZ = vp.z,
            fwdX = 0f,
            fwdY = -0.1f,
            fwdZ = 1f,
            cosHalfCone = 0.56f,
            maxDist = 72f,
            lodSwitchDist = 24f,
            boundingRadius = 1.6f,
            lod2SwitchDist = 47f,
            thinStartDist = 30f,
            farKeepFraction = 0.32f
        )
        val unthinnedSum = grassUnthinned[0] + grassUnthinned[1] + grassUnthinned[2]
        val thinnedSum = grassThinned[0] + grassThinned[1] + grassThinned[2]
        assertTrue("Expected thinned grass ($thinnedSum) < unthinned ($unthinnedSum)", thinnedSum < unthinnedSum)
        assertTrue(
            "Expected frustum + 3-tier + distance thinning to keep <30% of ${terrain.grassTufts.size} total grass tufts, got $thinnedSum",
            thinnedSum < (terrain.grassTufts.size * 0.30f).toInt()
        )
    }

    @Test
    fun fixedTimestepPhysicsIsFastStableAcrossFrameRatesAndSleepsOnMenus() {
        val terrain = TerrainGenerator()
        val spec = GameCatalog.vehicles.first()
        val weather = WeatherSystem()
        val accelInput = ControlInput(throttle = 0.85f)

        // Compare 2.0 seconds simulated at 60 FPS vs 30 FPS -> speeds should stay closely matched
        val phys60 = VehiclePhysics(spec, terrain)
        val phys30 = VehiclePhysics(spec, terrain)
        val t0 = System.nanoTime()
        repeat(120) { phys60.step(1f / 60f, accelInput, weather) }
        val elapsedMs60 = (System.nanoTime() - t0) * 1e-6f
        repeat(60) { phys30.step(1f / 30f, accelInput, weather) }

        assertTrue("60 FPS simulation should accelerate smoothly, got ${phys60.speedKmh} km/h", phys60.speedKmh > 15f)
        assertTrue("30 FPS simulation should accelerate smoothly, got ${phys30.speedKmh} km/h", phys30.speedKmh > 15f)
        assertTrue(
            "Fixed timestep should keep 30 FPS (${phys30.speedKmh}) and 60 FPS (${phys60.speedKmh}) speeds aligned",
            abs(phys60.speedKmh - phys30.speedKmh) < 6.0f
        )
        assertTrue("120 physics frames should complete rapidly (<400ms), took ${elapsedMs60}ms", elapsedMs60 < 400f)

        // Menu idle sleep test: settle vehicle first, then verify 0 substeps when idle on menus
        val idlePhys = VehiclePhysics(spec, terrain)
        val zeroInput = ControlInput()
        repeat(90) { idlePhys.step(1f / 60f, zeroInput, weather, isMenuIdle = false) }
        idlePhys.velocity.set(0f, 0f, 0f)
        idlePhys.angularVelocity.set(0f, 0f, 0f)
        idlePhys.step(1f / 60f, zeroInput, weather, isMenuIdle = true)
        assertEquals("Settled menu vehicle should sleep physics (0 substeps)", 0, idlePhys.lastSubstepCount)
    }

    @Test
    fun adaptiveQualityControllerStepsDownUnderLoadAndRecoversWithHysteresis() {
        val ctrl = AdaptiveQualityController()
        val preset = GraphicsPreset.MEDIUM

        // Warm-up grace period (2.5s @ 20 FPS should not immediately thrash on frame 1)
        repeat(10) { ctrl.recordFrameAndAdapt(0.050f, preset, adaptiveEnabled = true) }
        assertEquals("Warm-up cooldown should prevent instant frame-1 tier drop", 0, ctrl.adaptiveTier)

        // Sustained 20 FPS (dt = 0.050s) for 6 seconds -> must step down to relieve GPU
        repeat(120) { ctrl.recordFrameAndAdapt(0.050f, preset, adaptiveEnabled = true) }
        assertTrue("Sustained 20 FPS should trigger adaptive tier relief (>=1), got ${ctrl.adaptiveTier}", ctrl.adaptiveTier >= 1)
        val steppedDownGrassDist = ctrl.budget.grassMaxDist
        val baseGrassDist = AdaptiveQualityController().computeEffectiveBudget(preset, 0).grassMaxDist
        assertTrue("Stepped-down tier should reduce grass distance ($steppedDownGrassDist < $baseGrassDist)", steppedDownGrassDist < baseGrassDist)

        // Sustained 55 FPS (dt = 0.018s) for 12 seconds -> should gradually restore quality tier back to 0
        repeat(670) { ctrl.recordFrameAndAdapt(0.018f, preset, adaptiveEnabled = true) }
        assertEquals("Sustained 55 FPS should smoothly recover adaptiveTier back to 0", 0, ctrl.adaptiveTier)

        // Verify disabled adaptive mode always locks tier to 0
        repeat(120) { ctrl.recordFrameAndAdapt(0.050f, preset, adaptiveEnabled = false) }
        assertEquals("Disabling adaptivePerformance must keep adaptiveTier at 0", 0, ctrl.adaptiveTier)
    }
}
