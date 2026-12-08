package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AuroraDarkColorScheme = darkColorScheme(
    primary = AuroraCyan,
    onPrimary = VoidObsidian,
    primaryContainer = GlassSurfaceHigh,
    onPrimaryContainer = AuroraCyanSoft,
    secondary = AuroraTeal,
    onSecondary = VoidObsidian,
    secondaryContainer = GlassSurface,
    onSecondaryContainer = InkPrimary,
    tertiary = AuroraIndigo,
    onTertiary = InkPrimary,
    background = VoidObsidian,
    onBackground = InkPrimary,
    surface = DeepSpaceSurface,
    onSurface = InkPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = InkSecondary,
    outline = GlassBorderLight,
    outlineVariant = GlassBorderSubtle,
    error = HeadshotCrimson,
    onError = InkPrimary
)

val AuroraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DragSenseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AuroraDarkColorScheme,
        typography = DragSenseTypography,
        shapes = AuroraShapes,
        content = content
    )
}
