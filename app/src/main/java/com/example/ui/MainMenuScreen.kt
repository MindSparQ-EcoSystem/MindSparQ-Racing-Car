package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.stageRecordKey
import com.example.model.GameCatalog
import com.example.model.GameMode
import com.example.model.withTuning
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.CarbonObsidian
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TitaniumWhite

@Composable
fun MainMenuScreen(
    state: RacingUiState,
    onSelectMode: (GameMode) -> Unit,
    onSelectStartStage: (Int) -> Unit,
    onStartDriving: () -> Unit,
    onOpenStageSelection: () -> Unit,
    onOpenGarage: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleWeather: () -> Unit,
    onCycleTimeOfDay: () -> Unit
) {
    val baseVehicle = GameCatalog.vehicleById(state.selectedVehicleId)
    val activeCust = state.customizations[baseVehicle.id]
    val activeVehicle = if (activeCust != null) baseVehicle.withTuning(activeCust.tuning) else baseVehicle
    val activePaint = GameCatalog.paintById(activeCust?.paintId ?: baseVehicle.defaultPaintId)
    val ttRecordKey = stageRecordKey(state.selectedTimeTrialStage)
    val activeBestTime = state.bestTimeRecords[ttRecordKey]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        CarbonObsidian.copy(alpha = 0.78f),
                        CarbonObsidian.copy(alpha = 0.25f),
                        CarbonObsidian.copy(alpha = 0.88f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand Header + Quick Settings Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(width = 4.dp, height = 28.dp)
                                .background(ApexOrange, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.brand_title),
                                style = MaterialTheme.typography.headlineLarge,
                                color = TitaniumWhite
                            )
                            Text(
                                text = stringResource(R.string.brand_tagline),
                                style = MaterialTheme.typography.labelMedium,
                                color = ApexOrange
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = CarbonSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, CarbonOutline)
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("menu_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                            tint = TitaniumWhite
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Active Vehicle & Environment Quick Status Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickStatusPill(
                    icon = Icons.Filled.DirectionsCar,
                    label = activeVehicle.name,
                    sub = "${activeVehicle.horsepower} HP · ${activeVehicle.drivetrain}",
                    accent = activePaint.color,
                    testTag = "menu_car_pill",
                    onClick = onOpenGarage
                )
                QuickStatusPill(
                    icon = Icons.Filled.WbSunny,
                    label = state.settings.timeOfDay.displayName,
                    sub = "Tap to cycle",
                    accent = ShiftAmber,
                    testTag = "menu_time_pill",
                    onClick = onCycleTimeOfDay
                )
                QuickStatusPill(
                    icon = Icons.Filled.WaterDrop,
                    label = state.settings.weather.displayName,
                    sub = "Grip ${(state.settings.weather.gripMultiplier * 100).toInt()}%",
                    accent = TelemetryCyan,
                    testTag = "menu_weather_pill",
                    onClick = onCycleWeather
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = false))
            Spacer(modifier = Modifier.height(20.dp))

            // Game Mode Selector Panel
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "SELECT SESSION MODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = SlateSilver
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeCard(
                        mode = GameMode.FREE_DRIVE,
                        icon = Icons.Filled.Terrain,
                        selected = state.selectedMode == GameMode.FREE_DRIVE,
                        badge = "24 KM",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_free_drive_card"),
                        onClick = { onSelectMode(GameMode.FREE_DRIVE) }
                    )
                    ModeCard(
                        mode = GameMode.TIME_TRIAL,
                        icon = Icons.Filled.Timer,
                        selected = state.selectedMode == GameMode.TIME_TRIAL,
                        badge = activeBestTime?.let { formatTimeShort(it) } ?: "6 STAGES",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_time_trial_card"),
                        onClick = { onSelectMode(GameMode.TIME_TRIAL) }
                    )
                    ModeCard(
                        mode = GameMode.ROAD_RACE,
                        icon = Icons.Filled.Flag,
                        selected = state.selectedMode == GameMode.ROAD_RACE,
                        badge = "6 CARS",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_road_race_card"),
                        onClick = { onSelectMode(GameMode.ROAD_RACE) }
                    )
                }

                // Mode detail + Stage quick-jump selector (enabled for Free Drive, previewed for all modes)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonSurface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, CarbonOutline)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.selectedMode.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TitaniumWhite,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.selectedMode == GameMode.TIME_TRIAL && activeBestTime != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.EmojiEvents,
                                        contentDescription = "Best Record",
                                        tint = ShiftAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = formatTime(activeBestTime),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ShiftAmber
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = when (state.selectedMode) {
                                GameMode.FREE_DRIVE -> "STARTING REGION · 6 CONNECTED STAGES (TAP TO JUMP)"
                                GameMode.TIME_TRIAL -> "TIME TRIAL STAGES · TAP ANY STAGE OR OPEN FULL STAGE SELECTOR"
                                GameMode.ROAD_RACE -> "CONTINUOUS 24 KM ROUTE · ALL 6 REGIONS"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GameCatalog.stages.forEach { stage ->
                                val isSelected = when (state.selectedMode) {
                                    GameMode.FREE_DRIVE -> state.selectedStartStage == stage.index
                                    GameMode.TIME_TRIAL -> state.selectedTimeTrialStage == stage.index
                                    GameMode.ROAD_RACE -> false
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) stage.accentColor.copy(alpha = 0.22f)
                                    else CarbonSurfaceElevated.copy(alpha = 0.85f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) stage.accentColor else CarbonOutline
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = state.selectedMode != GameMode.ROAD_RACE) {
                                            if (state.selectedMode == GameMode.FREE_DRIVE) {
                                                onSelectStartStage(stage.index)
                                            } else if (state.selectedMode == GameMode.TIME_TRIAL) {
                                                onOpenStageSelection()
                                            }
                                        }
                                        .testTag("stage_chip_${stage.index}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "${stage.startKm.toInt()}–${stage.endKm.toInt()} KM",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = stage.accentColor
                                        )
                                        Text(
                                            text = stage.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TitaniumWhite,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Primary CTA Row: GARAGE + DRIVE / SELECT STAGE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenGarage,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, TelemetryCyan.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CarbonSurface.copy(alpha = 0.82f),
                            contentColor = TitaniumWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("open_garage_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = TelemetryCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_garage),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = {
                            if (state.selectedMode == GameMode.TIME_TRIAL) {
                                onOpenStageSelection()
                            } else {
                                onStartDriving()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApexOrange,
                            contentColor = TitaniumWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("drive_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.selectedMode == GameMode.TIME_TRIAL) {
                                "SELECT STAGE"
                            } else {
                                stringResource(R.string.action_drive)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStatusPill(
    icon: ImageVector,
    label: String,
    sub: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonSurface.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, CarbonOutline),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(accent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TitaniumWhite,
                    maxLines = 1
                )
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateSilver,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    mode: GameMode,
    icon: ImageVector,
    selected: Boolean,
    badge: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ApexOrange.copy(alpha = 0.22f) else CarbonSurface.copy(alpha = 0.84f),
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) ApexOrange else CarbonOutline),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.displayName,
                    tint = if (selected) ApexOrange else TelemetryCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = badge,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (selected) TitaniumWhite else SlateSilver
                )
            }
            Text(
                text = mode.displayName.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatTime(seconds: Float): String {
    val totalMs = (seconds.coerceAtLeast(0f) * 1000f).toLong()
    val mins = totalMs / 60000
    val secs = (totalMs % 60000) / 1000
    val hundredths = (totalMs % 1000) / 10
    return "%02d:%02d.%02d".format(mins, secs, hundredths)
}

fun formatTimeShort(seconds: Float): String {
    val totalSec = seconds.coerceAtLeast(0f).toInt()
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%d:%02d".format(mins, secs)
}
