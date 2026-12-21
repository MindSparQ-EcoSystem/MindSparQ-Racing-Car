package com.example.ai

import com.example.model.CameraMode
import com.example.model.ControlInput
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.GameSettings
import com.example.model.GhostSample
import com.example.model.OpponentSnapshot
import com.example.model.RadarCar
import com.example.model.RaceStanding
import com.example.model.RearMirrorCar
import com.example.model.SectorRecord
import com.example.model.TelemetrySnapshot
import com.example.model.TimeOfDay
import com.example.model.VehicleSpec
import com.example.physics.CollisionEvent
import com.example.physics.VehiclePhysics
import com.example.world.MountainRoute
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

data class SimulationStepFeedback(
    val collisionIntensity: Float = 0f,
    val gearShifted: Boolean = false,
    val onCurb: Boolean = false,
    val speedNorm: Float = 0f,
    val countdownBeepStage: Int? = null // 3, 2, 1 for red lights; -1 for GO! green light
)

private class AiCarAgent(
    val id: Int,
    val driverName: String,
    val vehicleSpec: VehicleSpec,
    val paintId: String,
    val skill: Float,
    val preferredLane: Float,
    val isTraffic: Boolean = false,
    val direction: Float = 1f
) {
    var s: Float = 0f
    var lateralOffset: Float = preferredLane
    var targetLane: Float = preferredLane
    var speedMs: Float = 0f
    var wheelSpinRad: Float = 0f
    var steerRad: Float = 0f
    var braking: Boolean = false
    var finished: Boolean = false
    var finishTimeSec: Float = 0f
    var overtakeCooldown: Float = 0f

    fun toSnapshot(): OpponentSnapshot {
        val sample = MountainRoute.sampleAt(s)
        val pos = MountainRoute.roadToWorld(s, lateralOffset, heightOffset = 0.02f)
        val yaw = if (direction >= 0f) sample.heading else sample.heading + PI.toFloat()
        val pitch = atan2((sample.grade * direction).toDouble(), 1.0).toFloat()
        val roll = sample.banking + (steerRad * speedMs * 0.0022f).coerceIn(-0.07f, 0.07f)
        return OpponentSnapshot(
            id = id,
            driverName = driverName,
            vehicleId = vehicleSpec.id,
            paintId = paintId,
            s = s,
            lateralOffset = lateralOffset,
            worldX = pos[0],
            worldY = pos[1],
            worldZ = pos[2],
            yawRad = yaw,
            pitchRad = pitch,
            rollRad = roll,
            wheelSpinRad = wheelSpinRad,
            steerRad = steerRad,
            braking = braking,
            speedKmh = abs(speedMs) * 3.6f,
            isTraffic = isTraffic,
            isGhost = false
        )
    }
}

/**
 * Coordinates the full MindSparQ Mountain Racing simulation across all 3 modes:
 * - FREE_DRIVE: 24 km exploration, ambient two-way traffic, cruise control, photo mode
 * - TIME_TRIAL: Stage-by-stage or full 24 km timed runs, 3-2-1 countdown, per-car ghosts
 * - ROAD_RACE: 6-car starting grid with 3-2-1 launch lights vs 5 competitive AI rivals
 */
class RaceSimulation {
    val player = VehiclePhysics(GameCatalog.vehicles.first())
    private val aiCars = mutableListOf<AiCarAgent>()

    @Volatile var mode: GameMode = GameMode.FREE_DRIVE
    @Volatile var settings: GameSettings = GameSettings()
    @Volatile var cameraMode: CameraMode = CameraMode.CHASE
    @Volatile var headlightsManual: Boolean = false
    @Volatile var isPaused: Boolean = false
    @Volatile var isPhotoMode: Boolean = false
    @Volatile var sessionVersion: Int = 0

    // Attract-mode showcase car cruising on menu screen
    var attractS: Float = 180f
    var attractWheelSpin: Float = 0f

    // Pre-race 3-2-1-GO countdown state
    private var countdownTimerSec: Float = 0f
    private var lastCountdownStage: Int = 0
    private var goFlashTimerSec: Float = 0f

    // Session timing, sectors, ghost & results
    var elapsedTimeSec: Float = 0f
    var penaltyTimeSec: Float = 0f
    var routeStartMeters: Float = 0f
    var routeFinishMeters: Float = MountainRoute.TOTAL_LENGTH_M
    var selectedTimeTrialStage: Int? = null
    private var lastSectorReached: Int = 0
    private val sectorSplits = mutableListOf<SectorRecord>()
    private var sectorBannerText: String? = null
    private var sectorBannerTimer: Float = 0f
    private var penaltyBannerText: String? = null
    private var penaltyBannerTimer: Float = 0f
    private var penaltyCooldown: Float = 0f

    var finished: Boolean = false
    var newBestTime: Boolean = false
    var bestTimeSec: Float? = null
    var savedGhost: List<GhostSample> = emptyList()
    private val currentRecording = mutableListOf<GhostSample>()
    private var ghostRecordTimer: Float = 0f
    var activeGhostSnapshot: OpponentSnapshot? = null
    private var ghostDeltaSec: Float? = null

    private var cachedStandings: List<RaceStanding> = emptyList()
    private var lastGear: Int = 1
    private var playerOnCurb: Boolean = false

    fun startSession(
        gameMode: GameMode,
        vehicleSpec: VehicleSpec,
        startStageIndex: Int,
        gameSettings: GameSettings,
        previousBestTimeSec: Float?,
        previousGhost: List<GhostSample>,
        timeTrialStageIndex: Int? = null,
        enableCountdown: Boolean = (gameMode != GameMode.FREE_DRIVE)
    ) {
        sessionVersion++
        mode = gameMode
        settings = gameSettings
        selectedTimeTrialStage = if (gameMode == GameMode.TIME_TRIAL) timeTrialStageIndex else null
        isPaused = false
        isPhotoMode = false
        finished = false
        newBestTime = false
        bestTimeSec = previousBestTimeSec
        savedGhost = previousGhost
        currentRecording.clear()
        ghostRecordTimer = 0f
        activeGhostSnapshot = null
        ghostDeltaSec = null
        elapsedTimeSec = 0f
        penaltyTimeSec = 0f
        sectorSplits.clear()
        sectorBannerText = null
        sectorBannerTimer = 0f
        penaltyBannerText = null
        penaltyBannerTimer = 0f
        penaltyCooldown = 0f
        cachedStandings = emptyList()
        aiCars.clear()
        playerOnCurb = false

        // Pre-race 3-2-1-GO staging lights for Road Race & Time Trial
        if (enableCountdown) {
            countdownTimerSec = 3.05f
            lastCountdownStage = 4 // ensures first frame triggers stage 3 beep
            goFlashTimerSec = 0f
        } else {
            countdownTimerSec = 0f
            lastCountdownStage = 0
            goFlashTimerSec = 0f
        }

        val startS = when {
            gameMode == GameMode.TIME_TRIAL && timeTrialStageIndex != null -> {
                val idx = timeTrialStageIndex.coerceIn(0, 5)
                routeStartMeters = idx * 4000f
                routeFinishMeters = ((idx + 1) * 4000f).coerceAtMost(MountainRoute.TOTAL_LENGTH_M)
                routeStartMeters + 24f
            }
            gameMode == GameMode.FREE_DRIVE -> {
                routeStartMeters = 0f
                routeFinishMeters = MountainRoute.TOTAL_LENGTH_M
                startStageIndex.coerceIn(0, 5) * 4000f + 24f
            }
            else -> {
                routeStartMeters = 0f
                routeFinishMeters = MountainRoute.TOTAL_LENGTH_M
                24f
            }
        }
        lastSectorReached = if (selectedTimeTrialStage != null) 0 else (startS / 4000f).toInt().coerceIn(0, 5)

        val playerStartLat = if (gameMode == GameMode.ROAD_RACE) 1.85f else 0f
        player.resetAt(startS = startS, startLateral = playerStartLat, newSpec = vehicleSpec)
        lastGear = player.gear

        when (gameMode) {
            GameMode.ROAD_RACE -> spawnRaceOpponents(startS)
            GameMode.FREE_DRIVE -> spawnFreeDriveTraffic(startS)
            GameMode.TIME_TRIAL -> {
                currentRecording.add(GhostSample(0f, player.s, player.lateralOffset, 0f, 0f))
            }
        }
    }

    fun currentCountdownStage(): Int {
        return when {
            countdownTimerSec > 2.0f -> 3
            countdownTimerSec > 1.0f -> 2
            countdownTimerSec > 0.0f -> 1
            goFlashTimerSec > 0.0f -> -1 // GO! green flash
            else -> 0
        }
    }

    private fun spawnRaceOpponents(playerStartS: Float) {
        val rivalProfiles = listOf(
            Triple("A. Rossi", "mindsparq_v10", "alpine_crimson"),
            Triple("K. Vance", "mindsparq_s6", "sunburst_ochre"),
            Triple("M. Lindqvist", "mindsparq_v10", "glacier_pearl"),
            Triple("S. Takahashi", "mindsparq_s6", "passo_cobalt"),
            Triple("L. Moreau", "mindsparq_classic", "emerald_corsa")
        )
        val gridOffsets = listOf(
            30f to -1.85f,
            24f to 1.85f,
            18f to -1.85f,
            12f to 1.85f,
            6f to -1.85f
        )
        rivalProfiles.forEachIndexed { idx, (name, carId, paintId) ->
            val spec = GameCatalog.vehicleById(carId)
            val (sOff, lat) = gridOffsets[idx]
            val skill = (1.03f - idx * 0.032f) * settings.difficulty.aiPaceFactor
            val agent = AiCarAgent(
                id = idx + 1,
                driverName = name,
                vehicleSpec = spec,
                paintId = paintId,
                skill = skill,
                preferredLane = lat,
                isTraffic = false,
                direction = 1f
            ).apply {
                s = playerStartS + sOff
                lateralOffset = lat
                targetLane = lat
                speedMs = 0f
            }
            aiCars.add(agent)
        }
    }

    private fun spawnFreeDriveTraffic(playerStartS: Float) {
        val paints = listOf("glacier_pearl", "carbon_stealth", "passo_cobalt", "sunburst_ochre", "emerald_corsa", "alpine_crimson")
        val cars = listOf("mindsparq_s6", "mindsparq_classic", "mindsparq_s6", "mindsparq_classic", "mindsparq_v10", "mindsparq_s6")
        for (i in 0 until 6) {
            val oncoming = i % 2 == 1
            val lane = if (oncoming) -2.2f else 2.2f
            val offsetS = 140f + i * 165f
            val agent = AiCarAgent(
                id = 100 + i,
                driverName = "Traffic",
                vehicleSpec = GameCatalog.vehicleById(cars[i]),
                paintId = paints[i],
                skill = 0.55f,
                preferredLane = lane,
                isTraffic = true,
                direction = if (oncoming) -1f else 1f
            ).apply {
                s = (playerStartS + offsetS).coerceIn(60f, MountainRoute.TOTAL_LENGTH_M - 80f)
                lateralOffset = lane
                targetLane = lane
                speedMs = if (oncoming) 18f else 21f
            }
            aiCars.add(agent)
        }
    }

    fun stepAttractMode(dt: Float) {
        val clamped = dt.coerceIn(0f, 0.05f)
        attractS = (attractS + 34f * clamped) % (MountainRoute.TOTAL_LENGTH_M - 400f)
        attractWheelSpin = (attractWheelSpin + (34f / 0.34f) * clamped) % (2f * PI.toFloat())
    }

    fun stepDriving(
        dt: Float,
        input: ControlInput,
        onTimeTrialFinished: (totalTimeSec: Float, ghost: List<GhostSample>) -> Unit
    ): SimulationStepFeedback {
        if (isPaused || isPhotoMode) return SimulationStepFeedback()
        val clampedDt = dt.coerceIn(0f, 0.05f)

        // Handle 3-2-1-GO launch countdown
        var countdownBeep: Int? = null
        if (countdownTimerSec > 0f) {
            countdownTimerSec = max(0f, countdownTimerSec - clampedDt)
            val stageNow = when {
                countdownTimerSec > 2.0f -> 3
                countdownTimerSec > 1.0f -> 2
                countdownTimerSec > 0.0f -> 1
                else -> -1 // GO!
            }
            if (stageNow != lastCountdownStage) {
                lastCountdownStage = stageNow
                countdownBeep = stageNow
                if (stageNow == -1) {
                    goFlashTimerSec = 1.05f
                }
            }
            // While staged on the grid (3-2-1), allow free-revving engine audio without rolling forward
            if (countdownTimerSec > 0f) {
                val targetRev = player.spec.idleRpm + input.throttle.coerceIn(0f, 1f) * (player.spec.redlineRpm - player.spec.idleRpm) * 0.82f
                player.rpm += (targetRev - player.rpm) * (12f * clampedDt).coerceAtMost(1f)
                player.brakingLightsOn = input.brake > 0.1f || input.handbrake
                return SimulationStepFeedback(countdownBeepStage = countdownBeep)
            }
        } else if (goFlashTimerSec > 0f) {
            goFlashTimerSec = max(0f, goFlashTimerSec - clampedDt)
        }

        // Update timers & banners
        if (sectorBannerTimer > 0f) {
            sectorBannerTimer = max(0f, sectorBannerTimer - clampedDt)
            if (sectorBannerTimer <= 0f) sectorBannerText = null
        }
        if (penaltyBannerTimer > 0f) {
            penaltyBannerTimer = max(0f, penaltyBannerTimer - clampedDt)
            if (penaltyBannerTimer <= 0f) penaltyBannerText = null
        }
        if (penaltyCooldown > 0f) penaltyCooldown = max(0f, penaltyCooldown - clampedDt)

        if (!finished) {
            elapsedTimeSec += clampedDt
        }

        val gripMult = settings.weather.gripMultiplier
        val wallCollision: CollisionEvent? = if (!finished) {
            player.step(
                frameDt = clampedDt,
                input = input,
                gripMultiplier = gripMult,
                manualTransmission = settings.manualTransmission,
                absEnabled = settings.absEnabled,
                tcsEnabled = settings.tcsEnabled,
                steeringSensitivity = settings.steeringSensitivity
            )
        } else {
            player.step(
                frameDt = clampedDt,
                input = ControlInput(throttle = 0f, brake = 0.65f, steer = 0f),
                gripMultiplier = gripMult,
                manualTransmission = false,
                absEnabled = true,
                tcsEnabled = true
            )
        }

        val gearShifted = player.gear != lastGear
        lastGear = player.gear

        val road = MountainRoute.sampleAt(player.s)
        val absSpeedMs = abs(player.forwardSpeedMs)
        playerOnCurb = absSpeedMs > 4.5f && abs(player.lateralOffset) > (road.halfWidth - 0.55f)

        var collisionImpact = wallCollision?.intensity ?: 0f

        // Update AI racers or Free Drive traffic + car-to-car collisions
        val carImpact = updateAiVehicles(clampedDt, gripMult)
        if (carImpact > collisionImpact) collisionImpact = carImpact

        // Time Trial penalty for heavy collision
        if (mode == GameMode.TIME_TRIAL && !finished && collisionImpact > 0.32f && penaltyCooldown <= 0f) {
            penaltyTimeSec += 2.0f
            penaltyCooldown = 3.0f
            penaltyBannerText = "+2.0s COLLISION PENALTY"
            penaltyBannerTimer = 2.6f
        }

        // Sector progression check (1 km splits for single-stage Time Trial, 4 km stages for full route)
        val ttStage = selectedTimeTrialStage
        if (ttStage != null && !finished) {
            val stageProgress = (player.s - routeStartMeters).coerceAtLeast(0f)
            val subSector = (stageProgress / 1000f).toInt().coerceIn(0, 3)
            if (subSector > lastSectorReached) {
                sectorSplits.add(
                    SectorRecord(
                        sectorIndex = lastSectorReached,
                        stageName = "KM ${lastSectorReached + 1} SPLIT",
                        splitTimeSec = elapsedTimeSec + penaltyTimeSec,
                        deltaSec = ghostDeltaSec
                    )
                )
                lastSectorReached = subSector
                sectorBannerText = "SECTOR $subSector CLEAR · ${GameCatalog.stages[ttStage].name.uppercase()}"
                sectorBannerTimer = 2.6f
            }
        } else if (!finished) {
            val currentStageIdx = (player.s / 4000f).toInt().coerceIn(0, 5)
            if (currentStageIdx > lastSectorReached) {
                val completedStage = GameCatalog.stages[lastSectorReached]
                sectorSplits.add(
                    SectorRecord(
                        sectorIndex = lastSectorReached,
                        stageName = completedStage.name,
                        splitTimeSec = elapsedTimeSec + penaltyTimeSec,
                        deltaSec = ghostDeltaSec
                    )
                )
                lastSectorReached = currentStageIdx
                val enteredStage = GameCatalog.stages[currentStageIdx]
                sectorBannerText = "${enteredStage.code} · ${enteredStage.name.uppercase()}"
                sectorBannerTimer = 3.2f
            }
        }

        // Ghost recording & playback in Time Trial
        if (mode == GameMode.TIME_TRIAL && !finished) {
            ghostRecordTimer += clampedDt
            if (ghostRecordTimer >= 0.25f) {
                ghostRecordTimer = 0f
                if (currentRecording.size < 4000) {
                    currentRecording.add(
                        GhostSample(
                            timeSec = elapsedTimeSec,
                            s = player.s,
                            lateralOffset = player.lateralOffset,
                            headingOffset = player.headingOffset,
                            speedKmh = absSpeedMs * 3.6f
                        )
                    )
                }
            }
            updateGhostPlayback()
        } else {
            activeGhostSnapshot = null
            ghostDeltaSec = null
        }

        // Finish line detection
        if (!finished && player.s >= routeFinishMeters - 20f) {
            finished = true
            val totalTime = elapsedTimeSec + penaltyTimeSec
            val finalLabel = if (ttStage != null) {
                "${GameCatalog.stages[ttStage].name} FINISH"
            } else {
                GameCatalog.stages.last().name
            }
            sectorSplits.add(
                SectorRecord(
                    sectorIndex = if (ttStage != null) 3 else 5,
                    stageName = finalLabel,
                    splitTimeSec = totalTime,
                    deltaSec = ghostDeltaSec
                )
            )
            if (mode == GameMode.TIME_TRIAL) {
                currentRecording.add(GhostSample(elapsedTimeSec, player.s, player.lateralOffset, player.headingOffset, 0f))
                if (bestTimeSec == null || totalTime < bestTimeSec!!) {
                    newBestTime = true
                    bestTimeSec = totalTime
                    onTimeTrialFinished(totalTime, currentRecording.toList())
                }
            } else if (mode == GameMode.ROAD_RACE) {
                cachedStandings = buildFinalStandings(totalTime)
            }
        }

        return SimulationStepFeedback(
            collisionIntensity = collisionImpact,
            gearShifted = gearShifted,
            onCurb = playerOnCurb,
            speedNorm = (absSpeedMs / 65f).coerceIn(0f, 1f),
            countdownBeepStage = countdownBeep
        )
    }

    private fun updateAiVehicles(dt: Float, gripMult: Float): Float {
        var maxImpact = 0f

        for (ai in aiCars) {
            if (ai.isTraffic) {
                val targetSpeed = if (ai.direction > 0f) 21.5f else 19.0f
                ai.speedMs += (targetSpeed - ai.speedMs) * (2.5f * dt).coerceAtMost(1f)
                ai.s += ai.speedMs * ai.direction * dt
                val road = MountainRoute.sampleAt(ai.s)
                ai.lateralOffset += (ai.preferredLane - ai.lateralOffset) * (3f * dt).coerceAtMost(1f)
                ai.wheelSpinRad = (ai.wheelSpinRad + (ai.speedMs / 0.34f) * dt) % (2f * PI.toFloat())
                ai.steerRad = (road.curvature * 14f * ai.direction).coerceIn(-0.35f, 0.35f)
                ai.braking = false

                val relS = ai.s - player.s
                if (relS < -180f || relS > 1100f || ai.s <= 40f || ai.s >= MountainRoute.TOTAL_LENGTH_M - 60f) {
                    val spawnOffset = 420f + ((ai.id * 97) % 420).toFloat()
                    ai.s = (player.s + spawnOffset).coerceIn(80f, MountainRoute.TOTAL_LENGTH_M - 80f)
                }
            } else {
                if (ai.overtakeCooldown > 0f) ai.overtakeCooldown = max(0f, ai.overtakeCooldown - dt)
                val road = MountainRoute.sampleAt(ai.s)
                val maxCurv = MountainRoute.maxAbsCurvatureAhead(ai.s, lookAheadM = 125f)

                val cornerLimitMs = if (maxCurv > 0.002f) {
                    kotlin.math.sqrt((9.81f * ai.vehicleSpec.tireGrip * gripMult * 0.86f) / maxCurv)
                } else {
                    82f
                }
                val topCarMs = (62f + ai.vehicleSpec.statSpeed * 22f) * ai.skill
                val gapToPlayer = ai.s - player.s
                val paceAdjust = when {
                    gapToPlayer > 320f -> 0.90f
                    gapToPlayer < -240f -> 1.07f
                    else -> 1.0f
                }
                val targetSpeedMs = min(topCarMs * paceAdjust, cornerLimitMs * (0.92f + ai.skill * 0.14f))
                    .coerceIn(18f, 84f)

                val accel = if (targetSpeedMs > ai.speedMs) {
                    ai.braking = false
                    (10.5f + ai.vehicleSpec.statAccel * 7.5f) * ai.skill
                } else {
                    ai.braking = (ai.speedMs - targetSpeedMs) > 3.0f
                    -18.5f
                }
                ai.speedMs = (ai.speedMs + accel * dt).coerceIn(0f, 86f)
                ai.s = (ai.s + ai.speedMs * dt).coerceAtMost(MountainRoute.TOTAL_LENGTH_M)

                val apexOffset = -sign(road.curvature) * (road.halfWidth * 0.42f)
                var desiredLane = if (abs(road.curvature) > 0.0045f) apexOffset else ai.preferredLane

                val dSPlayer = player.s - ai.s
                if (dSPlayer in 2f..26f && abs(player.lateralOffset - ai.lateralOffset) < 2.4f) {
                    desiredLane = if (player.lateralOffset >= 0f) -road.halfWidth * 0.55f else road.halfWidth * 0.55f
                    ai.overtakeCooldown = 1.2f
                }
                if (ai.overtakeCooldown <= 0f) {
                    ai.targetLane = desiredLane.coerceIn(-road.halfWidth + 1.3f, road.halfWidth - 1.3f)
                }
                val laneDelta = ai.targetLane - ai.lateralOffset
                ai.lateralOffset += laneDelta.coerceIn(-2.8f * dt, 2.8f * dt)
                ai.steerRad = ((road.curvature * 14f) + laneDelta * 0.08f).coerceIn(-0.42f, 0.42f)
                ai.wheelSpinRad = (ai.wheelSpinRad + (ai.speedMs / ai.vehicleSpec.wheelRadiusM) * dt) % (2f * PI.toFloat())

                if (!ai.finished && ai.s >= MountainRoute.TOTAL_LENGTH_M - 20f) {
                    ai.finished = true
                    ai.finishTimeSec = elapsedTimeSec
                }
            }

            // Car-to-car collision check with player
            val dS = ai.s - player.s
            val dLat = ai.lateralOffset - player.lateralOffset
            if (abs(dS) < 4.3f && abs(dLat) < 1.95f) {
                val relSpeed = abs(player.forwardSpeedMs - ai.speedMs * ai.direction)
                val intensity = (0.18f + relSpeed / 36f).coerceIn(0.18f, 1f)
                val pushDir = if (dLat >= 0f) -1f else 1f
                player.applyCarImpact(
                    deltaLat = pushDir * 0.45f,
                    speedLossFactor = if (dS > 0f) 0.78f else 0.90f,
                    intensity = intensity
                )
                ai.lateralOffset -= pushDir * 0.35f
                if (dS > 0f && !ai.isTraffic) {
                    ai.speedMs *= 0.94f
                }
                if (intensity > maxImpact) maxImpact = intensity
            }
        }
        return maxImpact
    }

    private fun updateGhostPlayback() {
        if (savedGhost.size < 2) {
            activeGhostSnapshot = null
            ghostDeltaSec = null
            return
        }
        val t = elapsedTimeSec
        val last = savedGhost.last()
        val sample = if (t >= last.timeSec) {
            last
        } else {
            var hi = savedGhost.binarySearch { it.timeSec.compareTo(t) }
            if (hi < 0) hi = -(hi + 1)
            val i1 = hi.coerceIn(1, savedGhost.lastIndex)
            val i0 = i1 - 1
            val a = savedGhost[i0]
            val b = savedGhost[i1]
            val frac = ((t - a.timeSec) / max(0.001f, b.timeSec - a.timeSec)).coerceIn(0f, 1f)
            GhostSample(
                timeSec = t,
                s = a.s + (b.s - a.s) * frac,
                lateralOffset = a.lateralOffset + (b.lateralOffset - a.lateralOffset) * frac,
                headingOffset = a.headingOffset + (b.headingOffset - a.headingOffset) * frac,
                speedKmh = a.speedKmh + (b.speedKmh - a.speedKmh) * frac
            )
        }

        val road = MountainRoute.sampleAt(sample.s)
        val pos = MountainRoute.roadToWorld(sample.s, sample.lateralOffset, heightOffset = 0.04f)
        val pitch = atan2(road.grade.toDouble(), 1.0).toFloat()
        activeGhostSnapshot = OpponentSnapshot(
            id = 999,
            driverName = "Ghost",
            vehicleId = player.spec.id,
            paintId = "passo_cobalt",
            s = sample.s,
            lateralOffset = sample.lateralOffset,
            worldX = pos[0],
            worldY = pos[1],
            worldZ = pos[2],
            yawRad = road.heading + sample.headingOffset,
            pitchRad = pitch,
            rollRad = road.banking,
            wheelSpinRad = (t * 25f) % (2f * PI.toFloat()),
            steerRad = 0f,
            braking = false,
            speedKmh = sample.speedKmh,
            isTraffic = false,
            isGhost = true
        )

        val distDiff = sample.s - player.s
        val refSpeed = max(14f, abs(player.forwardSpeedMs))
        ghostDeltaSec = (distDiff / refSpeed).coerceIn(-99f, 99f)
    }

    fun computeCurrentPosition(): Int {
        if (mode != GameMode.ROAD_RACE) return 1
        var ahead = 0
        for (ai in aiCars) {
            if (!ai.isTraffic && ai.s > player.s) ahead++
        }
        return ahead + 1
    }

    private fun buildFinalStandings(playerTimeSec: Float): List<RaceStanding> {
        val raw = mutableListOf<Triple<String, String, Float>>()
        raw.add(Triple("YOU", player.spec.name, playerTimeSec))
        for (ai in aiCars) {
            if (ai.isTraffic) continue
            val estTime = if (ai.finished) {
                ai.finishTimeSec
            } else {
                val remaining = (MountainRoute.TOTAL_LENGTH_M - ai.s).coerceAtLeast(0f)
                playerTimeSec + remaining / max(24f, ai.speedMs)
            }
            raw.add(Triple(ai.driverName, ai.vehicleSpec.name, estTime))
        }
        val sorted = raw.sortedBy { it.third }
        val leaderTime = sorted.first().third
        return sorted.mapIndexed { idx, (driver, car, t) ->
            RaceStanding(
                position = idx + 1,
                driverName = driver,
                vehicleName = car,
                isPlayer = driver == "YOU",
                finishTimeSec = t,
                gapSec = (t - leaderTime).coerceAtLeast(0f)
            )
        }
    }

    fun snapshotOpponents(): List<OpponentSnapshot> {
        val list = ArrayList<OpponentSnapshot>(aiCars.size + 1)
        for (ai in aiCars) {
            if (abs(ai.s - player.s) < 650f) {
                list.add(ai.toSnapshot())
            }
        }
        activeGhostSnapshot?.let { g ->
            if (abs(g.s - player.s) < 650f) list.add(g)
        }
        return list
    }

    fun isHeadlightsActive(): Boolean {
        val sample = MountainRoute.sampleAt(player.s)
        return headlightsManual || sample.isTunnel || settings.timeOfDay == TimeOfDay.DUSK_NIGHT
    }

    fun buildTelemetry(fps: Int): TelemetrySnapshot {
        val sample = MountainRoute.sampleAt(player.s)
        val stage = GameCatalog.stageForDistance(player.s)
        val oppMini = aiCars
            .filter { abs(it.s - player.s) < 760f }
            .map { MountainRoute.projectPointToMiniMap(player.s, it.s, it.lateralOffset) }
        val ghostMini = activeGhostSnapshot?.let {
            if (abs(it.s - player.s) < 760f) MountainRoute.projectPointToMiniMap(player.s, it.s, it.lateralOffset) else null
        }

        // Proximity Radar (cars within +/-38m forward/back & +/-10m laterally)
        // Note: in OpenGL +Z forward / +Y up, -lateralOffset is screen-right!
        val radarCars = ArrayList<RadarCar>(6)
        for (ai in aiCars) {
            val relFwd = ai.s - player.s
            val relLatScreenRight = -(ai.lateralOffset - player.lateralOffset)
            if (abs(relFwd) <= 38f && abs(relLatScreenRight) <= 10.5f) {
                radarCars.add(RadarCar(relLatScreenRight, relFwd, isTraffic = ai.isTraffic, isGhost = false))
            }
        }
        activeGhostSnapshot?.let { g ->
            val relFwd = g.s - player.s
            val relLatScreenRight = -(g.lateralOffset - player.lateralOffset)
            if (abs(relFwd) <= 38f && abs(relLatScreenRight) <= 10.5f) {
                radarCars.add(RadarCar(relLatScreenRight, relFwd, isTraffic = false, isGhost = true))
            }
        }

        // Rear-View Mirror cars (4m..90m directly behind player, sorted far to near)
        val mirrorHeadlights = isHeadlightsActive() || settings.timeOfDay == TimeOfDay.SUNSET
        val mirrorCars = aiCars
            .mapNotNull { ai ->
                val distBehind = player.s - ai.s
                if (distBehind in 3.5f..92f) {
                    // Mirror view flips horizontal perspective naturally: right-side of road appears on right of mirror!
                    val relLat = -(ai.lateralOffset - player.lateralOffset) / (sample.halfWidth * 1.15f)
                    RearMirrorCar(
                        relLateralNorm = relLat.coerceIn(-1.2f, 1.2f),
                        distanceM = distBehind,
                        paintColor = GameCatalog.paintById(ai.paintId).color,
                        isTraffic = ai.isTraffic,
                        headlightsOn = mirrorHeadlights
                    )
                } else null
            }
            .sortedByDescending { it.distanceM }

        return TelemetrySnapshot(
            mode = mode,
            speedKmh = abs(player.forwardSpeedMs) * 3.6f,
            rpm = player.rpm,
            maxRpm = player.spec.maxRpm,
            redlineRpm = player.spec.redlineRpm,
            gear = player.gear,
            distanceMeters = player.s,
            routeStartMeters = routeStartMeters,
            routeFinishMeters = routeFinishMeters,
            selectedTimeTrialStage = selectedTimeTrialStage,
            lateralOffset = player.lateralOffset,
            stage = stage,
            elapsedTimeSec = elapsedTimeSec,
            penaltyTimeSec = penaltyTimeSec,
            countdownStage = currentCountdownStage(),
            position = computeCurrentPosition(),
            totalRacers = if (mode == GameMode.ROAD_RACE) 6 else 1,
            absActive = player.absActive,
            tcsActive = player.tcsActive,
            handbrakeActive = player.handbrakeActive,
            cruiseControlActive = player.cruiseControlActive,
            cruiseTargetKmh = player.cruiseTargetMs * 3.6f,
            headlightsOn = isHeadlightsActive(),
            inTunnel = sample.isTunnel,
            onCurb = playerOnCurb,
            damagePercent = player.damage * 100f,
            isWrecked = player.isWrecked,
            slipRatio = player.slipRatio,
            steeringVisualRad = player.steerAngleRad,
            cameraMode = cameraMode,
            fps = fps,
            isPaused = isPaused,
            photoMode = isPhotoMode,
            lastSectorBanner = sectorBannerText,
            penaltyBanner = penaltyBannerText,
            ghostDeltaSec = ghostDeltaSec,
            standings = cachedStandings,
            sectorSplits = sectorSplits.toList(),
            finished = finished,
            newBestTime = newBestTime,
            bestTimeSec = bestTimeSec,
            topSpeedKmh = player.topSpeedKmh,
            opponentPositions = oppMini,
            ghostPosition = ghostMini,
            nearbyRadarCars = radarCars,
            rearMirrorCars = mirrorCars,
            mirrorRoadCurvature = sample.curvature
        )
    }
}
