package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.GameCatalog
import com.example.model.TuningConfig
import com.example.model.VehicleCustomization
import com.example.model.withTuning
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

private enum class GarageTab(val label: String, val icon: ImageVector) {
    VEHICLES("CARS", Icons.Filled.DirectionsCar),
    STYLE("STYLE", Icons.Filled.Palette),
    TUNING("TUNING", Icons.Filled.Build)
}

@Composable
fun GarageScreen(
    state: RacingUiState,
    onSelectVehicle: (String) -> Unit,
    onSelectPaint: (String) -> Unit,
    onSelectRim: (String) -> Unit,
    onToggleRacingStripe: (Boolean) -> Unit,
    onUpdateTuning: ((TuningConfig) -> TuningConfig) -> Unit,
    onResetTuning: () -> Unit,
    onOrbit: (Float, Float) -> Unit,
    onBack: () -> Unit,
    onStartDriving: () -> Unit
) {
    BackHandler(onBack = onBack)

    var activeTab by remember { mutableStateOf(GarageTab.VEHICLES) }

    val baseVehicle = GameCatalog.vehicleById(state.selectedVehicleId)
    val cust = state.customizations[baseVehicle.id]
        ?: VehicleCustomization(baseVehicle.defaultPaintId, baseVehicle.defaultRimId)
    val tunedVehicle = remember(baseVehicle, cust.tuning) {
        baseVehicle.withTuning(cust.tuning)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onOrbit(-dragAmount.x * 0.42f, dragAmount.y * 0.22f)
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top atmospheric vignette
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(CarbonObsidian.copy(alpha = 0.82f), Color.Transparent)
                    )
                )
        )

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = CarbonSurface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, CarbonOutline)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("garage_back_button")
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
                        text = stringResource(R.string.label_garage_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.RotateRight,
                            contentDescription = null,
                            tint = TelemetryCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "DRAG TO ORBIT · ${tunedVehicle.horsepower} HP · ${tunedVehicle.massKg.toInt()} KG",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver
                        )
                    }
                }
            }

            Button(
                onClick = onStartDriving,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ApexOrange),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("garage_drive_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("DRIVE", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Bottom Interactive Showroom Panel (Cars · Style · Tuning)
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = CarbonSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, CarbonOutline),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Active Car Title + 3 Customization Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = baseVehicle.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TitaniumWhite
                        )
                        val hpGain = tunedVehicle.horsepower - baseVehicle.horsepower
                        val kgSaved = (baseVehicle.massKg - tunedVehicle.massKg).toInt()
                        Text(
                            text = buildString {
                                append("${tunedVehicle.horsepower} HP")
                                if (hpGain > 0) append(" (+$hpGain)")
                                append(" · ${tunedVehicle.massKg.toInt()} KG")
                                if (kgSaved > 0) append(" (-${kgSaved}kg)")
                                append(" · ${baseVehicle.drivetrain}")
                            },
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = if (hpGain > 0 || kgSaved > 0) SectorGreen else SlateSilver
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageTab.entries.forEach { tab ->
                            val isSel = activeTab == tab
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) ApexOrange else CarbonSurfaceElevated,
                                border = BorderStroke(1.dp, if (isSel) ApexOrange else CarbonOutline),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { activeTab = tab }
                                    .testTag("garage_tab_${tab.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = TitaniumWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TitaniumWhite
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Telemetry Performance Bars (always visible so tuning & car swaps show instant feedback)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        TunedStatBar("TOP SPEED", baseVehicle.statSpeed, tunedVehicle.statSpeed, ApexOrange)
                        TunedStatBar("ACCELERATION", baseVehicle.statAccel, tunedVehicle.statAccel, ShiftAmber)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        TunedStatBar("HANDLING", baseVehicle.statHandling, tunedVehicle.statHandling, TelemetryCyan)
                        TunedStatBar("BRAKING", baseVehicle.statBraking, tunedVehicle.statBraking, SectorGreen)
                    }
                }

                // Tab Content Area
                when (activeTab) {
                    GarageTab.VEHICLES -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GameCatalog.vehicles.forEach { car ->
                                val selected = car.id == baseVehicle.id
                                val carCust = state.customizations[car.id]
                                val upgradeCount = carCust?.tuning?.totalUpgradesInstalled ?: 0
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) ApexOrange.copy(alpha = 0.22f) else CarbonSurfaceElevated,
                                    border = BorderStroke(
                                        if (selected) 1.6.dp else 1.dp,
                                        if (selected) ApexOrange else CarbonOutline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectVehicle(car.id) }
                                        .testTag("garage_car_${car.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = car.name.replace("MindSparQ ", ""),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TitaniumWhite,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${car.handlingTier} · ${car.drivetrain}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) ApexOrange else SlateSilver,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (upgradeCount > 0) "TUNED (+$upgradeCount)" else "STOCK SPEC",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 9.sp,
                                            color = if (upgradeCount > 0) SectorGreen else SlateSilver
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = baseVehicle.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateSilver
                        )
                    }

                    GarageTab.STYLE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Paint Finishes
                            Column {
                                Text(
                                    text = "BODY PAINT · ${GameCatalog.paintById(cust.paintId).name.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateSilver
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GameCatalog.paintFinishes.forEach { paint ->
                                        val isSel = cust.paintId == paint.id
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(paint.color, CircleShape)
                                                .clickable { onSelectPaint(paint.id) }
                                                .testTag("paint_swatch_${paint.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSel) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = paint.name,
                                                    tint = if (paint.id == "glacier_pearl") CarbonObsidian else TitaniumWhite,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Rim Finishes + Racing Stripes Livery Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ALLOY RIMS · ${GameCatalog.rimById(cust.rimId).name.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateSilver
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GameCatalog.rimFinishes.forEach { rim ->
                                            val isSel = cust.rimId == rim.id
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(rim.color, CircleShape)
                                                    .clickable { onSelectRim(rim.id) }
                                                    .testTag("rim_swatch_${rim.id}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSel) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = rim.name,
                                                        tint = if (rim.id == "matte_obsidian") TitaniumWhite else CarbonObsidian,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CarbonSurfaceElevated,
                                    border = BorderStroke(1.dp, if (cust.racingStripe) ApexOrange else CarbonOutline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("RACING STRIPES", style = MaterialTheme.typography.labelSmall, color = TitaniumWhite)
                                            Text("Twin Motorsport Livery", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Switch(
                                            checked = cust.racingStripe,
                                            onCheckedChange = onToggleRacingStripe,
                                            modifier = Modifier.testTag("garage_stripe_toggle"),
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = TitaniumWhite,
                                                checkedTrackColor = ApexOrange
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    GarageTab.TUNING -> {
                        val tuning = cust.tuning
                        Column(
                            modifier = Modifier
                                .heightIn(max = 225.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TuningTierRow(
                                title = "ENGINE & ECU",
                                tiers = listOf("Stock", "Stage 1", "Stage 2", "Race ECU"),
                                selectedIndex = tuning.engineStage,
                                accent = ApexOrange,
                                tagPrefix = "tune_engine",
                                onSelect = { idx -> onUpdateTuning { it.copy(engineStage = idx) } }
                            )
                            TuningTierRow(
                                title = "AERO & CARBON WEIGHT (STAGE 2+ ADDS GT WING)",
                                tiers = listOf("Stock", "Carbon Trim", "Track Aero", "Full Carbon"),
                                selectedIndex = tuning.aeroStage,
                                accent = TelemetryCyan,
                                tagPrefix = "tune_aero",
                                onSelect = { idx -> onUpdateTuning { it.copy(aeroStage = idx) } }
                            )
                            TuningTierRow(
                                title = "TIRE COMPOUND",
                                tiers = listOf("Street Sport", "Semi-Slick", "Track Slick"),
                                selectedIndex = tuning.tireStage,
                                accent = ShiftAmber,
                                tagPrefix = "tune_tire",
                                onSelect = { idx -> onUpdateTuning { it.copy(tireStage = idx) } }
                            )
                            TuningTierRow(
                                title = "BRAKES & SUSPENSION",
                                tiers = listOf("Stock", "Ceramic", "Coilovers"),
                                selectedIndex = tuning.brakeSuspStage,
                                accent = SectorGreen,
                                tagPrefix = "tune_brake",
                                onSelect = { idx -> onUpdateTuning { it.copy(brakeSuspStage = idx) } }
                            )

                            // Gearbox Final Drive Slider
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("GEARBOX FINAL DRIVE", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                                    Text(
                                        text = when {
                                            tuning.finalDriveScale < 0.96f -> "TALL · TOP SPEED (${"%.2f".format(tuning.finalDriveScale)}x)"
                                            tuning.finalDriveScale > 1.04f -> "SHORT · ACCEL (${"%.2f".format(tuning.finalDriveScale)}x)"
                                            else -> "BALANCED (${"%.2f".format(tuning.finalDriveScale)}x)"
                                        },
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = TitaniumWhite
                                    )
                                }
                                Slider(
                                    value = tuning.finalDriveScale,
                                    onValueChange = { v -> onUpdateTuning { it.copy(finalDriveScale = v) } },
                                    valueRange = 0.88f..1.14f,
                                    modifier = Modifier.testTag("tune_final_drive_slider"),
                                    colors = SliderDefaults.colors(
                                        thumbColor = ApexOrange,
                                        activeTrackColor = ApexOrange
                                    )
                                )
                            }

                            if (tuning.totalUpgradesInstalled > 0 || kotlin.math.abs(tuning.finalDriveScale - 1.0f) > 0.01f) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = onResetTuning,
                                        modifier = Modifier.testTag("tune_reset_button")
                                    ) {
                                        Icon(Icons.Filled.RestartAlt, null, tint = SlateSilver, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("RESET TO STOCK", style = MaterialTheme.typography.labelMedium, color = SlateSilver)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TuningTierRow(
    title: String,
    tiers: List<String>,
    selectedIndex: Int,
    accent: Color,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tiers.forEachIndexed { idx, label ->
                val isSel = idx == selectedIndex
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) accent.copy(alpha = 0.25f) else CarbonSurfaceElevated,
                    border = BorderStroke(if (isSel) 1.4.dp else 1.dp, if (isSel) accent else CarbonOutline),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(idx) }
                        .testTag("${tagPrefix}_$idx")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSel) TitaniumWhite else SlateSilver,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TunedStatBar(label: String, baseValue: Float, tunedValue: Float, accent: Color) {
    val animBase by animateFloatAsState(baseValue.coerceIn(0f, 1f), tween(240), label = "${label}_base")
    val animTuned by animateFloatAsState(tunedValue.coerceIn(0f, 1f), tween(240), label = "${label}_tuned")
    val gainPct = ((tunedValue - baseValue) * 100f).toInt()

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            Text(
                text = buildString {
                    append("${(animTuned * 100).toInt()}")
                    if (gainPct > 0) append(" (+$gainPct)")
                    else if (gainPct < 0) append(" ($gainPct)")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (gainPct > 0) SectorGreen else TitaniumWhite
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(CarbonSurfaceElevated)
        ) {
            // Tuned boost layer (bright green/white glow underneath base bar when upgraded)
            if (animTuned > animBase) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animTuned)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(SectorGreen)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(minOf(animBase, animTuned))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent)
            )
        }
    }
}
