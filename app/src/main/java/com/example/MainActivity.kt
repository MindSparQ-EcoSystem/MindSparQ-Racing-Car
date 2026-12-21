package com.example

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.graphics.GLTextureView
import com.example.model.AppScreen
import com.example.ui.DrivingHudScreen
import com.example.ui.GarageScreen
import com.example.ui.MainMenuScreen
import com.example.ui.PauseOverlay
import com.example.ui.RacingViewModel
import com.example.ui.ResultsScreen
import com.example.ui.SettingsOverlay
import com.example.ui.StageSelectionScreen
import com.example.ui.VehicleWreckedOverlay
import com.example.ui.theme.MindSparQRacingTheme
import kotlin.math.abs

class MainActivity : ComponentActivity(), SensorEventListener {

    private val viewModel: RacingViewModel by viewModels()
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var smoothedTilt: Float = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setContent {
            MindSparQRacingTheme {
                MindSparQAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        viewModel.onActivityPaused()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.handleKeyEvent(keyCode, isDown = true)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.handleKeyEvent(keyCode, isDown = false)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && viewModel.handleGenericMotionEvent(event)) return true
        return super.onGenericMotionEvent(event)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val rotation = currentDisplayRotation()
        // Map accelerometer axes accurately across all 4 display rotations:
        // Negative steer = turn LEFT on screen, Positive steer = turn RIGHT on screen.
        val rawAxis = when (rotation) {
            Surface.ROTATION_0 -> -event.values[0]    // Portrait: tilt left => +X => negative steer (left)
            Surface.ROTATION_90 -> event.values[1]    // Landscape: tilt left => -Y => negative steer (left)
            Surface.ROTATION_180 -> event.values[0]   // Upside-down portrait
            Surface.ROTATION_270 -> -event.values[1]  // Reverse landscape: tilt left => +Y => negative steer (left)
            else -> -event.values[0]
        }
        // Calm, progressive tilt calibration scaled cleanly with user sensitivity
        val normalized = (rawAxis / 5.4f).coerceIn(-1f, 1f)
        val deadzoned = if (abs(normalized) < 0.08f) 0f else ((abs(normalized) - 0.08f) / 0.92f) * kotlin.math.sign(normalized)
        smoothedTilt += (deadzoned - smoothedTilt) * 0.24f
        viewModel.updateTiltSteer(smoothedTilt)
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

@Composable
private fun MindSparQAppRoot(
    viewModel: RacingViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var attachedGlView by remember { mutableStateOf<GLTextureView?>(null) }

    DisposableEffect(lifecycleOwner, attachedGlView) {
        val view = attachedGlView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Persistent TextureView-backed OpenGL ES 2.0 3D viewport (zero SurfaceSyncGroup timeouts in Compose)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                GLTextureView(context).apply {
                    setRenderer(viewModel.glRenderer)
                    attachedGlView = this
                }
            }
        )

        // Compose Screen Layer
        when (state.screen) {
            AppScreen.MENU -> {
                MainMenuScreen(
                    state = state,
                    onSelectMode = viewModel::selectMode,
                    onSelectStartStage = viewModel::selectStartStage,
                    onStartDriving = viewModel::startDriving,
                    onOpenStageSelection = viewModel::openStageSelection,
                    onOpenGarage = viewModel::openGarage,
                    onOpenSettings = { viewModel.setShowSettings(true) },
                    onCycleWeather = viewModel::cycleWeather,
                    onCycleTimeOfDay = viewModel::cycleTimeOfDay
                )
            }

            AppScreen.STAGE_SELECT -> {
                StageSelectionScreen(
                    state = state,
                    onSelectTimeTrialStage = viewModel::selectTimeTrialStage,
                    onSelectVehicle = viewModel::selectVehicle,
                    onLaunchTimeTrial = viewModel::startDriving,
                    onBack = viewModel::openMenu
                )
            }

            AppScreen.GARAGE -> {
                GarageScreen(
                    state = state,
                    onSelectVehicle = viewModel::selectVehicle,
                    onSelectPaint = viewModel::selectPaint,
                    onSelectRim = viewModel::selectRim,
                    onToggleRacingStripe = viewModel::toggleRacingStripe,
                    onUpdateTuning = viewModel::updateTuning,
                    onResetTuning = viewModel::resetTuningToStock,
                    onOrbit = viewModel::orbitGarage,
                    onBack = viewModel::openMenu,
                    onStartDriving = viewModel::startDriving
                )
            }

            AppScreen.DRIVING -> {
                DrivingHudScreen(
                    state = state,
                    onTouchGas = viewModel::setTouchGas,
                    onTouchBrake = viewModel::setTouchBrake,
                    onTouchSteer = viewModel::setTouchSteer,
                    onTouchHandbrake = viewModel::setTouchHandbrake,
                    onShiftUp = viewModel::shiftUp,
                    onShiftDown = viewModel::shiftDown,
                    onCycleCamera = viewModel::cycleCamera,
                    onToggleHeadlights = viewModel::toggleHeadlights,
                    onToggleCruise = viewModel::toggleCruiseControl,
                    onToggleMusic = viewModel::toggleMusic,
                    onCycleSteeringMode = viewModel::cycleSteeringMode,
                    onRepair = viewModel::repairCar,
                    onTogglePhotoMode = viewModel::togglePhotoMode,
                    onTogglePause = viewModel::togglePause,
                    onUpdatePhotoMode = viewModel::updatePhotoMode,
                    onCapturePhoto = viewModel::capturePhotoSnap,
                    onCycleTimeOfDay = viewModel::cycleTimeOfDay,
                    onCycleWeather = viewModel::cycleWeather
                )

                if (state.telemetry.isWrecked && !state.telemetry.isPaused && !state.telemetry.photoMode) {
                    VehicleWreckedOverlay(
                        state = state,
                        onRepairAndContinue = viewModel::repairCar,
                        onRestart = viewModel::startDriving,
                        onExitToMenu = viewModel::openMenu
                    )
                }

                if (state.telemetry.isPaused) {
                    PauseOverlay(
                        state = state,
                        onResume = viewModel::togglePause,
                        onRestart = viewModel::startDriving,
                        onRepair = viewModel::repairCar,
                        onPhotoMode = viewModel::togglePhotoMode,
                        onOpenSettings = { viewModel.setShowSettings(true) },
                        onChangeStage = if (state.telemetry.mode == com.example.model.GameMode.TIME_TRIAL) {
                            viewModel::openStageSelection
                        } else null,
                        onExitToMenu = viewModel::openMenu
                    )
                }
            }

            AppScreen.RESULTS -> {
                ResultsScreen(
                    state = state,
                    onRestart = viewModel::startDriving,
                    onChangeStage = if (state.telemetry.mode == com.example.model.GameMode.TIME_TRIAL) {
                        viewModel::openStageSelection
                    } else null,
                    onBackToMenu = viewModel::openMenu
                )
            }
        }

        if (state.showSettingsDialog) {
            SettingsOverlay(
                settings = state.settings,
                onUpdateSettings = viewModel::updateSettings,
                onClose = { viewModel.setShowSettings(false) }
            )
        }
    }
}
