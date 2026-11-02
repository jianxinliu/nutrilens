package com.nutrilens.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Teal700,
    onPrimary = Color.White,
    primaryContainer = Teal100,
    onPrimaryContainer = Teal700,
    secondary = Teal500,
    onSecondary = Color.White,
    background = BgColor,
    onBackground = OnSurf,
    surface = Surf,
    onSurface = OnSurf,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Muted,
    error = Bad
)

@Composable
fun NutriLensTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}
