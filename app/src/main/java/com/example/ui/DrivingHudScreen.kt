package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CameraMode
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.PhotoFilter
import com.example.model.PhotoModeState
import com.example.model.SteeringMode
import com.example.model.TelemetrySnapshot
import com.example.model.TimeOfDay
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.CarbonObsidian
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SectorGreen
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.ShiftRed
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TitaniumWhite
import com.example.world.MountainRoute

@Composable
fun DrivingHudScreen(
    state: RacingUiState,
    onTouchGas: (Float) -> Unit,
    onTouchBrake: (Float) -> Unit,
    onTouchSteer: (Float) -> Unit,
    onTouchHandbrake: (Boolean) -> Unit,
    onShiftUp: () -> Unit,
    onShiftDown: () -> Unit,
    onCycleCamera: () -> Unit,
    onToggleHeadlights: () -> Unit,
    onToggleCruise: () -> Unit,
    onToggleMusic: () -> Unit,
    onCycleSteeringMode: () -> Unit,
    onRepair: () -> Unit,
    onTogglePhotoMode: () -> Unit,
    onTogglePause: () -> Unit,
    onUpdatePhotoMode: ((PhotoModeState) -> PhotoModeState) -> Unit,
    onCapturePhoto: () -> Unit,
    onCycleTimeOfDay: () -> Unit,
    onCycleWeather: () -> Unit
) {
    val telemetry = state.telemetry

    BackHandler {
        when {
            telemetry.photoMode -> onTogglePhotoMode()
            else -> onTogglePause()
        }
    }

    if (telemetry.photoMode) {
        PhotoModeOverlay(
            photoState = state.photoState,
            photoCaptured = state.photoCapturedBanner,
            timeLabel = state.settings.timeOfDay.displayName,
            weatherLabel = state.settings.weather.displayName,
            onUpdatePhoto = onUpdatePhotoMode,
            onCapture = onCapturePhoto,
            onCycleTime = onCycleTimeOfDay,
            onCycleWeather = onCycleWeather,
            onExitPhotoMode = onTogglePhotoMode
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        // First-person cracked windshield fracture overlay when chassis damage >= 32%
        val isFirstPersonCam = telemetry.cameraMode == CameraMode.HOOD ||
            telemetry.cameraMode == CameraMode.BUMPER ||
            telemetry.cameraMode == CameraMode.COCKPIT
        if (isFirstPersonCam && telemetry.damagePercent >= 32f) {
            WindshieldDamageOverlay(
                damageFraction = ((telemetry.damagePercent - 30f) / 70f).coerceIn(0.15f, 1f),
                modifier = Modifier.fillMaxSize()
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
        val isCompactPortrait = maxWidth < 520.dp

        // TOP TELEMETRY & ACTION BAR
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Stage & Continuous 24 km Progress Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonObsidian.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, CarbonOutline)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(telemetry.stage.accentColor, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${telemetry.stage.code} · ${telemetry.stage.name.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = TitaniumWhite
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        val totalSpanM = (telemetry.routeFinishMeters - telemetry.routeStartMeters).coerceAtLeast(1000f)
                        val progressM = (telemetry.distanceMeters - telemetry.routeStartMeters).coerceIn(0f, totalSpanM)
                        val km = progressM / 1000f
                        val totalKm = totalSpanM / 1000f
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "%.2f / %.2f KM".format(km, totalKm),
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = TelemetryCyan
                            )
                            if (state.settings.showFps) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${telemetry.fps} FPS",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = SlateSilver
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // Thin route/stage progress bar
                        val frac = (progressM / totalSpanM).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .width(156.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(CarbonSurfaceElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(4.dp)
                                    .background(ApexOrange)
                            )
                        }
                    }
                }

                // Race Position / Timer / Ghost Delta Pill
                if (telemetry.mode != GameMode.FREE_DRIVE) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonObsidian.copy(alpha = 0.74f),
                        border = BorderStroke(1.dp, CarbonOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (telemetry.mode == GameMode.ROAD_RACE) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("POS", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                    Text(
                                        text = "P${telemetry.position}/${telemetry.totalRacers}",
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = if (telemetry.position == 1) ShiftAmber else TitaniumWhite
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (telemetry.penaltyTimeSec > 0f) {
                                        "TIME (+${"%.0f".format(telemetry.penaltyTimeSec)}s)"
                                    } else "TIME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (telemetry.penaltyTimeSec > 0f) ShiftRed else SlateSilver
                                )
                                Text(
                                    text = formatTime(telemetry.elapsedTimeSec + telemetry.penaltyTimeSec),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TitaniumWhite
                                )
                                telemetry.ghostDeltaSec?.let { delta ->
                                    val ahead = delta <= 0f
                                    Text(
                                        text = "GHOST ${if (ahead) "" else "+"}${"%.2f".format(delta)}s",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = if (ahead) SectorGreen else ShiftRed
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick HUD Action Buttons (48dp touch targets)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudIconButton(
                        icon = Icons.Filled.Videocam,
                        contentDescription = stringResource(R.string.hud_camera),
                        active = false,
                        testTag = "hud_camera_button",
                        onClick = onCycleCamera
                    )
                    HudIconButton(
                        icon = Icons.Filled.PhotoCamera,
                        contentDescription = stringResource(R.string.action_photo_mode),
                        active = false,
                        testTag = "hud_photo_button",
                        onClick = onTogglePhotoMode
                    )
                    HudIconButton(
                        icon = Icons.Filled.Pause,
                        contentDescription = stringResource(R.string.hud_pause),
                        active = false,
                        testTag = "hud_pause_button",
                        onClick = onTogglePause
                    )
                }
            }

            // Secondary Row: Live Route Mini-Map (+ Radar on compact portrait) | Rear-View Mirror | Right Utility Stack
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RouteMiniMap(
                        telemetry = telemetry,
                        mapSize = if (isCompactPortrait) 86.dp else 104.dp
                    )
                    if (isCompactPortrait && (telemetry.mode != GameMode.TIME_TRIAL || telemetry.nearbyRadarCars.isNotEmpty())) {
                        ProximityRadarWidget(
                            telemetry = telemetry,
                            radarSize = 58.dp
                        )
                    }
                }

                if (telemetry.mode != GameMode.TIME_TRIAL) {
                    RearViewMirrorWidget(
                        telemetry = telemetry,
                        timeOfDay = state.settings.timeOfDay,
                        mirrorWidth = if (isCompactPortrait) 136.dp else 160.dp,
                        mirrorHeight = if (isCompactPortrait) 46.dp else 54.dp
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CarbonObsidian.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "CAM · ${telemetry.cameraMode.displayName.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (isCompactPortrait) {
                        // Vertical column keeps every 48dp circular action button unclipped on narrow phones
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HudIconButton(
                                icon = if (state.settings.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                                contentDescription = "Toggle Racing Music",
                                active = state.settings.musicEnabled,
                                activeTint = TelemetryCyan,
                                testTag = "hud_music_button",
                                onClick = onToggleMusic
                            )
                            HudIconButton(
                                icon = Icons.Filled.ScreenRotation,
                                contentDescription = "Switch Steering Mode (Buttons / Slider / Tilt Sensor)",
                                active = state.settings.steeringMode == SteeringMode.TILT,
                                activeTint = ApexOrange,
                                testTag = "hud_steering_mode_button",
                                onClick = onCycleSteeringMode
                            )
                            HudIconButton(
                                icon = Icons.Filled.LightMode,
                                contentDescription = stringResource(R.string.hud_headlights),
                                active = telemetry.headlightsOn,
                                activeTint = ShiftAmber,
                                testTag = "hud_lights_button",
                                onClick = onToggleHeadlights
                            )
                            if (telemetry.mode == GameMode.FREE_DRIVE) {
                                HudIconButton(
                                    icon = Icons.Filled.Speed,
                                    contentDescription = stringResource(R.string.hud_cruise),
                                    active = telemetry.cruiseControlActive,
                                    activeTint = SectorGreen,
                                    testTag = "hud_cruise_button",
                                    onClick = onToggleCruise
                                )
                            }
                            if (telemetry.damagePercent > 1f || telemetry.mode == GameMode.FREE_DRIVE) {
                                HudIconButton(
                                    icon = Icons.Filled.Build,
                                    contentDescription = stringResource(R.string.action_repair),
                                    active = telemetry.damagePercent > 35f,
                                    activeTint = ShiftRed,
                                    testTag = "hud_repair_button",
                                    onClick = onRepair
                                )
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudIconButton(
                                icon = if (state.settings.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                                contentDescription = "Toggle Racing Music",
                                active = state.settings.musicEnabled,
                                activeTint = TelemetryCyan,
                                testTag = "hud_music_button",
                                onClick = onToggleMusic
                            )
                            HudIconButton(
                                icon = Icons.Filled.ScreenRotation,
                                contentDescription = "Switch Steering Mode (Buttons / Slider / Tilt Sensor)",
                                active = state.settings.steeringMode == SteeringMode.TILT,
                                activeTint = ApexOrange,
                                testTag = "hud_steering_mode_button",
                                onClick = onCycleSteeringMode
                            )
                            HudIconButton(
                                icon = Icons.Filled.LightMode,
                                contentDescription = stringResource(R.string.hud_headlights),
                                active = telemetry.headlightsOn,
                                activeTint = ShiftAmber,
                                testTag = "hud_lights_button",
                                onClick = onToggleHeadlights
                            )
                            if (telemetry.mode == GameMode.FREE_DRIVE) {
                                HudIconButton(
                                    icon = Icons.Filled.Speed,
                                    contentDescription = stringResource(R.string.hud_cruise),
                                    active = telemetry.cruiseControlActive,
                                    activeTint = SectorGreen,
                                    testTag = "hud_cruise_button",
                                    onClick = onToggleCruise
                                )
                            }
                            if (telemetry.damagePercent > 1f || telemetry.mode == GameMode.FREE_DRIVE) {
                                HudIconButton(
                                    icon = Icons.Filled.Build,
                                    contentDescription = stringResource(R.string.action_repair),
                                    active = telemetry.damagePercent > 35f,
                                    activeTint = ShiftRed,
                                    testTag = "hud_repair_button",
                                    onClick = onRepair
                                )
                            }
                        }
                    }
                }
            }
        }

        // CENTER STAGE / PENALTY DYNAMIC BANNERS
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(
                visible = telemetry.lastSectorBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonObsidian.copy(alpha = 0.85f),
                    border = BorderStroke(1.2.dp, TelemetryCyan)
                ) {
                    Text(
                        text = telemetry.lastSectorBanner.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = telemetry.penaltyBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ShiftRed.copy(alpha = 0.90f)
                ) {
                    Text(
                        text = telemetry.penaltyBanner.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = TitaniumWhite,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = telemetry.damagePercent >= 65f && !telemetry.isWrecked && telemetry.penaltyBanner == null && telemetry.countdownStage == 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    onClick = onRepair,
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonObsidian.copy(alpha = 0.86f),
                    border = BorderStroke(1.2.dp, ShiftRed),
                    modifier = Modifier.testTag("hud_heavy_damage_repair_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Build,
                            contentDescription = stringResource(R.string.action_repair),
                            tint = ShiftRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "DMG ${telemetry.damagePercent.toInt()}% · TAP TO REPAIR",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = TitaniumWhite
                        )
                    }
                }
            }
        }

        // PRE-RACE 3-2-1-GO COUNTDOWN STARTING GANTRY LIGHTS
        AnimatedVisibility(
            visible = telemetry.countdownStage != 0 && !telemetry.isPaused,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 84.dp)
        ) {
            CountdownLightsOverlay(countdownStage = telemetry.countdownStage)
        }

        // BOTTOM MOTORSPORT CLUSTER + PROXIMITY RADAR + MULTI-TOUCH DRIVING CONTROLS
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Telemetry Cluster (+ Proximity Radar beside it on wide screens only)
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isCompactPortrait && (telemetry.mode != GameMode.TIME_TRIAL || telemetry.nearbyRadarCars.isNotEmpty())) {
                    ProximityRadarWidget(telemetry = telemetry, radarSize = 64.dp)
                }
                TelemetryCluster(
                    telemetry = telemetry,
                    manualTransmission = state.settings.manualTransmission,
                    onShiftDown = onShiftDown,
                    onShiftUp = onShiftUp
                )
            }

            // Ergonomic Driving Controls Row (Left: Steering · Right: Handbrake + Brake + Gas)
            val steerW = if (isCompactPortrait) 66.dp else 78.dp
            val pedalH = if (isCompactPortrait) 64.dp else 68.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Steering Control Area
                when (state.settings.steeringMode) {
                    SteeringMode.TOUCH_BUTTONS -> {
                        var leftHeld by remember { mutableStateOf(false) }
                        var rightHeld by remember { mutableStateOf(false) }
                        Row(horizontalArrangement = Arrangement.spacedBy(if (isCompactPortrait) 6.dp else 10.dp)) {
                            HoldActionPad(
                                label = "LEFT",
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                accent = TelemetryCyan,
                                width = steerW,
                                height = pedalH,
                                testTag = "steer_left_button",
                                onHoldChange = { held ->
                                    leftHeld = held
                                    onTouchSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                                }
                            )
                            HoldActionPad(
                                label = "RIGHT",
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                accent = TelemetryCyan,
                                width = steerW,
                                height = pedalH,
                                testTag = "steer_right_button",
                                onHoldChange = { held ->
                                    rightHeld = held
                                    onTouchSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                                }
                            )
                        }
                    }

                    SteeringMode.SLIDER -> {
                        AnalogSteeringSlider(
                            onSteerChange = onTouchSteer,
                            modifier = Modifier.width(if (isCompactPortrait) 144.dp else 178.dp)
                        )
                    }

                    SteeringMode.TILT -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonObsidian.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("TILT STEERING", style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "TILT TO STEER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateSilver
                                )
                            }
                        }
                    }
                }

                // Pedals + Handbrake Area
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactPortrait) 6.dp else 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    HoldActionPad(
                        label = stringResource(R.string.hud_handbrake),
                        icon = null,
                        accent = ShiftAmber,
                        width = if (isCompactPortrait) 54.dp else 62.dp,
                        height = if (isCompactPortrait) 54.dp else 58.dp,
                        testTag = "handbrake_button",
                        onHoldChange = onTouchHandbrake
                    )
                    HoldActionPad(
                        label = stringResource(R.string.hud_brake),
                        icon = null,
                        accent = ShiftRed,
                        width = if (isCompactPortrait) 64.dp else 74.dp,
                        height = pedalH,
                        testTag = "brake_pedal_button",
                        onHoldChange = { held -> onTouchBrake(if (held) 1f else 0f) }
                    )
                    HoldActionPad(
                        label = stringResource(R.string.hud_accelerate),
                        icon = null,
                        accent = ApexOrange,
                        width = if (isCompactPortrait) 70.dp else 82.dp,
                        height = if (isCompactPortrait) 72.dp else 78.dp,
                        testTag = "gas_pedal_button",
                        onHoldChange = { held -> onTouchGas(if (held) 1f else 0f) }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun CountdownLightsOverlay(countdownStage: Int) {
    val isGo = countdownStage == -1
    val activeLights = when (countdownStage) {
        3 -> 1
        2 -> 2
        1 -> 3
        -1 -> 3
        else -> 0
    }
    val headline = when (countdownStage) {
        3 -> "3"
        2 -> "2"
        1 -> "1"
        -1 -> "GO!"
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CarbonObsidian.copy(alpha = 0.86f),
        border = BorderStroke(1.6.dp, if (isGo) SectorGreen else ShiftRed.copy(alpha = 0.85f)),
        modifier = Modifier.testTag("countdown_lights_overlay")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (pod in 1..3) {
                    val lit = pod <= activeLights
                    val podColor = when {
                        !lit -> CarbonSurfaceElevated
                        isGo -> SectorGreen
                        else -> ShiftRed
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(podColor)
                            .padding(2.dp)
                    ) {
                        if (lit) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .size(7.dp)
                                    .background(Color.White.copy(alpha = 0.65f), CircleShape)
                            )
                        }
                    }
                }
            }
            Text(
                text = headline,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 30.sp,
                color = if (isGo) SectorGreen else TitaniumWhite
            )
        }
    }
}

@Composable
private fun RearViewMirrorWidget(
    telemetry: TelemetrySnapshot,
    timeOfDay: TimeOfDay,
    mirrorWidth: androidx.compose.ui.unit.Dp = 154.dp,
    mirrorHeight: androidx.compose.ui.unit.Dp = 52.dp
) {
    val closeCarBehind = telemetry.rearMirrorCars.any { it.distanceM < 13f }
    val borderColor = if (closeCarBehind) ShiftAmber else CarbonOutline

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonObsidian.copy(alpha = 0.82f),
        border = BorderStroke(if (closeCarBehind) 1.6.dp else 1.2.dp, borderColor),
        modifier = Modifier
            .width(mirrorWidth)
            .height(mirrorHeight)
            .testTag("hud_rear_view_mirror")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val horizonY = h * 0.44f

                // Sky reflection gradient matched to time of day
                val (skyTop, skyBot) = when (timeOfDay) {
                    TimeOfDay.MORNING -> Color(0xFF2E66A8) to Color(0xFF9AC2E6)
                    TimeOfDay.MIDDAY -> Color(0xFF1F5EC4) to Color(0xFF8CC4F2)
                    TimeOfDay.SUNSET -> Color(0xFF32397A) to Color(0xFFE87A45)
                    TimeOfDay.DUSK_NIGHT -> Color(0xFF070C1D) to Color(0xFF192542)
                }
                drawRect(
                    brush = Brush.verticalGradient(listOf(skyTop, skyBot), 0f, horizonY),
                    size = Size(w, horizonY)
                )
                // Ground shoulder backdrop
                drawRect(
                    color = Color(0xFF1E2623),
                    topLeft = Offset(0f, horizonY),
                    size = Size(w, h - horizonY)
                )

                // Receding curved mountain asphalt behind the player
                val curveShift = (telemetry.mirrorRoadCurvature * 1400f).coerceIn(-w * 0.28f, w * 0.28f)
                val vanishX = w * 0.5f + curveShift
                val roadPath = Path().apply {
                    moveTo(vanishX - w * 0.08f, horizonY)
                    lineTo(vanishX + w * 0.08f, horizonY)
                    lineTo(w * 0.96f, h)
                    lineTo(w * 0.04f, h)
                    close()
                }
                drawPath(roadPath, color = Color(0xFF2A2F37))

                // Dashed center divider receding to horizon
                drawLine(
                    color = Color.White.copy(alpha = 0.55f),
                    start = Offset(vanishX, horizonY + 2f),
                    end = Offset(w * 0.5f, h),
                    strokeWidth = 1.6f
                )

                // Perspective-scaled approaching rival / traffic cars in mirror
                for (car in telemetry.rearMirrorCars) {
                    val depthNorm = (1f - (car.distanceM / 92f)).coerceIn(0.05f, 1f)
                    val persp = depthNorm * depthNorm
                    val carY = horizonY + (h - horizonY - 6f) * (0.14f + persp * 0.78f)
                    val roadHalfAtY = (w * 0.08f) + (w * 0.42f) * ((carY - horizonY) / (h - horizonY))
                    val centerAtY = vanishX + (w * 0.5f - vanishX) * ((carY - horizonY) / (h - horizonY))
                    val carX = (centerAtY + car.relLateralNorm * roadHalfAtY * 0.85f).coerceIn(10f, w - 10f)

                    val carW = (8f + persp * 28f).coerceIn(7f, 34f)
                    val carH = (carW * 0.46f).coerceIn(4f, 16f)

                    // Car silhouette + roofline
                    drawRoundRect(
                        color = car.paintColor,
                        topLeft = Offset(carX - carW * 0.5f, carY - carH),
                        size = Size(carW, carH),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                    drawRoundRect(
                        color = Color(0xFF141A24),
                        topLeft = Offset(carX - carW * 0.34f, carY - carH * 1.24f),
                        size = Size(carW * 0.68f, carH * 0.42f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                    // Glowing approaching headlights
                    if (car.headlightsOn || car.distanceM < 35f) {
                        val hlRad = (1.5f + persp * 2.4f)
                        drawCircle(Color(0xFFFFF4C2), hlRad, Offset(carX - carW * 0.32f, carY - carH * 0.38f))
                        drawCircle(Color(0xFFFFF4C2), hlRad, Offset(carX + carW * 0.32f, carY - carH * 0.38f))
                    }
                }
            }
            Text(
                text = "REAR",
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                color = SlateSilver.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ProximityRadarWidget(
    telemetry: TelemetrySnapshot,
    radarSize: androidx.compose.ui.unit.Dp = 64.dp
) {
    val cars = telemetry.nearbyRadarCars
    val leftDanger = cars.any { !it.isGhost && it.relScreenRightM < -0.5f && it.relScreenRightM > -5.5f && kotlin.math.abs(it.relForwardM) < 9.5f }
    val rightDanger = cars.any { !it.isGhost && it.relScreenRightM > 0.5f && it.relScreenRightM < 5.5f && kotlin.math.abs(it.relForwardM) < 9.5f }
    val anyClose = leftDanger || rightDanger

    Surface(
        shape = CircleShape,
        color = CarbonObsidian.copy(alpha = 0.78f),
        border = BorderStroke(1.2.dp, if (anyClose) ShiftRed else CarbonOutline),
        modifier = Modifier
            .size(radarSize)
            .testTag("hud_proximity_radar")
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = size.minDimension * 0.48f

            // Concentric radar rings
            drawCircle(color = CarbonOutline.copy(alpha = 0.55f), radius = r, style = Stroke(width = 1f))
            drawCircle(color = CarbonOutline.copy(alpha = 0.35f), radius = r * 0.52f, style = Stroke(width = 1f))

            // Side blind-spot warning arcs
            if (leftDanger) {
                drawArc(
                    color = ShiftRed,
                    startAngle = 140f,
                    sweepAngle = 80f,
                    useCenter = false,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }
            if (rightDanger) {
                drawArc(
                    color = ShiftRed,
                    startAngle = -40f,
                    sweepAngle = 80f,
                    useCenter = false,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }

            // Player car marker in center
            drawRoundRect(
                color = ApexOrange,
                topLeft = Offset(cx - 3.5f, cy - 6.5f),
                size = Size(7f, 13f),
                cornerRadius = CornerRadius(2f, 2f)
            )

            // Nearby AI rivals, traffic & ghost blips
            for (car in cars) {
                val nx = (car.relScreenRightM / 11f).coerceIn(-0.9f, 0.9f)
                val ny = (-car.relForwardM / 36f).coerceIn(-0.9f, 0.9f)
                val bx = cx + nx * r
                val by = cy + ny * r
                val col = when {
                    car.isGhost -> TelemetryCyan
                    car.isTraffic -> SlateSilver
                    kotlin.math.abs(car.relForwardM) < 9f -> ShiftRed
                    else -> ShiftAmber
                }
                drawRoundRect(
                    color = col,
                    topLeft = Offset(bx - 3f, by - 5.2f),
                    size = Size(6f, 10.4f),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }
    }
}

@Composable
private fun WindshieldDamageOverlay(
    damageFraction: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val alpha = (0.28f + damageFraction * 0.45f).coerceIn(0.25f, 0.72f)
        val crackColor = Color(0xFFEAF6FF).copy(alpha = alpha)

        // Upper-right impact spiderweb
        val p1 = Offset(w * 0.86f, h * 0.14f)
        val spokes1 = listOf(
            Offset(w * 0.72f, h * 0.04f),
            Offset(w * 0.98f, h * 0.08f),
            Offset(w * 0.95f, h * 0.30f),
            Offset(w * 0.76f, h * 0.26f),
            Offset(w * 0.66f, h * 0.16f)
        )
        for (end in spokes1) {
            drawLine(crackColor, p1, end, strokeWidth = 1.6f)
        }
        drawCircle(crackColor, radius = 14f, center = p1, style = Stroke(width = 1.3f))

        // Additional lower-left fracture when damage > 55%
        if (damageFraction > 0.45f) {
            val p2 = Offset(w * 0.14f, h * 0.22f)
            val spokes2 = listOf(
                Offset(w * 0.02f, h * 0.12f),
                Offset(w * 0.26f, h * 0.10f),
                Offset(w * 0.28f, h * 0.34f),
                Offset(w * 0.05f, h * 0.38f)
            )
            for (end in spokes2) {
                drawLine(crackColor, p2, end, strokeWidth = 1.5f)
            }
            drawCircle(crackColor, radius = 12f, center = p2, style = Stroke(width = 1.2f))
        }
    }
}

@Composable
private fun RouteMiniMap(
    telemetry: TelemetrySnapshot,
    mapSize: androidx.compose.ui.unit.Dp = 104.dp
) {
    val roadPts = remember((telemetry.distanceMeters / 16f).toInt()) {
        MountainRoute.extractMiniMapPoints(telemetry.distanceMeters)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonObsidian.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, CarbonOutline),
        modifier = Modifier.size(mapSize)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = size.width
            val h = size.height
            val scale = w / 760f
            val originX = w * 0.5f
            val originY = h * 0.76f

            if (roadPts.size >= 2) {
                val path = Path()
                roadPts.forEachIndexed { i, (rx, rf) ->
                    val px = originX + rx * scale
                    val py = originY - rf * scale
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path = path,
                    color = SlateSilver.copy(alpha = 0.75f),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }

            // Draw AI rival / traffic markers
            telemetry.opponentPositions.forEach { (ox, ofwd) ->
                val px = (originX + ox * scale).coerceIn(4f, w - 4f)
                val py = (originY - ofwd * scale).coerceIn(4f, h - 4f)
                drawCircle(color = ShiftAmber, radius = 4f, center = Offset(px, py))
            }

            // Draw Time Trial Ghost marker
            telemetry.ghostPosition?.let { (gx, gfwd) ->
                val px = (originX + gx * scale).coerceIn(4f, w - 4f)
                val py = (originY - gfwd * scale).coerceIn(4f, h - 4f)
                drawCircle(color = TelemetryCyan, radius = 4.5f, center = Offset(px, py))
            }

            // Player marker
            drawCircle(color = ApexOrange, radius = 5.5f, center = Offset(originX, originY))
            drawCircle(color = TitaniumWhite, radius = 2.5f, center = Offset(originX, originY))
        }
    }
}

@Composable
private fun TelemetryCluster(
    telemetry: TelemetrySnapshot,
    manualTransmission: Boolean,
    onShiftDown: () -> Unit,
    onShiftUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rpmFrac = (telemetry.rpm / telemetry.maxRpm).coerceIn(0f, 1f)
    val inRedline = telemetry.rpm >= telemetry.redlineRpm * 0.94f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonObsidian.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, if (inRedline) ShiftRed else CarbonOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Segmented Motorsport RPM Bar
            val segments = 20
            val litCount = (rpmFrac * segments).toInt()
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until segments) {
                    val lit = i < litCount
                    val segColor = when {
                        !lit -> CarbonSurfaceElevated
                        i >= 16 -> ShiftRed
                        i >= 12 -> ShiftAmber
                        else -> TelemetryCyan
                    }
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(if (i >= 16) 9.dp else 7.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(segColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (manualTransmission) {
                    ShiftPaddleButton("-", "shift_down_button", onShiftDown)
                }

                // Gear Box Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (inRedline) ShiftRed.copy(alpha = 0.3f) else CarbonSurfaceElevated,
                    border = BorderStroke(1.dp, if (inRedline) ShiftRed else ApexOrange)
                ) {
                    Text(
                        text = if (telemetry.gear == -1) "R" else "${telemetry.gear}",
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = if (inRedline) ShiftRed else ApexOrange,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 2.dp)
                    )
                }

                // Digital Speedometer
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "%03d".format(telemetry.speedKmh.toInt()),
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = TitaniumWhite
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "KM/H",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                // Assists & Damage Column
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AssistPill("ABS", telemetry.absActive, ShiftAmber)
                        AssistPill("TCS", telemetry.tcsActive, TelemetryCyan)
                    }
                    if (telemetry.damagePercent > 1f) {
                        val dmgColor = when {
                            telemetry.damagePercent >= 60f -> ShiftRed
                            telemetry.damagePercent >= 30f -> ShiftAmber
                            else -> SectorGreen
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "DMG ${telemetry.damagePercent.toInt()}%",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = dmgColor
                            )
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(CarbonSurfaceElevated)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((telemetry.damagePercent / 100f).coerceIn(0f, 1f))
                                        .height(4.dp)
                                        .background(dmgColor)
                                )
                            }
                        }
                    } else if (telemetry.cruiseControlActive) {
                        Text(
                            text = "CRUISE ${telemetry.cruiseTargetKmh.toInt()}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = SectorGreen
                        )
                    } else {
                        Text(
                            text = "${telemetry.rpm.toInt()} RPM",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = SlateSilver
                        )
                    }
                }

                if (manualTransmission) {
                    ShiftPaddleButton("+", "shift_up_button", onShiftUp)
                }
            }
        }
    }
}

@Composable
private fun AssistPill(label: String, active: Boolean, activeColor: Color) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (active) activeColor else CarbonSurfaceElevated
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) CarbonObsidian else SlateSilver,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ShiftPaddleButton(symbol: String, tag: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CarbonSurfaceElevated,
        border = BorderStroke(1.dp, TelemetryCyan),
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = TitaniumWhite
            )
        }
    }
}

@Composable
private fun HoldActionPad(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    accent: Color,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    testTag: String,
    onHoldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (pressed) accent.copy(alpha = 0.48f) else CarbonObsidian.copy(alpha = 0.72f),
        border = BorderStroke(if (pressed) 2.dp else 1.2.dp, if (pressed) accent else accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .size(width = width, height = height)
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onHoldChange(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                    } finally {
                        pressed = false
                        onHoldChange(false)
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = TitaniumWhite,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TitaniumWhite
                )
            }
        }
    }
}

@Composable
private fun AnalogSteeringSlider(
    onSteerChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var steerVal by remember { mutableFloatStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonObsidian.copy(alpha = 0.74f),
        border = BorderStroke(1.2.dp, TelemetryCyan.copy(alpha = 0.6f)),
        modifier = modifier
            .height(66.dp)
            .testTag("analog_steer_slider")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    steerVal = ((down.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                    onSteerChange(steerVal)
                    while (true) {
                        val evt = awaitPointerEvent()
                        val change = evt.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            steerVal = 0f
                            onSteerChange(0f)
                            break
                        }
                        steerVal = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        onSteerChange(steerVal)
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(CarbonSurfaceElevated, RoundedCornerShape(3.dp))
            )
            // Thumb indicator
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * (0.5f + steerVal * 0.42f)
                drawCircle(color = TelemetryCyan, radius = 18.dp.toPx(), center = Offset(cx, size.height * 0.5f))
                drawCircle(color = CarbonObsidian, radius = 8.dp.toPx(), center = Offset(cx, size.height * 0.5f))
            }
        }
    }
}

@Composable
private fun HudIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    activeTint: Color = ApexOrange,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (active) activeTint.copy(alpha = 0.25f) else CarbonObsidian.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (active) activeTint else CarbonOutline)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) activeTint else TitaniumWhite,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun PhotoModeOverlay(
    photoState: PhotoModeState,
    photoCaptured: Boolean,
    timeLabel: String,
    weatherLabel: String,
    onUpdatePhoto: ((PhotoModeState) -> PhotoModeState) -> Unit,
    onCapture: () -> Unit,
    onCycleTime: () -> Unit,
    onCycleWeather: () -> Unit,
    onExitPhotoMode: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onUpdatePhoto { ps ->
                        ps.copy(
                            orbitYawDeg = (ps.orbitYawDeg - dragAmount.x * 0.35f) % 360f,
                            orbitPitchDeg = (ps.orbitPitchDeg + dragAmount.y * 0.2f).coerceIn(3f, 55f)
                        )
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        if (photoState.shutterFlash) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.65f))
            )
        }

        // Top controls (always keep Hide UI + Exit accessible)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!photoState.hideUi) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonObsidian.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, TelemetryCyan)
                ) {
                    Text(
                        text = "PHOTO MODE · DRAG TO ORBIT",
                        style = MaterialTheme.typography.labelLarge,
                        color = TitaniumWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudIconButton(
                    icon = if (photoState.hideUi) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = "Toggle Photo UI",
                    active = photoState.hideUi,
                    testTag = "photo_toggle_ui_button",
                    onClick = { onUpdatePhoto { it.copy(hideUi = !it.hideUi) } }
                )
                HudIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_close),
                    active = false,
                    testTag = "photo_exit_button",
                    onClick = onExitPhotoMode
                )
            }
        }

        if (photoCaptured) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SectorGreen.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_photo_saved),
                    style = MaterialTheme.typography.labelLarge,
                    color = CarbonObsidian,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        if (!photoState.hideUi) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CarbonSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, CarbonOutline),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CAMERA DISTANCE", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                        Text(
                            text = "%.1f M".format(photoState.distanceMeters),
                            style = MaterialTheme.typography.labelMedium,
                            color = TitaniumWhite
                        )
                    }
                    Slider(
                        value = photoState.distanceMeters,
                        onValueChange = { d -> onUpdatePhoto { it.copy(distanceMeters = d) } },
                        valueRange = 3.8f..16.0f,
                        colors = SliderDefaults.colors(thumbColor = ApexOrange, activeTrackColor = ApexOrange)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhotoFilter.entries.forEach { f ->
                            val sel = photoState.filter == f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) ApexOrange.copy(alpha = 0.25f) else CarbonSurfaceElevated,
                                border = BorderStroke(1.dp, if (sel) ApexOrange else CarbonOutline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onUpdatePhoto { it.copy(filter = f) } }
                            ) {
                                Text(
                                    text = f.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TitaniumWhite,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonSurfaceElevated,
                            border = BorderStroke(1.dp, CarbonOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onCycleTime)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.WbSunny, null, tint = ShiftAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(timeLabel, style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonSurfaceElevated,
                            border = BorderStroke(1.dp, CarbonOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onCycleWeather)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.WaterDrop, null, tint = TelemetryCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(weatherLabel, style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
                            }
                        }
                        Button(
                            onClick = onCapture,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ApexOrange),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("photo_snap_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SNAP", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
