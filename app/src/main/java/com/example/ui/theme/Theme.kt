package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorOutlineSubtle = androidx.compose.ui.graphics.Color(0xFF182030)

private val KinetiCodeColorScheme = darkColorScheme(
    primary = SyntaxBlue,
    onPrimary = OledBlack,
    primaryContainer = SurfaceCardHigh,
    onPrimaryContainer = SyntaxBlue,
    secondary = SyntaxViolet,
    onSecondary = OledBlack,
    secondaryContainer = SurfaceCardHigh,
    onSecondaryContainer = SyntaxViolet,
    tertiary = SyntaxGold,
    onTertiary = OledBlack,
    tertiaryContainer = SurfaceCardHigh,
    onTertiaryContainer = SyntaxGold,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = SurfaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = SurfaceObsidian,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceCard,
    surfaceContainerHighest = SurfaceCardHigh,
    outline = BorderHairline,
    outlineVariant = ColorOutlineSubtle,
    error = SyntaxCrimson,
    onError = OledBlack
)

private val KinetiCodeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun KinetiCodeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = KinetiCodeColorScheme,
        typography = AppTypography,
        shapes = KinetiCodeShapes,
        content = content
    )
}
