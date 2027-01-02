package com.commandcenter.nativeapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF04121A),
    secondary = Color(0xFFB388FF),
    background = Color(0xFF08090B),
    onBackground = Color(0xFFEDEFF5),
    surface = Color(0xFF12141A),
    onSurface = Color(0xFFEDEFF5),
    surfaceVariant = Color(0xFF1A1D25),
    onSurfaceVariant = Color(0xFFB9C0CE),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E99),
    secondary = Color(0xFF6A3FD1),
)

@Composable
fun CommandCenterTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
