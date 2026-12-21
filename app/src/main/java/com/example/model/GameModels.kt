package com.example.model

import androidx.compose.ui.graphics.Color

enum class AppScreen {
    MENU,
    STAGE_SELECT,
    GARAGE,
    DRIVING,
    RESULTS
}

enum class GameMode(val displayName: String, val subtitle: String) {
    FREE_DRIVE("Free Drive", "24 km open road, traffic, cruise & photo mode"),
    TIME_TRIAL("Time Trial", "6 timed sectors, ghost replay & best splits"),
    ROAD_RACE("Road Race", "6-car starting grid vs 5 AI mountain rivals")
}

enum class CameraMode(val displayName: String) {
    CHASE("Chase"),
    WIDE_CHASE("Wide Chase"),
    HOOD("Hood"),
    BUMPER("Bumper"),
    COCKPIT("Cockpit")
}

enum class TimeOfDay(val displayName: String) {
    MORNING("Alpine Morning"),
    MIDDAY("Crisp Midday"),
    SUNSET("Golden Sunset"),
    DUSK_NIGHT("Alpine Dusk")
}

enum class WeatherType(val displayName: String, val gripMultiplier: Float) {
    CLEAR("Clear Sky", 1.0f),
    MIST("Mountain Mist", 0.94f),
    RAIN("Alpine Rain", 0.78f)
}

enum class GraphicsQuality(
    val displayName: String,
    val drawChunksAhead: Int,
    val drawChunksBehind: Int,
    val sceneryDensity: Float,
    val renderScale: Float
) {
    LOW("Low (30 FPS)", 5, 1, 0.45f, 0.75f),
    MEDIUM("Medium", 7, 2, 0.72f, 0.88f),
    HIGH("High (60 FPS)", 9, 2, 1.0f, 1.0f),
    ULTRA("Ultra", 11, 3, 1.25f, 1.0f),
    ADAPTIVE("Adaptive", 8, 2, 0.9f, 1.0f)
}

enum class SteeringMode(val displayName: String) {
    TOUCH_BUTTONS("Touch Pads"),
    SLIDER("Analog Wheel"),
    TILT("Tilt Sensor")
}

enum class Difficulty(val displayName: String, val aiPaceFactor: Float) {
    NOVICE("Clubman", 0.80f),
    PRO("Alpine Pro", 0.94f),
    ACE("Passo Ace", 1.06f)
}

enum class PhotoFilter(val displayName: String) {
    NATURAL("Natural"),
    ALPINE_COOL("Alpine Cool"),
    GOLDEN_FILM("Golden Film"),
    MONOCHROME("Noir Mono")
}

enum class VehicleBodyStyle {
    COUPE_S6,
    SUPERCAR_V10,
    CLASSIC_GT
}

data class PaintFinish(
    val id: String,
    val name: String,
    val color: Color,
    val r: Float,
    val g: Float,
    val b: Float,
    val metallic: Float = 0.75f
)

data class RimFinish(
    val id: String,
    val name: String,
    val color: Color,
    val r: Float,
    val g: Float,
    val b: Float
)

data class VehicleSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val handlingTier: String,
    val drivetrain: String,
    val horsepower: Int,
    val massKg: Float,
    val maxTorqueNm: Float,
    val maxRpm: Float,
    val idleRpm: Float,
    val redlineRpm: Float,
    val gearRatios: FloatArray,
    val finalDrive: Float,
    val wheelRadiusM: Float,
    val wheelbaseM: Float,
    val trackWidthM: Float,
    val maxSteerRad: Float,
    val tireGrip: Float,
    val brakeStrength: Float,
    val dragCoeff: Float,
    val downforceFactor: Float,
    val suspensionStiffness: Float,
    val basePitchHz: Float,
    val bodyStyle: VehicleBodyStyle,
    val statSpeed: Float,
    val statAccel: Float,
    val statHandling: Float,
    val statBraking: Float,
    val defaultPaintId: String,
    val defaultRimId: String
)

data class RouteStage(
    val index: Int,
    val code: String,
    val name: String,
    val startKm: Float,
    val endKm: Float,
    val description: String,
    val accentColor: Color
)

object GameCatalog {
    const val TOTAL_ROUTE_LENGTH_M = 24000f

    val paintFinishes = listOf(
        PaintFinish("alpine_crimson", "Alpine Crimson", Color(0xFFD92626), 0.85f, 0.15f, 0.15f, 0.82f),
        PaintFinish("passo_cobalt", "Passo Cobalt", Color(0xFF1D6CE0), 0.11f, 0.42f, 0.88f, 0.85f),
        PaintFinish("glacier_pearl", "Glacier Pearl", Color(0xFFE8EEF5), 0.91f, 0.93f, 0.96f, 0.78f),
        PaintFinish("sunburst_ochre", "Sunburst Ochre", Color(0xFFF59E0B), 0.96f, 0.62f, 0.04f, 0.80f),
        PaintFinish("emerald_corsa", "Emerald Corsa", Color(0xFF0E8F5B), 0.06f, 0.56f, 0.36f, 0.82f),
        PaintFinish("carbon_stealth", "Carbon Stealth", Color(0xFF28303D), 0.16f, 0.19f, 0.24f, 0.70f)
    )

    val rimFinishes = listOf(
        RimFinish("silver_alloy", "Silver Alloy", Color(0xFFD2D8E0), 0.82f, 0.85f, 0.88f),
        RimFinish("satin_gold", "Satin Gold", Color(0xFFD4A843), 0.83f, 0.66f, 0.26f),
        RimFinish("matte_obsidian", "Matte Obsidian", Color(0xFF1E242E), 0.12f, 0.14f, 0.18f),
        RimFinish("bronze_track", "Track Bronze", Color(0xFF9E6B43), 0.62f, 0.42f, 0.26f)
    )

    val vehicles = listOf(
        VehicleSpec(
            id = "mindsparq_s6",
            name = "MindSparQ S6",
            subtitle = "Balanced Twin-Turbo Alpine Coupe",
            handlingTier = "Beginner",
            drivetrain = "AWD",
            horsepower = 465,
            massKg = 1480f,
            maxTorqueNm = 590f,
            maxRpm = 7800f,
            idleRpm = 950f,
            redlineRpm = 7300f,
            gearRatios = floatArrayOf(-3.2f, 0f, 3.60f, 2.32f, 1.68f, 1.28f, 1.02f, 0.84f),
            finalDrive = 3.55f,
            wheelRadiusM = 0.34f,
            wheelbaseM = 2.68f,
            trackWidthM = 1.62f,
            maxSteerRad = 0.54f,
            tireGrip = 1.18f,
            brakeStrength = 1.08f,
            dragCoeff = 0.31f,
            downforceFactor = 0.32f,
            suspensionStiffness = 1.0f,
            basePitchHz = 62f,
            bodyStyle = VehicleBodyStyle.COUPE_S6,
            statSpeed = 0.78f,
            statAccel = 0.80f,
            statHandling = 0.90f,
            statBraking = 0.86f,
            defaultPaintId = "passo_cobalt",
            defaultRimId = "silver_alloy"
        ),
        VehicleSpec(
            id = "mindsparq_v10",
            name = "MindSparQ V10",
            subtitle = "Mid-Engine Carbon Mountain Supercar",
            handlingTier = "Advanced",
            drivetrain = "RWD",
            horsepower = 685,
            massKg = 1360f,
            maxTorqueNm = 710f,
            maxRpm = 9200f,
            idleRpm = 1150f,
            redlineRpm = 8700f,
            gearRatios = floatArrayOf(-3.1f, 0f, 3.35f, 2.24f, 1.64f, 1.25f, 0.99f, 0.80f),
            finalDrive = 3.42f,
            wheelRadiusM = 0.35f,
            wheelbaseM = 2.65f,
            trackWidthM = 1.74f,
            maxSteerRad = 0.50f,
            tireGrip = 1.26f,
            brakeStrength = 1.22f,
            dragCoeff = 0.29f,
            downforceFactor = 0.55f,
            suspensionStiffness = 1.28f,
            basePitchHz = 84f,
            bodyStyle = VehicleBodyStyle.SUPERCAR_V10,
            statSpeed = 0.98f,
            statAccel = 0.96f,
            statHandling = 0.84f,
            statBraking = 0.95f,
            defaultPaintId = "alpine_crimson",
            defaultRimId = "satin_gold"
        ),
        VehicleSpec(
            id = "mindsparq_classic",
            name = "MindSparQ Classic",
            subtitle = "Lightweight Analog Touring GT",
            handlingTier = "Technical",
            drivetrain = "RWD",
            horsepower = 335,
            massKg = 1120f,
            maxTorqueNm = 415f,
            maxRpm = 7400f,
            idleRpm = 880f,
            redlineRpm = 6900f,
            gearRatios = floatArrayOf(-3.3f, 0f, 3.50f, 2.28f, 1.62f, 1.24f, 0.98f, 0.82f),
            finalDrive = 3.68f,
            wheelRadiusM = 0.32f,
            wheelbaseM = 2.48f,
            trackWidthM = 1.54f,
            maxSteerRad = 0.58f,
            tireGrip = 1.04f,
            brakeStrength = 0.96f,
            dragCoeff = 0.34f,
            downforceFactor = 0.16f,
            suspensionStiffness = 0.82f,
            basePitchHz = 52f,
            bodyStyle = VehicleBodyStyle.CLASSIC_GT,
            statSpeed = 0.70f,
            statAccel = 0.74f,
            statHandling = 0.82f,
            statBraking = 0.76f,
            defaultPaintId = "emerald_corsa",
            defaultRimId = "bronze_track"
        )
    )

    val stages = listOf(
        RouteStage(
            index = 0,
            code = "STAGE 01",
            name = "Alpine Lake",
            startKm = 0f,
            endKm = 4f,
            description = "Mountain lake starting grid, scenic bridges & snow-covered peaks",
            accentColor = Color(0xFF38BDF8)
        ),
        RouteStage(
            index = 1,
            code = "STAGE 02",
            name = "Forest Valley",
            startKm = 4f,
            endKm = 8f,
            description = "Dense pine forests, rushing creeks, rock walls & blind corners",
            accentColor = Color(0xFF22C55E)
        ),
        RouteStage(
            index = 2,
            code = "STAGE 03",
            name = "Riverside Village",
            startKm = 8f,
            endKm = 12f,
            description = "Hillside stone chalets, arched bridges & narrow village tarmac",
            accentColor = Color(0xFFF59E0B)
        ),
        RouteStage(
            index = 3,
            code = "STAGE 04",
            name = "Mountain Tunnel",
            startKm = 12f,
            endKm = 16f,
            description = "Illuminated rock tunnels, deep canyon viaducts & sharp hairpins",
            accentColor = Color(0xFFFF6B35)
        ),
        RouteStage(
            index = 4,
            code = "STAGE 05",
            name = "Eagle Mountain",
            startKm = 16f,
            endKm = 20f,
            description = "High-altitude summit ridge, cable cars, observatory & sheer cliffs",
            accentColor = Color(0xFFA78BFA)
        ),
        RouteStage(
            index = 5,
            code = "STAGE 06",
            name = "Sunset Coast",
            startKm = 20f,
            endKm = 24f,
            description = "Cliffside ocean sweepers, coastal villas & the Lighthouse Finish",
            accentColor = Color(0xFFFF4D1A)
        )
    )

    fun vehicleById(id: String): VehicleSpec =
        vehicles.firstOrNull { it.id == id } ?: vehicles.first()

    fun paintById(id: String): PaintFinish =
        paintFinishes.firstOrNull { it.id == id } ?: paintFinishes.first()

    fun rimById(id: String): RimFinish =
        rimFinishes.firstOrNull { it.id == id } ?: rimFinishes.first()

    fun stageForDistance(distanceMeters: Float): RouteStage {
        val idx = (distanceMeters / 4000f).toInt().coerceIn(0, stages.lastIndex)
        return stages[idx]
    }
}

enum class MusicTrack(val displayName: String) {
    ALPINE_SYNTHWAVE("Alpine Synth"),
    SUNSET_OUTRUN("Sunset Outrun"),
    MIDNIGHT_DRIFT("Midnight Drift")
}

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.ADAPTIVE,
    val weather: WeatherType = WeatherType.CLEAR,
    val timeOfDay: TimeOfDay = TimeOfDay.SUNSET,
    val manualTransmission: Boolean = false,
    val absEnabled: Boolean = true,
    val tcsEnabled: Boolean = true,
    val steeringMode: SteeringMode = SteeringMode.TOUCH_BUTTONS,
    val steeringSensitivity: Float = 0.48f, // 0.20 (Calm) .. 1.00 (Sharp)
    val difficulty: Difficulty = Difficulty.PRO,
    val soundEnabled: Boolean = true,
    val masterVolume: Float = 0.78f,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = 0.62f,
    val musicTrack: MusicTrack = MusicTrack.ALPINE_SYNTHWAVE,
    val hapticsEnabled: Boolean = true,
    val showFps: Boolean = true
)

data class TuningConfig(
    val engineStage: Int = 0,       // 0 = Stock, 1 = Sport ECU, 2 = Track Turbo, 3 = Race Spec
    val aeroStage: Int = 0,         // 0 = Stock, 1 = Carbon Trim, 2 = Track Aero, 3 = Full Carbon
    val tireStage: Int = 0,         // 0 = Street Sport, 1 = Semi-Slick, 2 = Track Slick
    val brakeSuspStage: Int = 0,    // 0 = Stock, 1 = Sport Ceramic, 2 = Motorsport Coilover
    val finalDriveScale: Float = 1.0f // 0.88f (Tall Top Speed) .. 1.14f (Short Accel)
) {
    val totalUpgradesInstalled: Int
        get() = engineStage + aeroStage + tireStage + brakeSuspStage
}

fun VehicleSpec.withTuning(tuning: TuningConfig): VehicleSpec {
    val powerMult = 1f + tuning.engineStage * 0.095f
    val rpmBonus = tuning.engineStage * 280f
    val massReduction = 1f - tuning.aeroStage * 0.055f
    val downforceBoost = 1f + tuning.aeroStage * 0.24f
    val gripBoost = 1f + tuning.tireStage * 0.10f
    val brakeBoost = 1f + tuning.brakeSuspStage * 0.11f
    val suspBoost = 1f + tuning.brakeSuspStage * 0.12f
    val fdScale = tuning.finalDriveScale.coerceIn(0.88f, 1.14f)

    // Speed scales up when finalDriveScale is lower (taller gears) & power increases
    val tunedSpeed = (statSpeed + tuning.engineStage * 0.055f + (1.0f - fdScale) * 0.35f).coerceIn(0.1f, 1.0f)
    val tunedAccel = (statAccel + tuning.engineStage * 0.06f + tuning.aeroStage * 0.03f + (fdScale - 1.0f) * 0.45f).coerceIn(0.1f, 1.0f)
    val tunedHandling = (statHandling + tuning.tireStage * 0.065f + tuning.aeroStage * 0.035f + tuning.brakeSuspStage * 0.03f).coerceIn(0.1f, 1.0f)
    val tunedBraking = (statBraking + tuning.brakeSuspStage * 0.08f + tuning.tireStage * 0.03f).coerceIn(0.1f, 1.0f)

    return copy(
        horsepower = (horsepower * powerMult).toInt(),
        massKg = massKg * massReduction,
        maxTorqueNm = maxTorqueNm * powerMult,
        maxRpm = maxRpm + rpmBonus,
        redlineRpm = redlineRpm + rpmBonus,
        finalDrive = finalDrive * fdScale,
        tireGrip = tireGrip * gripBoost,
        brakeStrength = brakeStrength * brakeBoost,
        downforceFactor = downforceFactor * downforceBoost,
        suspensionStiffness = suspensionStiffness * suspBoost,
        statSpeed = tunedSpeed,
        statAccel = tunedAccel,
        statHandling = tunedHandling,
        statBraking = tunedBraking
    )
}

data class VehicleCustomization(
    val paintId: String,
    val rimId: String,
    val racingStripe: Boolean = false,
    val tuning: TuningConfig = TuningConfig()
)

data class ControlInput(
    val throttle: Float = 0f,
    val brake: Float = 0f,
    val steer: Float = 0f,
    val handbrake: Boolean = false,
    val lookOffset: Float = 0f
)

data class GhostSample(
    val timeSec: Float,
    val s: Float,
    val lateralOffset: Float,
    val headingOffset: Float,
    val speedKmh: Float
)

data class OpponentSnapshot(
    val id: Int,
    val driverName: String,
    val vehicleId: String,
    val paintId: String,
    val s: Float,
    val lateralOffset: Float,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val yawRad: Float,
    val pitchRad: Float,
    val rollRad: Float,
    val wheelSpinRad: Float,
    val steerRad: Float,
    val braking: Boolean,
    val speedKmh: Float,
    val isTraffic: Boolean = false,
    val isGhost: Boolean = false
)

data class SectorRecord(
    val sectorIndex: Int,
    val stageName: String,
    val splitTimeSec: Float,
    val deltaSec: Float? = null
)

data class RaceStanding(
    val position: Int,
    val driverName: String,
    val vehicleName: String,
    val isPlayer: Boolean,
    val finishTimeSec: Float,
    val gapSec: Float
)

data class RadarCar(
    val relScreenRightM: Float, // +Right on screen, -Left on screen
    val relForwardM: Float,     // +Ahead, -Behind
    val isTraffic: Boolean = false,
    val isGhost: Boolean = false
)

data class RearMirrorCar(
    val relLateralNorm: Float,  // -1 (left edge of mirror) .. +1 (right edge of mirror)
    val distanceM: Float,       // Positive distance behind player (4m .. 90m)
    val paintColor: Color,
    val isTraffic: Boolean = false,
    val headlightsOn: Boolean = false
)

data class TelemetrySnapshot(
    val mode: GameMode = GameMode.FREE_DRIVE,
    val speedKmh: Float = 0f,
    val rpm: Float = 950f,
    val maxRpm: Float = 7800f,
    val redlineRpm: Float = 7300f,
    val gear: Int = 1,
    val distanceMeters: Float = 0f,
    val routeStartMeters: Float = 0f,
    val routeFinishMeters: Float = GameCatalog.TOTAL_ROUTE_LENGTH_M,
    val selectedTimeTrialStage: Int? = null,
    val lateralOffset: Float = 0f,
    val stage: RouteStage = GameCatalog.stages.first(),
    val elapsedTimeSec: Float = 0f,
    val penaltyTimeSec: Float = 0f,
    val countdownStage: Int = 0, // 3, 2, 1 = Red staging lights; -1 = GO! green flash; 0 = racing
    val position: Int = 1,
    val totalRacers: Int = 6,
    val absActive: Boolean = false,
    val tcsActive: Boolean = false,
    val handbrakeActive: Boolean = false,
    val cruiseControlActive: Boolean = false,
    val cruiseTargetKmh: Float = 0f,
    val headlightsOn: Boolean = false,
    val inTunnel: Boolean = false,
    val onCurb: Boolean = false,
    val damagePercent: Float = 0f,
    val isWrecked: Boolean = false,
    val slipRatio: Float = 0f,
    val steeringVisualRad: Float = 0f,
    val cameraMode: CameraMode = CameraMode.CHASE,
    val fps: Int = 60,
    val isPaused: Boolean = false,
    val photoMode: Boolean = false,
    val lastSectorBanner: String? = null,
    val penaltyBanner: String? = null,
    val ghostDeltaSec: Float? = null,
    val standings: List<RaceStanding> = emptyList(),
    val sectorSplits: List<SectorRecord> = emptyList(),
    val finished: Boolean = false,
    val newBestTime: Boolean = false,
    val bestTimeSec: Float? = null,
    val topSpeedKmh: Float = 0f,
    val opponentPositions: List<Pair<Float, Float>> = emptyList(),
    val ghostPosition: Pair<Float, Float>? = null,
    val nearbyRadarCars: List<RadarCar> = emptyList(),
    val rearMirrorCars: List<RearMirrorCar> = emptyList(),
    val mirrorRoadCurvature: Float = 0f
)

data class PhotoModeState(
    val orbitYawDeg: Float = 28f,
    val orbitPitchDeg: Float = 14f,
    val distanceMeters: Float = 7.2f,
    val filter: PhotoFilter = PhotoFilter.NATURAL,
    val hideUi: Boolean = false,
    val shutterFlash: Boolean = false
)
