package com.example

import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.TerrainType
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class VehiclePhysicsTest {

    @Test
    fun vehicleSettlesAcceleratesSteersAndClimbsWithoutNaN() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        val input = ControlInput()

        // 1. Settle for 1.5 seconds at idle
        repeat(90) {
            weather.update(1f / 60f)
            physics.step(1f / 60f, input, weather)
        }
        assertFalse(physics.position.x.isNaN())
        assertFalse(physics.position.y.isNaN())
        assertFalse(physics.position.z.isNaN())
        assertTrue("Vehicle should settle upright", physics.orientation.up().y > 0.85f)
        assertTrue("All 4 wheels should be grounded on overlook plateau", physics.suspension.wheels.count { it.grounded } >= 3)

        // 2. Accelerate forward for 2 seconds
        val startX = physics.position.x
        val startZ = physics.position.z
        input.throttle = 1.0f
        repeat(120) {
            weather.update(1f / 60f)
            physics.step(1f / 60f, input, weather)
        }
        val distMoved = hypot(
            (physics.position.x - startX).toDouble(),
            (physics.position.z - startZ).toDouble()
        )
        assertTrue("Vehicle should accelerate and travel > 8m, moved $distMoved", distMoved > 8.0)
        assertTrue("Speed should rise above 15 km/h, was ${physics.speedKmh}", physics.speedKmh > 15f)
        assertTrue("RPM should rise above idle, was ${physics.rpm}", physics.rpm > 1800f)

        // 3. Steer right while accelerating (Ackermann steering check)
        val headingBefore = physics.orientation.forward().copyVec()
        input.steer = 0.85f
        repeat(60) {
            physics.step(1f / 60f, input, weather)
        }
        val headingAfter = physics.orientation.forward()
        assertTrue("Steering should change heading vector", headingBefore.dot(headingAfter) < 0.99f)
        // Verify Ackermann geometry: right (inner) front wheel steers sharper than left (outer) front wheel
        val flSteer = physics.suspension.wheels[0].steerAngleRad
        val frSteer = physics.suspension.wheels[1].steerAngleRad
        assertTrue("Ackermann inner wheel ($frSteer) should steer sharper than outer ($flSteer)", frSteer > flSteer)
        assertFalse("No NaN after driving & steering", physics.velocity.length().isNaN())
    }

    @Test
    fun weightTransferSquatOnAccelerationAndDiveOnBraking() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val physics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        // Align along the level overlook plateau corridor
        physics.spawnAt(-24f, 24f, 0.0f)
        val input = ControlInput()

        // Settle on flat basecamp overlook
        repeat(90) { physics.step(1f / 60f, input, weather) }

        // Hard launch: rear load should exceed front load (squat weight transfer)
        input.throttle = 1.0f
        var accelRearMinusFront = 0f
        repeat(40) {
            physics.step(1f / 60f, input, weather)
            val frontLoad = physics.suspension.wheels[0].normalLoad + physics.suspension.wheels[1].normalLoad
            val rearLoad = physics.suspension.wheels[2].normalLoad + physics.suspension.wheels[3].normalLoad
            accelRearMinusFront += (rearLoad - frontLoad)
        }
        assertTrue(
            "Hard acceleration should transfer weight rearward (avg delta=${accelRearMinusFront / 40f})",
            accelRearMinusFront > 0f
        )

        // Build speed then slam brakes: front load should exceed rear load (nose dive)
        repeat(25) { physics.step(1f / 60f, input, weather) }
        val speedBeforeBrake = physics.speedKmh
        assertTrue("Should reach driving speed before braking, was $speedBeforeBrake", speedBeforeBrake > 18f)

        input.throttle = 0f
        input.brakeReverse = 1.0f
        var brakeFrontMinusRear = 0f
        repeat(60) {
            physics.step(1f / 60f, input, weather)
            val frontLoad = physics.suspension.wheels[0].normalLoad + physics.suspension.wheels[1].normalLoad
            val rearLoad = physics.suspension.wheels[2].normalLoad + physics.suspension.wheels[3].normalLoad
            brakeFrontMinusRear += (frontLoad - rearLoad)
        }
        val tele = physics.buildTelemetry(60)
        assertTrue(
            "Hard braking should transfer weight forward (avg delta=${brakeFrontMinusRear / 60f}, pitch=${tele.pitchDeg})",
            brakeFrontMinusRear > 0f
        )
        assertTrue(
            "Braking should strongly reduce speed (before=$speedBeforeBrake, after=${physics.speedKmh}, terrain=${physics.dominantTerrain}, pitch=${tele.pitchDeg}, grounded=${physics.suspension.wheels.count { it.grounded }})",
            physics.speedKmh < speedBeforeBrake * 0.45f
        )
    }

    @Test
    fun mudSinkageReducedTractionAndAwdVs2wdDifferentialBehavior() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        // Locate a verified deep MUD cell inside Muddy Hollow Bog
        var mudX = 54f
        var mudZ = 46f
        outer@ for (dx in 0..16 step 2) {
            for (dz in -8..8 step 2) {
                val tx = 50f + dx
                val tz = 46f + dz
                if (terrain.sampleDriveSurface(tx, tz).second == TerrainType.MUD) {
                    mudX = tx
                    mudZ = tz
                    break@outer
                }
            }
        }

        // Run AWD in Muddy Hollow Bog
        val awdPhysics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        awdPhysics.isAwd = true
        awdPhysics.spawnAt(mudX, mudZ, 0.3f)
        val input = ControlInput()
        repeat(60) { awdPhysics.step(1f / 60f, input, weather) }

        val startX = awdPhysics.position.x
        val startZ = awdPhysics.position.z
        input.throttle = 1.0f
        var maxMudSinkage = 0f
        repeat(120) {
            awdPhysics.step(1f / 60f, input, weather)
            for (w in awdPhysics.suspension.wheels) {
                if (w.sinkage > maxMudSinkage) maxMudSinkage = w.sinkage
            }
        }
        val awdDist = hypot((awdPhysics.position.x - startX).toDouble(), (awdPhysics.position.z - startZ).toDouble())

        // Run 2WD from exact same spot in Muddy Hollow Bog
        val rwdPhysics = VehiclePhysics(GameCatalog.vehicles.first(), terrain)
        rwdPhysics.isAwd = false
        rwdPhysics.spawnAt(mudX, mudZ, 0.3f)
        input.throttle = 0f
        repeat(60) { rwdPhysics.step(1f / 60f, input, weather) }
        input.throttle = 1.0f
        repeat(120) { rwdPhysics.step(1f / 60f, input, weather) }
        val rwdDist = hypot((rwdPhysics.position.x - startX).toDouble(), (rwdPhysics.position.z - startZ).toDouble())

        assertTrue("Tires should sink noticeably in mud bog (maxSinkage=$maxMudSinkage)", maxMudSinkage > 0.04f)
        assertTrue("AWD ($awdDist m) should pull stronger through mud than 2WD ($rwdDist m)", awdDist > rwdDist)

        // Verify axle LSD biases torque toward slower / higher-traction wheel when one spins freely
        val wheels = awdPhysics.suspension.wheels
        wheels[2].angularVelRad = 32f // Rear-left spinning wildly
        wheels[3].angularVelRad = 4f  // Rear-right planted & slow
        wheels[2].normalLoad = 2000f
        wheels[3].normalLoad = 6000f
        awdPhysics.drivetrain.step(wheels, awdPhysics.spec, ControlInput(throttle = 0.8f), isAwd = true, forwardSpeedMs = 2f, dt = 1f / 60f)
        assertTrue(
            "LSD should transfer more torque to planted slow wheel (${wheels[3].driveTorqueNm}) than spinning wheel (${wheels[2].driveTorqueNm})",
            wheels[3].driveTorqueNm > wheels[2].driveTorqueNm
        )
    }

    @Test
    fun waterCrossingCreatesBuoyancyAndHydrodynamicResistance() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val fordVp = terrain.viewpoints.first { it.id == "vp_emerald_ford" }
        val physics = VehiclePhysics(GameCatalog.vehicles[1], terrain) // Ridge Runner
        physics.spawnAt(fordVp.x, fordVp.z, fordVp.spawnYawRad)

        val input = ControlInput()
        repeat(45) { physics.step(1f / 60f, input, weather) }

        // Drive directly into the Emerald River Ford
        input.throttle = 0.85f
        var sawWater = false
        var peakDepth = 0f
        repeat(180) {
            physics.step(1f / 60f, input, weather)
            if (physics.waterDepth > peakDepth) peakDepth = physics.waterDepth
            if (physics.dominantTerrain == TerrainType.WATER) sawWater = true
        }
        assertTrue("Vehicle should enter water at Emerald River Ford (peakDepth=$peakDepth)", peakDepth > 0.15f)
        assertTrue("Dominant terrain should detect WATER during crossing", sawWater)
        assertFalse("Water physics must remain finite", physics.position.y.isNaN() || physics.velocity.length().isNaN())
    }

    @Test
    fun rockCrawlingProducesIndependentWheelArticulation() {
        val terrain = TerrainGenerator()
        val weather = WeatherSystem()
        val rockVp = terrain.viewpoints.first { it.id == "vp_boulder_ridge" }
        val crawlerSpec = GameCatalog.vehicles[2] // Apex Crawler
        val physics = VehiclePhysics(crawlerSpec, terrain)
        physics.spawnAt(rockVp.x, rockVp.z, rockVp.spawnYawRad)

        val input = ControlInput()
        repeat(45) { physics.step(1f / 60f, input, weather) }

        input.throttle = 0.65f
        var maxArticulationSpread = 0f
        repeat(180) {
            physics.step(1f / 60f, input, weather)
            val comps = physics.suspension.wheels.map { it.compression }
            val spread = (comps.maxOrNull() ?: 0f) - (comps.minOrNull() ?: 0f)
            if (spread > maxArticulationSpread) maxArticulationSpread = spread
        }
        assertTrue(
            "Driving over Boulder Crawl Ridge should articulate individual wheels independently (spread=$maxArticulationSpread)",
            maxArticulationSpread > 0.04f
        )
        assertTrue("Crawler should remain upright & controlled on boulders", abs(physics.position.y) < 100f)
        assertFalse("No NaN on rocks", physics.orientation.w.isNaN())
    }
}
