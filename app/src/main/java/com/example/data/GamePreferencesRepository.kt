package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.Difficulty
import com.example.model.GameCatalog
import com.example.model.GameSettings
import com.example.model.GhostSample
import com.example.model.GraphicsQuality
import com.example.model.MusicTrack
import com.example.model.SteeringMode
import com.example.model.TimeOfDay
import com.example.model.TuningConfig
import com.example.model.VehicleCustomization
import com.example.model.WeatherType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.racingDataStore: DataStore<Preferences> by preferencesDataStore(name = "mindsparq_racing_prefs")

const val FULL_ROUTE_KEY = "full"
fun stageRecordKey(stageIndex: Int?): String = if (stageIndex == null) FULL_ROUTE_KEY else "stage_$stageIndex"
fun carStageRecordKey(stageIndex: Int?, vehicleId: String): String = "${stageRecordKey(stageIndex)}__$vehicleId"

data class PersistedProfile(
    val selectedVehicleId: String = GameCatalog.vehicles.first().id,
    val customizations: Map<String, VehicleCustomization> = GameCatalog.vehicles.associate {
        it.id to VehicleCustomization(it.defaultPaintId, it.defaultRimId)
    },
    val settings: GameSettings = GameSettings(),
    val bestTimeRecords: Map<String, Float> = emptyMap(),
    val savedGhosts: Map<String, List<GhostSample>> = emptyMap()
)

/**
 * Local Jetpack DataStore persistence for vehicle garage customizations (paint, rims, livery,
 * performance tuning upgrades), simulator settings (including haptics & adaptive 60 FPS),
 * and offline per-stage + per-car Time Trial records & ghosts.
 */
class GamePreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_VEHICLE = stringPreferencesKey("selected_vehicle_id")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val WEATHER = stringPreferencesKey("weather")
        val TIME_OF_DAY = stringPreferencesKey("time_of_day")
        val MANUAL_TRANS = booleanPreferencesKey("manual_transmission")
        val ABS_ENABLED = booleanPreferencesKey("abs_enabled")
        val TCS_ENABLED = booleanPreferencesKey("tcs_enabled")
        val STEERING_MODE = stringPreferencesKey("steering_mode")
        val STEERING_SENSITIVITY = floatPreferencesKey("steering_sensitivity")
        val DIFFICULTY = stringPreferencesKey("difficulty")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val MASTER_VOLUME = floatPreferencesKey("master_volume")
        val MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val MUSIC_VOLUME = floatPreferencesKey("music_volume")
        val MUSIC_TRACK = stringPreferencesKey("music_track")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val LEGACY_BEST_TIME_SEC = floatPreferencesKey("best_time_trial_sec")
        val LEGACY_GHOST_BLOB = stringPreferencesKey("best_ghost_blob")

        fun paintKey(vehicleId: String) = stringPreferencesKey("paint_$vehicleId")
        fun rimKey(vehicleId: String) = stringPreferencesKey("rim_$vehicleId")
        fun stripeKey(vehicleId: String) = booleanPreferencesKey("stripe_$vehicleId")
        fun engineStageKey(vehicleId: String) = intPreferencesKey("tune_engine_$vehicleId")
        fun aeroStageKey(vehicleId: String) = intPreferencesKey("tune_aero_$vehicleId")
        fun tireStageKey(vehicleId: String) = intPreferencesKey("tune_tire_$vehicleId")
        fun brakeStageKey(vehicleId: String) = intPreferencesKey("tune_brake_$vehicleId")
        fun finalDriveKey(vehicleId: String) = floatPreferencesKey("tune_fd_$vehicleId")

        fun bestTimeKey(recordKey: String) = floatPreferencesKey("best_time_$recordKey")
        fun ghostBlobKey(recordKey: String) = stringPreferencesKey("ghost_blob_$recordKey")
    }

    private val stageOnlyKeys = listOf(FULL_ROUTE_KEY) + (0..5).map { stageRecordKey(it) }
    private val allRecordKeys: List<String> = buildList {
        addAll(stageOnlyKeys)
        for (v in GameCatalog.vehicles) {
            add(carStageRecordKey(null, v.id))
            for (st in 0..5) {
                add(carStageRecordKey(st, v.id))
            }
        }
    }

    val profileFlow: Flow<PersistedProfile> = context.racingDataStore.data.map { prefs ->
        val selectedId = prefs[Keys.SELECTED_VEHICLE] ?: GameCatalog.vehicles.first().id
        val customMap = GameCatalog.vehicles.associate { v ->
            val pId = prefs[Keys.paintKey(v.id)] ?: v.defaultPaintId
            val rId = prefs[Keys.rimKey(v.id)] ?: v.defaultRimId
            val stripe = prefs[Keys.stripeKey(v.id)] ?: false
            val tuning = TuningConfig(
                engineStage = (prefs[Keys.engineStageKey(v.id)] ?: 0).coerceIn(0, 3),
                aeroStage = (prefs[Keys.aeroStageKey(v.id)] ?: 0).coerceIn(0, 3),
                tireStage = (prefs[Keys.tireStageKey(v.id)] ?: 0).coerceIn(0, 2),
                brakeSuspStage = (prefs[Keys.brakeStageKey(v.id)] ?: 0).coerceIn(0, 2),
                finalDriveScale = (prefs[Keys.finalDriveKey(v.id)] ?: 1.0f).coerceIn(0.88f, 1.14f)
            )
            v.id to VehicleCustomization(pId, rId, stripe, tuning)
        }
        val settings = GameSettings(
            graphicsQuality = parseEnum(prefs[Keys.GRAPHICS_QUALITY], GraphicsQuality.ADAPTIVE),
            weather = parseEnum(prefs[Keys.WEATHER], WeatherType.CLEAR),
            timeOfDay = parseEnum(prefs[Keys.TIME_OF_DAY], TimeOfDay.SUNSET),
            manualTransmission = prefs[Keys.MANUAL_TRANS] ?: false,
            absEnabled = prefs[Keys.ABS_ENABLED] ?: true,
            tcsEnabled = prefs[Keys.TCS_ENABLED] ?: true,
            steeringMode = parseEnum(prefs[Keys.STEERING_MODE], SteeringMode.TOUCH_BUTTONS),
            steeringSensitivity = (prefs[Keys.STEERING_SENSITIVITY] ?: 0.48f).coerceIn(0.20f, 1.0f),
            difficulty = parseEnum(prefs[Keys.DIFFICULTY], Difficulty.PRO),
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            masterVolume = prefs[Keys.MASTER_VOLUME] ?: 0.78f,
            musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: true,
            musicVolume = (prefs[Keys.MUSIC_VOLUME] ?: 0.62f).coerceIn(0f, 1f),
            musicTrack = parseEnum(prefs[Keys.MUSIC_TRACK], MusicTrack.ALPINE_SYNTHWAVE),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            showFps = prefs[Keys.SHOW_FPS] ?: true
        )

        val records = mutableMapOf<String, Float>()
        val ghosts = mutableMapOf<String, List<GhostSample>>()
        for (rk in allRecordKeys) {
            val t = prefs[Keys.bestTimeKey(rk)]
                ?: if (rk == FULL_ROUTE_KEY) prefs[Keys.LEGACY_BEST_TIME_SEC] else null
            if (t != null) records[rk] = t

            val gBlob = prefs[Keys.ghostBlobKey(rk)]
                ?: if (rk == FULL_ROUTE_KEY) prefs[Keys.LEGACY_GHOST_BLOB] else null
            val decoded = decodeGhost(gBlob)
            if (decoded.isNotEmpty()) ghosts[rk] = decoded
        }

        PersistedProfile(
            selectedVehicleId = selectedId,
            customizations = customMap,
            settings = settings,
            bestTimeRecords = records,
            savedGhosts = ghosts
        )
    }

    suspend fun loadOnce(): PersistedProfile = profileFlow.first()

    suspend fun saveSelectedVehicle(vehicleId: String) {
        context.racingDataStore.edit { it[Keys.SELECTED_VEHICLE] = vehicleId }
    }

    suspend fun saveCustomization(vehicleId: String, cust: VehicleCustomization) {
        context.racingDataStore.edit {
            it[Keys.paintKey(vehicleId)] = cust.paintId
            it[Keys.rimKey(vehicleId)] = cust.rimId
            it[Keys.stripeKey(vehicleId)] = cust.racingStripe
            it[Keys.engineStageKey(vehicleId)] = cust.tuning.engineStage
            it[Keys.aeroStageKey(vehicleId)] = cust.tuning.aeroStage
            it[Keys.tireStageKey(vehicleId)] = cust.tuning.tireStage
            it[Keys.brakeStageKey(vehicleId)] = cust.tuning.brakeSuspStage
            it[Keys.finalDriveKey(vehicleId)] = cust.tuning.finalDriveScale
        }
    }

    suspend fun saveSettings(settings: GameSettings) {
        context.racingDataStore.edit {
            it[Keys.GRAPHICS_QUALITY] = settings.graphicsQuality.name
            it[Keys.WEATHER] = settings.weather.name
            it[Keys.TIME_OF_DAY] = settings.timeOfDay.name
            it[Keys.MANUAL_TRANS] = settings.manualTransmission
            it[Keys.ABS_ENABLED] = settings.absEnabled
            it[Keys.TCS_ENABLED] = settings.tcsEnabled
            it[Keys.STEERING_MODE] = settings.steeringMode.name
            it[Keys.STEERING_SENSITIVITY] = settings.steeringSensitivity
            it[Keys.DIFFICULTY] = settings.difficulty.name
            it[Keys.SOUND_ENABLED] = settings.soundEnabled
            it[Keys.MASTER_VOLUME] = settings.masterVolume
            it[Keys.MUSIC_ENABLED] = settings.musicEnabled
            it[Keys.MUSIC_VOLUME] = settings.musicVolume
            it[Keys.MUSIC_TRACK] = settings.musicTrack.name
            it[Keys.HAPTICS_ENABLED] = settings.hapticsEnabled
            it[Keys.SHOW_FPS] = settings.showFps
        }
    }

    suspend fun saveBestTimeAndGhost(
        stageIndex: Int?,
        vehicleId: String,
        totalTimeSec: Float,
        ghost: List<GhostSample>
    ) {
        val carKey = carStageRecordKey(stageIndex, vehicleId)
        val overallKey = stageRecordKey(stageIndex)
        val compact = encodeGhost(ghost)
        context.racingDataStore.edit { prefs ->
            val prevCarBest = prefs[Keys.bestTimeKey(carKey)]
            if (prevCarBest == null || totalTimeSec < prevCarBest) {
                prefs[Keys.bestTimeKey(carKey)] = totalTimeSec
                prefs[Keys.ghostBlobKey(carKey)] = compact
            }
            val prevOverallBest = prefs[Keys.bestTimeKey(overallKey)]
            if (prevOverallBest == null || totalTimeSec < prevOverallBest) {
                prefs[Keys.bestTimeKey(overallKey)] = totalTimeSec
                prefs[Keys.ghostBlobKey(overallKey)] = compact
            }
        }
    }

    private fun encodeGhost(samples: List<GhostSample>): String {
        if (samples.isEmpty()) return ""
        val step = (samples.size / 900).coerceAtLeast(1)
        val sb = StringBuilder(samples.size * 18)
        var i = 0
        while (i < samples.size) {
            val g = samples[i]
            if (sb.isNotEmpty()) sb.append(';')
            sb.append("%.2f,%.1f,%.2f,%.2f".format(g.timeSec, g.s, g.lateralOffset, g.headingOffset))
            i += step
        }
        return sb.toString()
    }

    private fun decodeGhost(blob: String?): List<GhostSample> {
        if (blob.isNullOrBlank()) return emptyList()
        return blob.split(';').mapNotNull { entry ->
            val p = entry.split(',')
            if (p.size < 4) null
            else {
                val t = p[0].toFloatOrNull() ?: return@mapNotNull null
                val s = p[1].toFloatOrNull() ?: return@mapNotNull null
                val lat = p[2].toFloatOrNull() ?: return@mapNotNull null
                val h = p[3].toFloatOrNull() ?: return@mapNotNull null
                GhostSample(t, s, lat, h, 0f)
            }
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return try {
            enumValueOf<T>(raw)
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }
}
