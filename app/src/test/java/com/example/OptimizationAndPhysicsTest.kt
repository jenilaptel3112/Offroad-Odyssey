package com.example

import com.example.game.graphics.InstancedLodBatch
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.TerrainType
import com.example.game.physics.VehiclePhysics
import com.example.game.world.SurfaceSample
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos

class OptimizationAndPhysicsTest {

    @Test
    fun spatialHashGridMatchesRockAndBridgeHeightsAndPrunesObstacles() {
        val terrain = TerrainGenerator()
        val sample = SurfaceSample()

        // Verify zero-alloc sampleDriveSurfaceInto matches sampleDriveSurface across rocks, bridges, and valley floor
        for (rock in terrain.rocks) {
            terrain.sampleDriveSurfaceInto(rock.x, rock.z, sample)
            val pair = terrain.sampleDriveSurface(rock.x, rock.z)
            assertEquals("Height mismatch at rock (${rock.x}, ${rock.z})", pair.first, sample.height, 1e-4f)
            assertEquals("Type mismatch at rock (${rock.x}, ${rock.z})", pair.second, sample.type)
            assertEquals("sampleDriveSurfaceHeight mismatch", pair.first, terrain.sampleDriveSurfaceHeight(rock.x, rock.z), 1e-4f)
        }

        for (bridge in terrain.bridges) {
            terrain.sampleDriveSurfaceInto(bridge.centerX, bridge.centerZ, sample)
            assertEquals("Bridge deck should report WOOD_BRIDGE", TerrainType.WOOD_BRIDGE, sample.type)
            assertTrue("Bridge deck height should be at or above deckY", sample.height >= bridge.deckY - 0.05f)
        }

        // Verify spatial obstacle query visits a tiny fraction of total world obstacles while finding every close obstacle
        val qx = 18f
        val qz = -32f
        val searchR = 4.5f
        var visited = 0
        var gridHits = 0
        terrain.visitNearbyObstacles(qx, qz, searchR) { ox, oz, orad ->
            visited++
            val dx = qx - ox
            val dz = qz - oz
            val sumR = searchR + orad
            if (dx * dx + dz * dz < sumR * sumR) gridHits++
        }

        val totalObstacles = terrain.pineTrees.size + terrain.birchTrees.size + terrain.cabins.size + 1
        assertTrue(
            "Spatial grid should prune >95% of $totalObstacles obstacles (visited=$visited)",
            visited < totalObstacles * 0.05f
        )

        // Compare hits against brute-force pine + birch scan to ensure zero missed collisions
        var bruteHits = 0
        for (t in terrain.pineTrees) {
            val dx = qx - t.x; val dz = qz - t.z; val sumR = searchR + 0.38f * t.scale
            if (dx * dx + dz * dz < sumR * sumR) bruteHits++
        }
        for (t in terrain.birchTrees) {
            val dx = qx - t.x; val dz = qz - t.z; val sumR = searchR + 0.30f * t.scale
            if (dx * dx + dz * dz < sumR * sumR) bruteHits++
        }
        assertTrue("Spatial grid ($gridHits) must catch all brute-force tree collisions ($bruteHits)", gridHits >= bruteHits)
    }

    @Test
    fun instancedVegetationFrustumAndLodCullingReducesDrawLoad() {
        val terrain = TerrainGenerator()
        val pines = terrain.pineTrees
        assertTrue("Green Valley should have dense pine forest (count=${pines.size})", pines.size > 400)

        val cosHalfCone = cos(Math.toRadians(54.0)).toFloat()
        val counts = InstancedLodBatch.countVisibleLod(
            instances = pines,
            camX = -26f,
            camY = terrain.sampleDriveSurfaceHeight(-26f, 24f) + 3.2f,
            camZ = 24f,
            fwdX = 0.0f,
            fwdY = -0.1f,
            fwdZ = -0.995f,
            cosHalfCone = cosHalfCone,
            maxDist = 185f,
            lodSwitchDist = 66f,
            boundingRadius = 4.2f
        )
        val lod0 = counts[0]
        val lod1 = counts[1]
        val totalVisible = lod0 + lod1

        assertTrue("Frustum + distance culling should reject >60% of ${pines.size} pines (visible=$totalVisible)", totalVisible < pines.size * 0.40f)
        assertTrue("Both near LOD0 ($lod0) and distant LOD1 ($lod1) tiers should be populated", lod0 > 10 && lod1 > 10)
    }

    @Test
    fun physicsThroughputBenchmarkRemainsFastAndStable() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        val input = ControlInput(throttle = 0.85f, steer = 0.22f)

        // Warmup JIT
        repeat(60) { physics.step(1f / 60f, input, weather) }

        val startNs = System.nanoTime()
        repeat(600) { // 10 seconds of 60Hz driving = 1,800 physics substeps
            physics.step(1f / 60f, input, weather)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

        assertFalse("Position must remain finite", physics.position.x.isNaN() || physics.position.y.isNaN() || physics.position.z.isNaN())
        assertTrue("Vehicle height must stay bounded", abs(physics.position.y) < 120f)
        assertTrue("600 frames (1800 substeps) should run well under 1500ms on JVM (took ${elapsedMs}ms)", elapsedMs < 1500.0)
    }
}
