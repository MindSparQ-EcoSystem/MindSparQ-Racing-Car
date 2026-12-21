package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val MotorsportDarkColorScheme = darkColorScheme(
    primary = ApexOrange,
    onPrimary = TitaniumWhite,
    primaryContainer = ApexOrangeContainer,
    onPrimaryContainer = ApexOrangeGlow,
    secondary = TelemetryCyan,
    onSecondary = CarbonObsidian,
    secondaryContainer = TelemetryCyanContainer,
    onSecondaryContainer = TelemetryCyan,
    tertiary = ShiftAmber,
    onTertiary = CarbonObsidian,
    background = CarbonObsidian,
    onBackground = TitaniumWhite,
    surface = CarbonSurface,
    onSurface = TitaniumWhite,
    surfaceVariant = CarbonSurfaceElevated,
    onSurfaceVariant = SlateSilver,
    surfaceContainerHigh = CarbonSurfaceBright,
    outline = CarbonOutline,
    error = ShiftRed,
    onError = TitaniumWhite
)

private val MotorsportShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun MindSparQRacingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MotorsportDarkColorScheme,
        typography = Typography,
        shapes = MotorsportShapes,
        content = content
    )
}
