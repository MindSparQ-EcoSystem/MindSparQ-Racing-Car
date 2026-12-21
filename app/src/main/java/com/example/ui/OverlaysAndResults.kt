package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.GameSettings
import com.example.model.GraphicsQuality
import com.example.model.MusicTrack
import com.example.model.SteeringMode
import com.example.model.TimeOfDay
import com.example.model.WeatherType
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.CarbonObsidian
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SectorGreen
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.ShiftRed
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TitaniumWhite

@Composable
fun PauseOverlay(
    state: RacingUiState,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onRepair: () -> Unit,
    onPhotoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onChangeStage: (() -> Unit)? = null,
    onExitToMenu: () -> Unit
) {
    BackHandler(onBack = onResume)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonObsidian.copy(alpha = 0.78f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CarbonSurface,
            border = BorderStroke(1.2.dp, CarbonOutline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_paused),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TitaniumWhite
                )
                Text(
                    text = "${state.telemetry.mode.displayName} · ${state.telemetry.stage.name} (${"%.2f".format(state.telemetry.distanceMeters / 1000f)} km)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateSilver
                )
                HorizontalDivider(color = CarbonOutline)

                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ApexOrange),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pause_resume_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onRepair()
                            onResume()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pause_repair_button")
                    ) {
                        Icon(Icons.Filled.Build, null, tint = TelemetryCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REPAIR", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                    OutlinedButton(
                        onClick = onPhotoMode,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pause_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoCamera, null, tint = ShiftAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PHOTO", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pause_restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("RESTART", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pause_settings_button")
                    ) {
                        Icon(Icons.Filled.Settings, null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SETTINGS", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                }

                if (onChangeStage != null) {
                    OutlinedButton(
                        onClick = onChangeStage,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pause_change_stage_button")
                    ) {
                        Text("CHANGE TIME TRIAL STAGE", style = MaterialTheme.typography.labelLarge, color = TelemetryCyan)
                    }
                }

                OutlinedButton(
                    onClick = onExitToMenu,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CarbonOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_exit_menu_button")
                ) {
                    Icon(Icons.Filled.Home, null, tint = SlateSilver, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_exit_menu), style = MaterialTheme.typography.labelLarge, color = SlateSilver)
                }
            }
        }
    }
}

@Composable
fun VehicleWreckedOverlay(
    state: RacingUiState,
    onRepairAndContinue: () -> Unit,
    onRestart: () -> Unit,
    onExitToMenu: () -> Unit
) {
    val t = state.telemetry
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonObsidian.copy(alpha = 0.72f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CarbonSurface,
            border = BorderStroke(1.6.dp, ShiftRed),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("vehicle_wrecked_overlay")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Vehicle Wrecked",
                    tint = ShiftRed,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "VEHICLE WRECKED",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = ShiftRed
                )
                Text(
                    text = "100% CHASSIS DAMAGE · ENGINE STOPPED",
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    color = TitaniumWhite
                )
                Text(
                    text = "${t.stage.code} · ${"%.2f".format(t.distanceMeters / 1000f)} KM · TOP ${t.topSpeedKmh.toInt()} KM/H",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = SlateSilver
                )

                HorizontalDivider(color = CarbonOutline)

                Button(
                    onClick = onRepairAndContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = ApexOrange, contentColor = CarbonObsidian),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("wrecked_repair_button")
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("REPAIR & CONTINUE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("wrecked_restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("RESTART", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                    OutlinedButton(
                        onClick = onExitToMenu,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("wrecked_menu_button")
                    ) {
                        Icon(Icons.Filled.Home, null, tint = SlateSilver, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MENU", style = MaterialTheme.typography.labelLarge, color = SlateSilver)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsOverlay(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonObsidian.copy(alpha = 0.84f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CarbonSurface,
            border = BorderStroke(1.2.dp, CarbonOutline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.label_settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TitaniumWhite
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("settings_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = TitaniumWhite)
                    }
                }

                HorizontalDivider(color = CarbonOutline)
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingChipGroup(
                        title = "GRAPHICS QUALITY",
                        options = GraphicsQuality.entries,
                        selected = settings.graphicsQuality,
                        labelOf = { it.displayName },
                        onSelect = { q -> onUpdateSettings { it.copy(graphicsQuality = q) } }
                    )

                    SettingChipGroup(
                        title = "TIME OF DAY",
                        options = TimeOfDay.entries,
                        selected = settings.timeOfDay,
                        labelOf = { it.displayName },
                        onSelect = { t -> onUpdateSettings { it.copy(timeOfDay = t) } }
                    )

                    SettingChipGroup(
                        title = "WEATHER & ROAD GRIP",
                        options = WeatherType.entries,
                        selected = settings.weather,
                        labelOf = { it.displayName },
                        onSelect = { w -> onUpdateSettings { it.copy(weather = w) } }
                    )

                    SettingChipGroup(
                        title = "STEERING INTERFACE (BUTTONS / SLIDER / TILT SENSOR)",
                        options = SteeringMode.entries,
                        selected = settings.steeringMode,
                        labelOf = { it.displayName },
                        onSelect = { m -> onUpdateSettings { it.copy(steeringMode = m) } }
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("STEERING & SENSOR SENSITIVITY", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                            Text(
                                "${(settings.steeringSensitivity * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = TelemetryCyan
                            )
                        }
                        Slider(
                            value = settings.steeringSensitivity,
                            onValueChange = { v -> onUpdateSettings { it.copy(steeringSensitivity = v.coerceIn(0.20f, 1.0f)) } },
                            valueRange = 0.20f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = TelemetryCyan, activeTrackColor = TelemetryCyan),
                            modifier = Modifier.testTag("slider_steering_sensitivity")
                        )
                    }

                    SettingChipGroup(
                        title = "AI OPPONENT PACE",
                        options = Difficulty.entries,
                        selected = settings.difficulty,
                        labelOf = { it.displayName },
                        onSelect = { d -> onUpdateSettings { it.copy(difficulty = d) } }
                    )

                    HorizontalDivider(color = CarbonOutline)

                    SettingToggleRow(
                        title = "Racing Soundtrack Music",
                        checked = settings.musicEnabled,
                        tag = "toggle_music",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(musicEnabled = v) } }
                    )

                    if (settings.musicEnabled) {
                        SettingChipGroup(
                            title = "MUSIC TRACK",
                            options = MusicTrack.entries,
                            selected = settings.musicTrack,
                            labelOf = { it.displayName },
                            onSelect = { tr -> onUpdateSettings { it.copy(musicTrack = tr) } }
                        )
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("MUSIC VOLUME", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                Text(
                                    "${(settings.musicVolume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TitaniumWhite
                                )
                            }
                            Slider(
                                value = settings.musicVolume,
                                onValueChange = { v -> onUpdateSettings { it.copy(musicVolume = v) } },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = TelemetryCyan, activeTrackColor = TelemetryCyan),
                                modifier = Modifier.testTag("slider_music_volume")
                            )
                        }
                    }

                    SettingToggleRow(
                        title = "Manual Transmission (- / + Paddles)",
                        checked = settings.manualTransmission,
                        tag = "toggle_manual_trans",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(manualTransmission = v) } }
                    )
                    SettingToggleRow(
                        title = "Anti-Lock Braking System (ABS)",
                        checked = settings.absEnabled,
                        tag = "toggle_abs",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(absEnabled = v) } }
                    )
                    SettingToggleRow(
                        title = "Traction Control System (TCS)",
                        checked = settings.tcsEnabled,
                        tag = "toggle_tcs",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(tcsEnabled = v) } }
                    )
                    SettingToggleRow(
                        title = "Show Live FPS Counter",
                        checked = settings.showFps,
                        tag = "toggle_fps",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showFps = v) } }
                    )
                    SettingToggleRow(
                        title = "Haptic Vibration (Curbs, Shifts & Impacts)",
                        checked = settings.hapticsEnabled,
                        tag = "toggle_haptics",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(hapticsEnabled = v) } }
                    )
                    SettingToggleRow(
                        title = "Synthesized Engine & Tire Audio",
                        checked = settings.soundEnabled,
                        tag = "toggle_sound",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(soundEnabled = v) } }
                    )

                    if (settings.soundEnabled) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("MASTER VOLUME", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                Text(
                                    "${(settings.masterVolume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TitaniumWhite
                                )
                            }
                            Slider(
                                value = settings.masterVolume,
                                onValueChange = { v -> onUpdateSettings { it.copy(masterVolume = v) } },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = ApexOrange, activeTrackColor = ApexOrange)
                            )
                        }
                    }

                    Text(
                        text = "Keyboard / Gamepad: WASD or Arrows to drive · Space Handbrake · Z/X Gears · C Camera · Q/E Look · R Repair · V Cruise · P Photo",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver
                    )
                }
            }
        }
    }
}

@Composable
fun ResultsScreen(
    state: RacingUiState,
    onRestart: () -> Unit,
    onChangeStage: (() -> Unit)? = null,
    onBackToMenu: () -> Unit
) {
    BackHandler(onBack = onBackToMenu)
    val t = state.telemetry
    val totalTime = t.elapsedTimeSec + t.penaltyTimeSec
    val completedTitle = when {
        t.mode == GameMode.ROAD_RACE -> "FINISHED P${t.position} OF 6"
        t.selectedTimeTrialStage != null -> "${com.example.model.GameCatalog.stages[t.selectedTimeTrialStage].name.uppercase()} COMPLETE"
        else -> "24 KM COMPLETED"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonObsidian.copy(alpha = 0.84f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CarbonSurface,
            border = BorderStroke(1.4.dp, ApexOrange),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_results_finish),
                            style = MaterialTheme.typography.labelMedium,
                            color = ApexOrange
                        )
                        Text(
                            text = completedTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = TitaniumWhite
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = ShiftAmber,
                        modifier = Modifier.size(38.dp)
                    )
                }

                if (t.newBestTime) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SectorGreen.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, SectorGreen)
                    ) {
                        Text(
                            text = "NEW PERSONAL RECORD · GHOST REPLAY SAVED",
                            style = MaterialTheme.typography.labelLarge,
                            color = SectorGreen,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Key Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ResultMetricBox("TOTAL TIME", formatTime(totalTime), Modifier.weight(1f))
                    ResultMetricBox("TOP SPEED", "${t.topSpeedKmh.toInt()} KM/H", Modifier.weight(1f))
                    ResultMetricBox("PENALTIES", "+${"%.1f".format(t.penaltyTimeSec)}s", Modifier.weight(1f))
                }

                // Standings for Road Race
                if (t.mode == GameMode.ROAD_RACE && t.standings.isNotEmpty()) {
                    Text("RACE CLASSIFICATION", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        t.standings.forEach { row ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (row.isPlayer) ApexOrange.copy(alpha = 0.22f) else CarbonSurfaceElevated,
                                border = BorderStroke(1.dp, if (row.isPlayer) ApexOrange else CarbonOutline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "P${row.position}",
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = if (row.position == 1) ShiftAmber else TitaniumWhite,
                                            modifier = Modifier.width(34.dp)
                                        )
                                        Column {
                                            Text(row.driverName, style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                                            Text(row.vehicleName, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                        }
                                    }
                                    Text(
                                        text = if (row.position == 1) formatTime(row.finishTimeSec)
                                        else "+${"%.2f".format(row.gapSec)}s",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        color = if (row.isPlayer) ApexOrange else TelemetryCyan
                                    )
                                }
                            }
                        }
                    }
                }

                // Sector splits for Time Trial
                if (t.sectorSplits.isNotEmpty()) {
                    Text(
                        "${t.sectorSplits.size}-SECTOR TIMING SPLITS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        t.sectorSplits.forEach { split ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(CarbonSurfaceElevated, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("S${split.sectorIndex + 1} · ${split.stageName}", style = MaterialTheme.typography.bodyMedium, color = TitaniumWhite)
                                Text(formatTime(split.splitTimeSec), fontFamily = MonoFontFamily, fontSize = 13.sp, color = TelemetryCyan)
                            }
                        }
                    }
                }

                if (onChangeStage != null) {
                    OutlinedButton(
                        onClick = onChangeStage,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("results_change_stage_button")
                    ) {
                        Text(
                            text = "SELECT ANOTHER STAGE",
                            style = MaterialTheme.typography.labelLarge,
                            color = TelemetryCyan
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackToMenu,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("results_menu_button")
                    ) {
                        Text(stringResource(R.string.action_exit_menu), style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                    }
                    Button(
                        onClick = onRestart,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ApexOrange),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("results_restart_button")
                    ) {
                        Text("RACE AGAIN", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonSurfaceElevated,
        border = BorderStroke(1.dp, CarbonOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TitaniumWhite)
        }
    }
}

@Composable
private fun <T> SettingChipGroup(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { item ->
                val isSel = item == selected
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSel) ApexOrange.copy(alpha = 0.24f) else CarbonSurfaceElevated,
                    border = BorderStroke(1.dp, if (isSel) ApexOrange else CarbonOutline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelect(item) }
                ) {
                    Text(
                        text = labelOf(item),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSel) TitaniumWhite else SlateSilver,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = TitaniumWhite,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = TitaniumWhite,
                checkedTrackColor = ApexOrange
            )
        )
    }
}
