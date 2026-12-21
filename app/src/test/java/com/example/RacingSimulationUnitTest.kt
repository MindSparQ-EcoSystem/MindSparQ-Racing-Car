package com.example

import com.example.ai.RaceSimulation
import com.example.model.ControlInput
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.GameSettings
import com.example.model.TuningConfig
import com.example.model.withTuning
import com.example.physics.VehiclePhysics
import com.example.world.MountainRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RacingSimulationUnitTest {

    @Test
    fun continuous24kmRouteHasAllSixStagesAndZeroDiscontinuities() {
        var prev = MountainRoute.sampleAt(0f)
        val seenStages = mutableSetOf(prev.stageIndex)
        var tunnelCount = 0
        var bridgeCount = 0

        var s = 4f
        while (s <= MountainRoute.TOTAL_LENGTH_M) {
            val cur = MountainRoute.sampleAt(s)
            seenStages.add(cur.stageIndex)
            if (cur.isTunnel) tunnelCount++
            if (cur.isBridge) bridgeCount++

            assertFalse("X must be finite at $s", cur.x.isNaN())
            assertFalse("Y must be finite at $s", cur.y.isNaN())
            assertFalse("Z must be finite at $s", cur.z.isNaN())
            assertTrue("Elevation must be continuous at $s", abs(cur.y - prev.y) < 0.55f)
            prev = cur
            s += 4f
        }

        assertEquals(setOf(0, 1, 2, 3, 4, 5), seenStages)
        assertTrue("Route should include mountain tunnels", tunnelCount > 100)
        assertTrue("Route should include mountain bridges", bridgeCount > 50)
    }

    @Test
    fun vehiclePhysicsAcceleratesSteersInCorrectOpenGlDirectionBrakesAndRepairs() {
        val car = VehiclePhysics(GameCatalog.vehicleById("mindsparq_v10"))
        car.resetAt(startS = 24f)

        // Accelerate full throttle for 4 seconds
        repeat(240) {
            car.step(
                frameDt = 1f / 60f,
                input = ControlInput(throttle = 1f),
                gripMultiplier = 1f,
                manualTransmission = false,
                absEnabled = true,
                tcsEnabled = true
            )
        }

        assertTrue("Car should accelerate above 120 km/h", car.forwardSpeedMs * 3.6f > 120f)
        assertTrue("Car should advance down the mountain pass", car.s > 90f)
        assertTrue("Auto gearbox should shift up beyond 1st gear", car.gear >= 2)

        // Steer RIGHT (+0.8f): in OpenGL facing +Z with +Y up, screen-right is negative yaw & negative lateralOffset
        val latBefore = car.lateralOffset
        repeat(45) {
            car.step(
                frameDt = 1f / 60f,
                input = ControlInput(throttle = 0.5f, steer = 0.8f),
                gripMultiplier = 1f,
                manualTransmission = false,
                absEnabled = true,
                tcsEnabled = true
            )
        }
        assertTrue("Right steer input should move toward OpenGL screen-right (negative lateralOffset)", car.lateralOffset < latBefore - 0.3f)

        // Hard brake with ABS
        repeat(180) {
            car.step(
                frameDt = 1f / 60f,
                input = ControlInput(brake = 1f),
                gripMultiplier = 1f,
                manualTransmission = false,
                absEnabled = true,
                tcsEnabled = true
            )
        }
        assertTrue("Hard braking should significantly reduce speed", car.forwardSpeedMs < 10f)

        // Verify damage and repair recovery
        car.applyCarImpact(deltaLat = 0.5f, speedLossFactor = 0.7f, intensity = 0.9f)
        assertTrue("Impact should register chassis damage", car.damage > 0f)
        car.repairAndRecover()
        assertEquals(0f, car.damage, 0.001f)
    }

    @Test
    fun performanceTuningUpgradesBoostHorsepowerGripAndWeightReduction() {
        val stock = GameCatalog.vehicleById("mindsparq_s6")
        val tuned = stock.withTuning(
            TuningConfig(
                engineStage = 3,
                aeroStage = 3,
                tireStage = 2,
                brakeSuspStage = 2,
                finalDriveScale = 1.08f
            )
        )
        assertTrue("Engine Stage 3 should boost horsepower", tuned.horsepower > stock.horsepower + 100)
        assertTrue("Aero Stage 3 should reduce vehicle weight", tuned.massKg < stock.massKg - 150f)
        assertTrue("Track Slicks should raise tire grip", tuned.tireGrip > stock.tireGrip * 1.15f)
        assertTrue("Coilovers should raise brake strength", tuned.brakeStrength > stock.brakeStrength * 1.15f)
    }

    @Test
    fun timeTrialStageSelectionStartsAndFinishesSelected4KmStage() {
        val sim = RaceSimulation()
        sim.startSession(
            gameMode = GameMode.TIME_TRIAL,
            vehicleSpec = GameCatalog.vehicleById("mindsparq_s6"),
            startStageIndex = 0,
            gameSettings = GameSettings(),
            previousBestTimeSec = null,
            previousGhost = emptyList(),
            timeTrialStageIndex = 3 // Stage 04: Mountain Tunnel (12-16 km)
        )

        assertEquals(12000f, sim.routeStartMeters, 0.1f)
        assertEquals(16000f, sim.routeFinishMeters, 0.1f)
        assertTrue("Player should start inside Stage 04 (12 km)", sim.player.s in 12000f..12050f)

        // Verify Stage Profile extraction for Stage 04 detects tunnels
        val profile = MountainRoute.extractStageProfile(12000f, 16000f)
        assertTrue("Stage 04 profile should detect mountain tunnels", profile.hasTunnels)
    }

    @Test
    fun roadRaceCountdownLightsHoldGridThenLaunchWithRadarAndAiRivals() {
        val sim = RaceSimulation()
        sim.startSession(
            gameMode = GameMode.ROAD_RACE,
            vehicleSpec = GameCatalog.vehicleById("mindsparq_s6"),
            startStageIndex = 0,
            gameSettings = GameSettings(),
            previousBestTimeSec = null,
            previousGhost = emptyList()
        )

        val opponents = sim.snapshotOpponents()
        assertEquals("Road Race must spawn 5 AI opponents", 5, opponents.size)
        assertEquals("Player starts P6 on the 6-car grid", 6, sim.computeCurrentPosition())

        // During 3-2-1 countdown (~3s), car stays staged at start line while beeps fire
        val beeps = mutableListOf<Int>()
        repeat(150) { // 2.5 seconds into countdown
            val fb = sim.stepDriving(1f / 60f, ControlInput(throttle = 1f)) { _, _ -> }
            fb.countdownBeepStage?.let { beeps.add(it) }
        }
        assertEquals("Car must stay staged during red lights", 24f, sim.player.s, 0.05f)
        assertTrue("Red countdown lights 3, 2, 1 should trigger", beeps.containsAll(listOf(3, 2, 1)))
        assertTrue("Proximity radar should detect nearby starting grid rivals", sim.buildTelemetry(60).nearbyRadarCars.isNotEmpty())

        // Finish countdown + drive 2.5 seconds after GO!
        repeat(190) {
            val fb = sim.stepDriving(1f / 60f, ControlInput(throttle = 1f)) { _, _ -> }
            fb.countdownBeepStage?.let { beeps.add(it) }
        }
        assertTrue("Green GO! launch tone should trigger", beeps.contains(-1))
        val telemetry = sim.buildTelemetry(fps = 60)
        assertTrue("Race timer should advance after GO!", telemetry.elapsedTimeSec > 2.0f)
        assertTrue("Player should launch down the road after GO!", telemetry.distanceMeters > 50f)

        // Verify per-car record keys distinguish both vehicle and stage
        val s6Stage0 = com.example.data.carStageRecordKey(0, "mindsparq_s6")
        val v10Stage0 = com.example.data.carStageRecordKey(0, "mindsparq_v10")
        assertFalse("Per-car record keys must be distinct per vehicle", s6Stage0 == v10Stage0)
    }

    @Test
    fun fullDamageWrecksAndStopsVehicleUntilRepaired() {
        val car = VehiclePhysics(GameCatalog.vehicleById("mindsparq_s6"))
        car.resetAt(startS = 50f)

        // Drive up to speed
        repeat(150) {
            car.step(1f / 60f, ControlInput(throttle = 1f), 1f, false, true, true)
        }
        assertTrue("Car should be moving before wreck", car.forwardSpeedMs > 15f)

        // Reach 100% damage -> must immobilize & stall engine even if gas is held down
        car.damage = 1.0f
        assertTrue("Car must report wrecked at 100% damage", car.isWrecked)

        repeat(240) {
            car.step(1f / 60f, ControlInput(throttle = 1f), 1f, false, true, true)
        }
        assertEquals("Wrecked car must come to a full stop even with throttle held", 0f, car.forwardSpeedMs, 0.1f)
        assertEquals("Wrecked car engine RPM must drop to 0", 0f, car.rpm, 1f)

        // Repair restores drivable state
        car.repairAndRecover()
        assertFalse("Repaired car must no longer be wrecked", car.isWrecked)
        repeat(90) {
            car.step(1f / 60f, ControlInput(throttle = 1f), 1f, false, true, true)
        }
        assertTrue("Repaired car must accelerate again", car.forwardSpeedMs > 8f)
    }
}
