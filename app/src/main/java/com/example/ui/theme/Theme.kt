package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = StudioObsidian,
    primaryContainer = StudioCyanContainer,
    onPrimaryContainer = StudioCyanBright,
    secondary = StudioEmerald,
    onSecondary = StudioObsidian,
    secondaryContainer = StudioEmeraldContainer,
    onSecondaryContainer = StudioEmeraldBright,
    tertiary = StudioIndigoBright,
    onTertiary = Color.White,
    tertiaryContainer = StudioIndigoContainer,
    onTertiaryContainer = StudioIndigoBright,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioCard,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioCard,
    surfaceContainerHigh = StudioCardElevated,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorderBright,
    outlineVariant = StudioBorder,
    error = StudioRose,
    onError = Color.White,
    errorContainer = StudioRoseContainer,
    onErrorContainer = StudioRose
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZhernusTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = StudioDarkColorScheme,
            typography = AppTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
