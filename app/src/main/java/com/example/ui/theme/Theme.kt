package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AtlasDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OceanAbyss,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = SolarAmber,
    onSecondary = OceanAbyss,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = ReefEmerald,
    onTertiary = OceanAbyss,
    background = OceanAbyss,
    onBackground = IceInk,
    surface = NavySurface,
    onSurface = IceInk,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = MistSlate,
    surfaceContainerLowest = OceanAbyss,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavyElevated,
    surfaceContainerHigh = NavyHigh,
    surfaceContainerHighest = NavyOutline,
    outline = NavyOutline,
    outlineVariant = NavyHigh,
    error = CoralSignal,
    onError = OceanAbyss,
)

val AtlasShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AtlasOpsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AtlasDarkColorScheme,
        typography = AtlasTypography,
        shapes = AtlasShapes,
        content = content,
    )
}
