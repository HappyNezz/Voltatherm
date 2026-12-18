package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ThermalSemanticColors(
    val cool: Color,
    val optimal: Color,
    val warm: Color,
    val hot: Color,
    val critical: Color,
    val cardBorder: Color,
    val monoAccent: Color,
)

private val DarkThermalColors = ThermalSemanticColors(
    cool = CyanPulse,
    optimal = EmeraldSafe,
    warm = AmberWarm,
    hot = CoralHot,
    critical = CrimsonCritical,
    cardBorder = ObsidianOutline,
    monoAccent = CyanPulse,
)

private val LightThermalColors = ThermalSemanticColors(
    cool = CyanDeep,
    optimal = EmeraldDeep,
    warm = AmberDeep,
    hot = CoralHot,
    critical = CrimsonDeep,
    cardBorder = FrostOutline,
    monoAccent = CyanDeep,
)

val LocalThermalColors = staticCompositionLocalOf { DarkThermalColors }

private val DarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = ObsidianBg,
    primaryContainer = Color(0xFF0E3A4A),
    onPrimaryContainer = Color(0xFFA5F3FC),
    secondary = EmeraldSafe,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF0B3B2E),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = AmberWarm,
    onTertiary = ObsidianBg,
    tertiaryContainer = Color(0xFF422C08),
    onTertiaryContainer = Color(0xFFFDE68A),
    error = CrimsonCritical,
    onError = Color.White,
    errorContainer = Color(0xFF4C111B),
    onErrorContainer = Color(0xFFFECDD3),
    background = ObsidianBg,
    onBackground = InkLight,
    surface = ObsidianSurface,
    onSurface = InkLight,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkLightMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
)

private val LightColorScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = EmeraldDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = AmberDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF92400E),
    error = CrimsonDeep,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    background = FrostBg,
    onBackground = InkDark,
    surface = FrostSurface,
    onSurface = InkDark,
    surfaceVariant = FrostSurfaceHigh,
    onSurfaceVariant = InkDarkMuted,
    surfaceContainerLowest = FrostSurface,
    surfaceContainerLow = FrostSurface,
    surfaceContainer = FrostSurfaceHigh,
    surfaceContainerHigh = FrostSurfaceHighest,
    outline = FrostOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

val VoltThermShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VoltThermTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val thermalColors = if (darkTheme) DarkThermalColors else LightThermalColors

    CompositionLocalProvider(LocalThermalColors provides thermalColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoltThermTypography,
            shapes = VoltThermShapes,
            content = content,
        )
    }
}
