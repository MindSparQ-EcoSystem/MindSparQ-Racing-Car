package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.carStageRecordKey
import com.example.data.stageRecordKey
import com.example.model.GameCatalog
import com.example.model.RouteStage
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.CarbonObsidian
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SectorGreen
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TitaniumWhite
import com.example.world.MountainRoute

/**
 * Dedicated Time Trial Stage Selection Screen.
 * Lets players pick any of the 6 stages (4 km each) along the 24 km alpine-to-coast route
 * OR the Full 24 km Endurance Time Trial, while the live 3D camera previews the highlighted stage!
 */
@Composable
fun StageSelectionScreen(
    state: RacingUiState,
    onSelectTimeTrialStage: (Int?) -> Unit,
    onSelectVehicle: (String) -> Unit,
    onLaunchTimeTrial: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val selectedStageIdx = state.selectedTimeTrialStage
    val selectedVehicle = GameCatalog.vehicleById(state.selectedVehicleId)
    val activeCarRecordKey = carStageRecordKey(selectedStageIdx, selectedVehicle.id)
    val activeOverallRecordKey = stageRecordKey(selectedStageIdx)
    val activeBestTime = state.bestTimeRecords[activeCarRecordKey] ?: state.bestTimeRecords[activeOverallRecordKey]
    val activeHasGhost = !state.savedGhosts[activeCarRecordKey].isNullOrEmpty() ||
        !state.savedGhosts[activeOverallRecordKey].isNullOrEmpty()

    val fullRouteProfile = remember {
        MountainRoute.extractStageProfile(0f, MountainRoute.TOTAL_LENGTH_M, points = 44)
    }
    val stageProfiles = remember {
        GameCatalog.stages.map { st ->
            MountainRoute.extractStageProfile(st.startKm * 1000f, st.endKm * 1000f, points = 32)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        CarbonObsidian.copy(alpha = 0.84f),
                        CarbonObsidian.copy(alpha = 0.40f),
                        CarbonObsidian.copy(alpha = 0.90f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = CarbonSurface.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, CarbonOutline)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("stage_select_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = TitaniumWhite
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "TIME TRIAL · SELECT STAGE",
                            style = MaterialTheme.typography.titleLarge,
                            color = TitaniumWhite
                        )
                        Text(
                            text = "CHOOSE ANY 4 KM STAGE OR THE FULL 24 KM ROUTE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryCyan
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonSurface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, CarbonOutline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = ApexOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = GameCatalog.vehicleById(state.selectedVehicleId).name.replace("MindSparQ ", ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = TitaniumWhite
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Per-Car Time Trial Selector Bar (switch cars to compare per-car stage records!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GameCatalog.vehicles.forEach { car ->
                    val selectedCar = car.id == state.selectedVehicleId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedCar) ApexOrange.copy(alpha = 0.24f) else CarbonSurface.copy(alpha = 0.80f),
                        border = BorderStroke(if (selectedCar) 1.5.dp else 1.dp, if (selectedCar) ApexOrange else CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectVehicle(car.id) }
                            .testTag("stage_car_tab_${car.id}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = car.name.replace("MindSparQ ", ""),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectedCar) TitaniumWhite else SlateSilver
                            )
                            Text(
                                text = "${car.drivetrain} · ${car.horsepower} HP",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = if (selectedCar) ApexOrange else SlateSilver.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable Stage List (Full 24 km + All 6 Alpine-to-Coast Stages)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                item(key = "full_24km") {
                    val isSelected = selectedStageIdx == null
                    val carKey = carStageRecordKey(null, selectedVehicle.id)
                    val overallKey = stageRecordKey(null)
                    val carBest = state.bestTimeRecords[carKey]
                    val overallBest = state.bestTimeRecords[overallKey]
                    val hasGhost = !state.savedGhosts[carKey].isNullOrEmpty() || !state.savedGhosts[overallKey].isNullOrEmpty()
                    StageSelectCard(
                        code = "FULL ROUTE",
                        title = "Alpine-to-Coast Complete",
                        kmRange = "0–24 KM",
                        description = "All 6 connected mountain regions continuously from Alpine Lake to the Sunset Coast Lighthouse.",
                        accentColor = ApexOrange,
                        profile = fullRouteProfile,
                        carBestTimeSec = carBest,
                        overallBestTimeSec = overallBest,
                        carShortName = selectedVehicle.name.replace("MindSparQ ", ""),
                        hasGhost = hasGhost,
                        selected = isSelected,
                        testTag = "stage_select_full_route",
                        onClick = { onSelectTimeTrialStage(null) }
                    )
                }

                items(GameCatalog.stages, key = { it.index }) { stage ->
                    val isSelected = selectedStageIdx == stage.index
                    val carKey = carStageRecordKey(stage.index, selectedVehicle.id)
                    val overallKey = stageRecordKey(stage.index)
                    val carBest = state.bestTimeRecords[carKey]
                    val overallBest = state.bestTimeRecords[overallKey]
                    val hasGhost = !state.savedGhosts[carKey].isNullOrEmpty() || !state.savedGhosts[overallKey].isNullOrEmpty()
                    StageSelectCard(
                        code = stage.code,
                        title = stage.name,
                        kmRange = "${stage.startKm.toInt()}–${stage.endKm.toInt()} KM · 4 KM",
                        description = stage.description,
                        accentColor = stage.accentColor,
                        profile = stageProfiles[stage.index],
                        carBestTimeSec = carBest,
                        overallBestTimeSec = overallBest,
                        carShortName = selectedVehicle.name.replace("MindSparQ ", ""),
                        hasGhost = hasGhost,
                        selected = isSelected,
                        testTag = "stage_select_card_${stage.index}",
                        onClick = { onSelectTimeTrialStage(stage.index) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom Launch Bar showing selected stage summary + Start Time Trial button
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CarbonSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.2.dp, ApexOrange.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedStageIdx == null) {
                                "FULL 24 KM ROUTE"
                            } else {
                                val st = GameCatalog.stages[selectedStageIdx]
                                "${st.code} · ${st.name.uppercase()}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TitaniumWhite
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (activeBestTime != null) {
                                "BEST ${formatTime(activeBestTime)}" + if (activeHasGhost) " · GHOST ACTIVE" else ""
                            } else {
                                "NO RECORD YET · SET YOUR BENCHMARK GHOST"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeBestTime != null) ShiftAmber else SlateSilver
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = onLaunchTimeTrial,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApexOrange,
                            contentColor = TitaniumWhite
                        ),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("launch_time_trial_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "START RUN",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageSelectCard(
    code: String,
    title: String,
    kmRange: String,
    description: String,
    accentColor: Color,
    profile: MountainRoute.StageProfileSummary,
    carBestTimeSec: Float?,
    overallBestTimeSec: Float?,
    carShortName: String,
    hasGhost: Boolean,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = if (selected) accentColor.copy(alpha = 0.20f) else CarbonSurface.copy(alpha = 0.86f),
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accentColor else CarbonOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(accentColor, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$code · $kmRange",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite
                    )
                }

                // Per-Car Best Time & Overall Stage Record badge
                Column(horizontalAlignment = Alignment.End) {
                    val displayTime = carBestTimeSec ?: overallBestTimeSec
                    if (displayTime != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = "Personal Best",
                                tint = ShiftAmber,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = formatTime(displayTime),
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = ShiftAmber
                            )
                        }
                        Text(
                            text = if (carBestTimeSec != null) "$carShortName PB" else "OVERALL PB",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = SlateSilver
                        )
                    } else {
                        Text(
                            text = "--:--.--",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = SlateSilver
                        )
                    }
                    if (hasGhost) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = TelemetryCyan.copy(alpha = 0.2f),
                            modifier = Modifier.padding(top = 3.dp)
                        ) {
                            Text(
                                text = "GHOST READY",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = TelemetryCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateSilver
            )

            // Live Elevation Sparkline & Terrain Metadata Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ElevationSparkline(
                    points = profile.elevationNormalized,
                    accent = accentColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Landscape,
                            contentDescription = null,
                            tint = SlateSilver,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${profile.minAltitudeM}m – ${profile.maxAltitudeM}m",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = TitaniumWhite
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Route,
                            contentDescription = null,
                            tint = SlateSilver,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${profile.sharpCornerCount} APEX",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = SlateSilver
                        )
                        if (profile.hasTunnels) {
                            Text(
                                text = "TUNNEL",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = ShiftAmber
                            )
                        }
                        if (profile.hasBridges) {
                            Text(
                                text = "BRIDGE",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = SectorGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ElevationSparkline(
    points: List<Float>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CarbonSurfaceElevated.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, CarbonOutline.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
            if (points.size < 2) return@Canvas
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1)

            val linePath = Path()
            val fillPath = Path()
            points.forEachIndexed { i, norm ->
                val x = i * stepX
                val y = h * (1f - norm)
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.02f))
                )
            )
            drawPath(
                path = linePath,
                color = accent,
                style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Start & finish endpoint dots
            drawCircle(color = TitaniumWhite, radius = 3f, center = Offset(0f, h * (1f - points.first())))
            drawCircle(color = accent, radius = 3.5f, center = Offset(w, h * (1f - points.last())))
        }
    }
}
