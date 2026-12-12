package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = LuminaDarkPrimary,
    onPrimary = LuminaDarkOnPrimary,
    primaryContainer = LuminaDarkPrimaryContainer,
    onPrimaryContainer = LuminaDarkOnPrimaryContainer,
    secondary = LuminaDarkSecondary,
    onSecondary = LuminaDarkOnSecondary,
    secondaryContainer = LuminaDarkSecondaryContainer,
    onSecondaryContainer = LuminaDarkOnSecondaryContainer,
    tertiary = LuminaDarkTertiary,
    background = LuminaDarkBackground,
    onBackground = LuminaDarkOnSurface,
    surface = LuminaDarkSurface,
    onSurface = LuminaDarkOnSurface,
    surfaceVariant = LuminaDarkSurfaceVariant,
    onSurfaceVariant = LuminaDarkOnSurfaceVariant,
    outline = LuminaDarkOutline,
    outlineVariant = LuminaDarkOutline,
    error = LuminaError
)

private val LightColorScheme = lightColorScheme(
    primary = LuminaLightPrimary,
    onPrimary = LuminaLightOnPrimary,
    primaryContainer = LuminaLightPrimaryContainer,
    onPrimaryContainer = LuminaLightOnPrimaryContainer,
    secondary = LuminaLightSecondary,
    onSecondary = LuminaLightOnSecondary,
    secondaryContainer = LuminaLightSecondaryContainer,
    onSecondaryContainer = LuminaLightOnSecondaryContainer,
    tertiary = LuminaLightTertiary,
    background = LuminaLightBackground,
    onBackground = LuminaLightOnSurface,
    surface = LuminaLightSurface,
    onSurface = LuminaLightOnSurface,
    surfaceVariant = LuminaLightSurfaceVariant,
    onSurfaceVariant = LuminaLightOnSurfaceVariant,
    outline = LuminaLightOutline,
    outlineVariant = LuminaLightOutline,
    error = LuminaError
)

val LuminaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LuminaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = LuminaTypography,
        shapes = LuminaShapes,
        content = content
    )
}
