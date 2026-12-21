package com.example.ui

import android.app.Application
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.RaceSimulation
import com.example.audio.EngineSoundSynthesizer
import com.example.audio.HapticFeedbackManager
import com.example.audio.MusicSynthesizer
import com.example.data.GamePreferencesRepository
import com.example.data.carStageRecordKey
import com.example.data.stageRecordKey
import com.example.graphics.RacingGLRenderer
import com.example.model.AppScreen
import com.example.model.CameraMode
import com.example.model.ControlInput
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.GameSettings
import com.example.model.GhostSample
import com.example.model.PhotoModeState
import com.example.model.SteeringMode
import com.example.model.TelemetrySnapshot
import com.example.model.TimeOfDay
import com.example.model.TuningConfig
import com.example.model.VehicleCustomization
import com.example.model.WeatherType
import com.example.model.withTuning
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RacingUiState(
    val screen: AppScreen = AppScreen.MENU,
    val selectedMode: GameMode = GameMode.FREE_DRIVE,
    val selectedStartStage: Int = 0,
    val selectedTimeTrialStage: Int? = 0, // 0..5 for individual 4 km stage, null for full 24 km route
    val selectedVehicleId: String = GameCatalog.vehicles.first().id,
    val customizations: Map<String, VehicleCustomization> = GameCatalog.vehicles.associate {
        it.id to VehicleCustomization(it.defaultPaintId, it.defaultRimId)
    },
    val settings: GameSettings = GameSettings(),
    val showSettingsDialog: Boolean = false,
    val bestTimeRecords: Map<String, Float> = emptyMap(),
    val savedGhosts: Map<String, List<GhostSample>> = emptyMap(),
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val photoState: PhotoModeState = PhotoModeState(),
    val photoCapturedBanner: Boolean = false
)

class RacingViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GamePreferencesRepository(application.applicationContext)
    val simulation = RaceSimulation()
    val audioSynth = EngineSoundSynthesizer()
    val musicSynth = MusicSynthesizer()
    val haptics = HapticFeedbackManager(application.applicationContext)

    private val _uiState = MutableStateFlow(RacingUiState())
    val uiState: StateFlow<RacingUiState> = _uiState.asStateFlow()

    // Aggregated real-time control inputs (Touch + Keyboard + Gamepad + Tilt)
    private var touchGas = 0f
    private var touchBrake = 0f
    private var touchSteer = 0f
    private var touchHandbrake = false
    private var tiltSteer = 0f

    private var keyGas = 0f
    private var keyBrake = 0f
    private var keySteerLeft = 0f
    private var keySteerRight = 0f
    private var keyHandbrake = false
    private var keyLookLeft = 0f
    private var keyLookRight = 0f

    private var padGas = 0f
    private var padBrake = 0f
    private var padSteer = 0f

    val glRenderer: RacingGLRenderer = RacingGLRenderer(
        simulation = simulation,
        audioSynth = audioSynth,
        haptics = haptics,
        onTelemetryUpdate = { snap ->
            musicSynth.updateDrivingState(
                isDriving = _uiState.value.screen == AppScreen.DRIVING && !snap.isWrecked,
                speedKmh = snap.speedKmh,
                paused = snap.isPaused
            )
            _uiState.update { state ->
                val nextScreen = if (snap.finished && state.screen == AppScreen.DRIVING && snap.mode != GameMode.FREE_DRIVE) {
                    AppScreen.RESULTS
                } else {
                    state.screen
                }
                if (nextScreen != state.screen) {
                    syncRendererScreen(nextScreen)
                }
                state.copy(telemetry = snap, screen = nextScreen)
            }
        },
        onTimeTrialRecord = { bestTime, ghost ->
            val stageIdx = simulation.selectedTimeTrialStage
            val carId = _uiState.value.selectedVehicleId
            val carKey = carStageRecordKey(stageIdx, carId)
            val overallKey = stageRecordKey(stageIdx)
            viewModelScope.launch {
                repository.saveBestTimeAndGhost(stageIdx, carId, bestTime, ghost)
                _uiState.update { st ->
                    val prevOverall = st.bestTimeRecords[overallKey]
                    val newRecords = st.bestTimeRecords.toMutableMap().apply {
                        put(carKey, bestTime)
                        if (prevOverall == null || bestTime < prevOverall) {
                            put(overallKey, bestTime)
                        }
                    }
                    val newGhosts = st.savedGhosts.toMutableMap().apply {
                        put(carKey, ghost)
                        if (prevOverall == null || bestTime < prevOverall) {
                            put(overallKey, ghost)
                        }
                    }
                    st.copy(bestTimeRecords = newRecords, savedGhosts = newGhosts)
                }
            }
        }
    )

    init {
        audioSynth.start()
        musicSynth.start()
        viewModelScope.launch {
            val profile = repository.loadOnce()
            _uiState.update {
                it.copy(
                    selectedVehicleId = profile.selectedVehicleId,
                    customizations = profile.customizations,
                    settings = profile.settings,
                    bestTimeRecords = profile.bestTimeRecords,
                    savedGhosts = profile.savedGhosts
                )
            }
            syncRendererCustomization()
            glRenderer.gameSettings = profile.settings
            simulation.settings = profile.settings
            haptics.enabled = profile.settings.hapticsEnabled
            musicSynth.updateSettings(
                musicEnabled = profile.settings.musicEnabled,
                musicVol = profile.settings.musicVolume,
                globalMasterVol = profile.settings.masterVolume,
                selectedTrack = profile.settings.musicTrack
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioSynth.stop()
        musicSynth.stop()
    }

    fun selectMode(mode: GameMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun selectStartStage(stageIndex: Int) {
        _uiState.update { it.copy(selectedStartStage = stageIndex.coerceIn(0, 5)) }
    }

    fun openStageSelection() {
        clearInputs()
        simulation.isPaused = false
        simulation.isPhotoMode = false
        val previewStage = _uiState.value.selectedTimeTrialStage
        glRenderer.stagePreviewIndex = previewStage
        syncRendererScreen(AppScreen.STAGE_SELECT)
        _uiState.update {
            it.copy(
                selectedMode = GameMode.TIME_TRIAL,
                screen = AppScreen.STAGE_SELECT,
                showSettingsDialog = false
            )
        }
    }

    fun selectTimeTrialStage(stageIndex: Int?) {
        val clamped = stageIndex?.coerceIn(0, 5)
        glRenderer.stagePreviewIndex = clamped
        _uiState.update { it.copy(selectedTimeTrialStage = clamped) }
    }

    fun openGarage() {
        clearInputs()
        syncRendererScreen(AppScreen.GARAGE)
        _uiState.update { it.copy(screen = AppScreen.GARAGE, showSettingsDialog = false) }
    }

    fun openMenu() {
        clearInputs()
        simulation.isPaused = false
        simulation.isPhotoMode = false
        syncRendererScreen(AppScreen.MENU)
        _uiState.update { it.copy(screen = AppScreen.MENU, showSettingsDialog = false) }
    }

    fun startDriving() {
        val state = _uiState.value
        val baseSpec = GameCatalog.vehicleById(state.selectedVehicleId)
        val cust = state.customizations[baseSpec.id]
            ?: VehicleCustomization(baseSpec.defaultPaintId, baseSpec.defaultRimId)
        val tunedSpec = baseSpec.withTuning(cust.tuning)

        val ttStage = if (state.selectedMode == GameMode.TIME_TRIAL) state.selectedTimeTrialStage else null
        val carRecKey = carStageRecordKey(ttStage, baseSpec.id)
        val overallRecKey = stageRecordKey(ttStage)
        val prevBest = state.bestTimeRecords[carRecKey] ?: state.bestTimeRecords[overallRecKey]
        val prevGhost = state.savedGhosts[carRecKey] ?: state.savedGhosts[overallRecKey].orEmpty()

        clearInputs()
        simulation.startSession(
            gameMode = state.selectedMode,
            vehicleSpec = tunedSpec,
            startStageIndex = state.selectedStartStage,
            gameSettings = state.settings,
            previousBestTimeSec = prevBest,
            previousGhost = prevGhost,
            timeTrialStageIndex = ttStage
        )
        syncRendererCustomization()
        glRenderer.gameSettings = state.settings
        haptics.enabled = state.settings.hapticsEnabled
        syncRendererScreen(AppScreen.DRIVING)
        _uiState.update {
            it.copy(
                screen = AppScreen.DRIVING,
                showSettingsDialog = false,
                photoState = PhotoModeState(),
                telemetry = simulation.buildTelemetry(60)
            )
        }
    }

    fun selectVehicle(vehicleId: String) {
        _uiState.update { it.copy(selectedVehicleId = vehicleId) }
        syncRendererCustomization()
        viewModelScope.launch { repository.saveSelectedVehicle(vehicleId) }
    }

    fun selectPaint(paintId: String) {
        updateActiveCustomization { it.copy(paintId = paintId) }
    }

    fun selectRim(rimId: String) {
        updateActiveCustomization { it.copy(rimId = rimId) }
    }

    fun toggleRacingStripe(enabled: Boolean) {
        updateActiveCustomization { it.copy(racingStripe = enabled) }
    }

    fun updateTuning(transform: (TuningConfig) -> TuningConfig) {
        updateActiveCustomization { it.copy(tuning = transform(it.tuning)) }
    }

    fun resetTuningToStock() {
        updateActiveCustomization { it.copy(tuning = TuningConfig()) }
    }

    private fun updateActiveCustomization(transform: (VehicleCustomization) -> VehicleCustomization) {
        val vId = _uiState.value.selectedVehicleId
        val spec = GameCatalog.vehicleById(vId)
        val current = _uiState.value.customizations[vId]
            ?: VehicleCustomization(spec.defaultPaintId, spec.defaultRimId)
        val updated = transform(current)
        _uiState.update { st ->
            st.copy(customizations = st.customizations + (vId to updated))
        }
        syncRendererCustomization()
        viewModelScope.launch { repository.saveCustomization(vId, updated) }
    }

    fun orbitGarage(deltaYaw: Float, deltaPitch: Float) {
        glRenderer.garageOrbitYawDeg = (glRenderer.garageOrbitYawDeg + deltaYaw) % 360f
        glRenderer.garageOrbitPitchDeg = (glRenderer.garageOrbitPitchDeg + deltaPitch).coerceIn(6f, 46f)
    }

    fun setShowSettings(show: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = show) }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = updated) }
        glRenderer.gameSettings = updated
        simulation.settings = updated
        haptics.enabled = updated.hapticsEnabled
        musicSynth.updateSettings(
            musicEnabled = updated.musicEnabled,
            musicVol = updated.musicVolume,
            globalMasterVol = updated.masterVolume,
            selectedTrack = updated.musicTrack
        )
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun toggleMusic() {
        updateSettings { s -> s.copy(musicEnabled = !s.musicEnabled) }
    }

    fun cycleSteeringMode() {
        val all = SteeringMode.entries
        updateSettings { s -> s.copy(steeringMode = all[(all.indexOf(s.steeringMode) + 1) % all.size]) }
    }

    fun cycleWeather() {
        val all = WeatherType.entries
        updateSettings { s -> s.copy(weather = all[(all.indexOf(s.weather) + 1) % all.size]) }
    }

    fun cycleTimeOfDay() {
        val all = TimeOfDay.entries
        updateSettings { s -> s.copy(timeOfDay = all[(all.indexOf(s.timeOfDay) + 1) % all.size]) }
    }

    fun cycleCamera() {
        val all = CameraMode.entries
        val next = all[(all.indexOf(simulation.cameraMode) + 1) % all.size]
        simulation.cameraMode = next
        _uiState.update { it.copy(telemetry = it.telemetry.copy(cameraMode = next)) }
    }

    fun togglePause() {
        if (_uiState.value.screen != AppScreen.DRIVING) return
        val next = !simulation.isPaused
        simulation.isPaused = next
        if (next) clearInputs()
        _uiState.update { it.copy(telemetry = it.telemetry.copy(isPaused = next)) }
    }

    fun togglePhotoMode() {
        if (_uiState.value.screen != AppScreen.DRIVING) return
        val next = !simulation.isPhotoMode
        simulation.isPhotoMode = next
        if (next) {
            simulation.isPaused = false
            clearInputs()
        }
        val ps = PhotoModeState()
        glRenderer.photoState = ps
        _uiState.update {
            it.copy(
                photoState = ps,
                telemetry = it.telemetry.copy(photoMode = next, isPaused = false)
            )
        }
    }

    fun updatePhotoMode(transform: (PhotoModeState) -> PhotoModeState) {
        val next = transform(_uiState.value.photoState)
        glRenderer.photoState = next
        _uiState.update { it.copy(photoState = next) }
    }

    fun capturePhotoSnap() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    photoState = it.photoState.copy(shutterFlash = true),
                    photoCapturedBanner = true
                )
            }
            delay(180)
            _uiState.update { it.copy(photoState = it.photoState.copy(shutterFlash = false)) }
            delay(1800)
            _uiState.update { it.copy(photoCapturedBanner = false) }
        }
    }

    fun toggleHeadlights() {
        simulation.headlightsManual = !simulation.headlightsManual
    }

    fun toggleCruiseControl() {
        simulation.player.toggleCruiseControl()
    }

    fun repairCar() {
        simulation.player.repairAndRecover()
    }

    fun shiftUp() {
        simulation.player.shiftUp()
    }

    fun shiftDown() {
        simulation.player.shiftDown()
    }

    // Touch inputs
    fun setTouchGas(value: Float) {
        touchGas = value.coerceIn(0f, 1f)
        pushCombinedInput()
    }

    fun setTouchBrake(value: Float) {
        touchBrake = value.coerceIn(0f, 1f)
        pushCombinedInput()
    }

    fun setTouchSteer(value: Float) {
        touchSteer = value.coerceIn(-1f, 1f)
        pushCombinedInput()
    }

    fun setTouchHandbrake(pressed: Boolean) {
        touchHandbrake = pressed
        pushCombinedInput()
    }

    fun updateTiltSteer(rawTilt: Float) {
        if (_uiState.value.settings.steeringMode == SteeringMode.TILT && _uiState.value.screen == AppScreen.DRIVING) {
            tiltSteer = rawTilt.coerceIn(-1f, 1f)
            pushCombinedInput()
        } else if (tiltSteer != 0f) {
            tiltSteer = 0f
            pushCombinedInput()
        }
    }

    // Hardware keyboard support
    fun handleKeyEvent(keyCode: Int, isDown: Boolean): Boolean {
        if (_uiState.value.screen != AppScreen.DRIVING) return false
        when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> keyGas = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> keyBrake = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> keySteerLeft = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> keySteerRight = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_B -> keyHandbrake = isDown
            KeyEvent.KEYCODE_Q -> keyLookLeft = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_E -> keyLookRight = if (isDown) 1f else 0f
            KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_BUTTON_L1 -> if (isDown) shiftDown()
            KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_BUTTON_R1 -> if (isDown) shiftUp()
            KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_BUTTON_Y -> if (isDown) cycleCamera()
            KeyEvent.KEYCODE_R -> if (isDown) repairCar()
            KeyEvent.KEYCODE_V -> if (isDown) toggleCruiseControl()
            KeyEvent.KEYCODE_P -> if (isDown) togglePhotoMode()
            KeyEvent.KEYCODE_L -> if (isDown) toggleHeadlights()
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_START -> if (isDown) togglePause()
            else -> return false
        }
        pushCombinedInput()
        return true
    }

    // Gamepad analog sticks & triggers
    fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        if (_uiState.value.screen != AppScreen.DRIVING) return false
        val stickX = event.getAxisValue(MotionEvent.AXIS_X)
        padSteer = if (kotlin.math.abs(stickX) > 0.12f) stickX.coerceIn(-1f, 1f) else 0f
        val rTrig = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        )
        val lTrig = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        )
        padGas = rTrig.coerceIn(0f, 1f)
        padBrake = lTrig.coerceIn(0f, 1f)
        pushCombinedInput()
        return true
    }

    fun onActivityResumed() {
        musicSynth.setAppForeground(true)
    }

    fun onActivityPaused() {
        musicSynth.setAppForeground(false)
        if (_uiState.value.screen == AppScreen.DRIVING && !simulation.isPaused && !simulation.isPhotoMode) {
            simulation.isPaused = true
            _uiState.update { it.copy(telemetry = it.telemetry.copy(isPaused = true)) }
        }
    }

    private fun clearInputs() {
        touchGas = 0f; touchBrake = 0f; touchSteer = 0f; touchHandbrake = false; tiltSteer = 0f
        keyGas = 0f; keyBrake = 0f; keySteerLeft = 0f; keySteerRight = 0f; keyHandbrake = false
        keyLookLeft = 0f; keyLookRight = 0f
        padGas = 0f; padBrake = 0f; padSteer = 0f
        glRenderer.controlInput = ControlInput()
    }

    private fun pushCombinedInput() {
        val gas = maxOf(touchGas, keyGas, padGas)
        val brake = maxOf(touchBrake, keyBrake, padBrake)
        val keySteer = keySteerRight - keySteerLeft
        val steer = (touchSteer + keySteer + padSteer + tiltSteer).coerceIn(-1f, 1f)
        val look = keyLookRight - keyLookLeft
        glRenderer.controlInput = ControlInput(
            throttle = gas,
            brake = brake,
            steer = steer,
            handbrake = touchHandbrake || keyHandbrake,
            lookOffset = look
        )
    }

    private fun syncRendererScreen(screen: AppScreen) {
        glRenderer.currentScreen = screen
        musicSynth.updateDrivingState(
            isDriving = screen == AppScreen.DRIVING,
            speedKmh = if (screen == AppScreen.DRIVING) _uiState.value.telemetry.speedKmh else 0f,
            paused = simulation.isPaused
        )
    }

    private fun syncRendererCustomization() {
        val st = _uiState.value
        val spec = GameCatalog.vehicleById(st.selectedVehicleId)
        val cust = st.customizations[spec.id] ?: VehicleCustomization(spec.defaultPaintId, spec.defaultRimId)
        glRenderer.selectedVehicleId = spec.id
        glRenderer.selectedPaintId = cust.paintId
        glRenderer.selectedRimId = cust.rimId
        glRenderer.selectedRacingStripe = cust.racingStripe
        glRenderer.selectedAeroStage = cust.tuning.aeroStage
    }
}
