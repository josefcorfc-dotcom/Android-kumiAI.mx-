package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KumiDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = OnGoldDark,
    primaryContainer = ChampagneGoldMuted,
    onPrimaryContainer = ChampagneGoldBright,
    secondary = ElectricCyan,
    onSecondary = OnCyanDark,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = EmeraldVerified,
    onTertiary = OnEmeraldDark,
    tertiaryContainer = EmeraldVerifiedContainer,
    onTertiaryContainer = EmeraldVerified,
    error = CrimsonAlert,
    onError = ObsidianCanvas,
    errorContainer = CrimsonAlertContainer,
    onErrorContainer = CrimsonAlert,
    background = ObsidianCanvas,
    onBackground = IvoryText,
    surface = ObsidianSurface,
    onSurface = IvoryText,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = SlateSecondaryText,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ColorMixHighDark,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle
)

private val ColorMixHighDark
    get() = androidx.compose.ui.graphics.Color(0xFF253552)

private val KumiLightColorScheme = lightColorScheme(
    primary = RefinedGoldLight,
    onPrimary = AlabasterSurface,
    primaryContainer = RefinedGoldContainer,
    onPrimaryContainer = RefinedGoldLight,
    secondary = DeepCyanLight,
    onSecondary = AlabasterSurface,
    secondaryContainer = DeepCyanContainer,
    onSecondaryContainer = DeepCyanLight,
    tertiary = DeepEmeraldLight,
    onTertiary = AlabasterSurface,
    tertiaryContainer = DeepEmeraldContainer,
    onTertiaryContainer = DeepEmeraldLight,
    error = DeepCrimsonLight,
    onError = AlabasterSurface,
    errorContainer = DeepCrimsonContainer,
    onErrorContainer = DeepCrimsonLight,
    background = AlabasterCanvas,
    onBackground = NavyPrimaryText,
    surface = AlabasterSurface,
    onSurface = NavyPrimaryText,
    surfaceVariant = AlabasterSurfaceContainer,
    onSurfaceVariant = SlateMutedLightText,
    surfaceContainerLowest = AlabasterSurface,
    surfaceContainerLow = AlabasterCanvas,
    surfaceContainer = AlabasterSurfaceContainer,
    surfaceContainerHigh = AlabasterSurfaceHigh,
    surfaceContainerHighest = AlabasterOutline,
    outline = AlabasterOutline,
    outlineVariant = AlabasterSurfaceHigh
)

val KumiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KumiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KumiDarkColorScheme else KumiLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = KumiTypography,
        shapes = KumiShapes,
        content = content
    )
}
