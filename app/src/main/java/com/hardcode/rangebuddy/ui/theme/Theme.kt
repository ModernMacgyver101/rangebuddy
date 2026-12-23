package com.hardcode.rangebuddy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TacticalDarkColorScheme = darkColorScheme(
    primary = TacticalAmber,
    onPrimary = Color(0xFF1C1100),
    primaryContainer = TacticalAmberDark,
    onPrimaryContainer = TacticalAmberLight,

    secondary = BallisticCyan,
    onSecondary = Color(0xFF001E2E),
    secondaryContainer = BallisticCyanDark,
    onSecondaryContainer = BallisticCyanLight,

    tertiary = RangeEmerald,
    onTertiary = Color(0xFF00210D),
    tertiaryContainer = RangeEmeraldDark,
    onTertiaryContainer = RangeEmeraldLight,

    error = SightCrimson,
    onError = Color.White,
    errorContainer = SightCrimsonDark,
    onErrorContainer = SightCrimsonLight,

    background = ObsidianBackground,
    onBackground = CrispOffWhite,
    surface = GunmetalSurface,
    onSurface = CrispOffWhite,
    surfaceVariant = GunmetalElevated,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = GunmetalSurface,
    surfaceContainer = GunmetalElevated,
    surfaceContainerHigh = GunmetalHigh,
    surfaceContainerHighest = Color(0xFF2A3646),
    outline = AnodizedBorder,
    outlineVariant = Color(0xFF232E3D)
)

private val DaylightColorScheme = lightColorScheme(
    primary = BronzePrimary,
    onPrimary = Color.White,
    primaryContainer = BronzeContainer,
    onPrimaryContainer = BronzeOnContainer,

    secondary = CobaltSecondary,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = CobaltOnContainer,

    tertiary = ForestTertiary,
    onTertiary = Color.White,
    tertiaryContainer = ForestContainer,
    onTertiaryContainer = ForestOnContainer,

    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer,

    background = DaylightBackground,
    onBackground = DeepCharcoal,
    surface = DaylightSurface,
    onSurface = DeepCharcoal,
    surfaceVariant = DaylightElevated,
    onSurfaceVariant = DaylightMuted,
    surfaceContainerLowest = DaylightSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = DaylightElevated,
    surfaceContainerHigh = DaylightHigh,
    surfaceContainerHighest = Color(0xFFD5E0EC),
    outline = DaylightBorder,
    outlineVariant = Color(0xFFE2E8F0)
)

@Composable
fun RangebuddyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TacticalDarkColorScheme else DaylightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
