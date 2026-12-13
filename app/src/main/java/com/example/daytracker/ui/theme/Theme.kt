// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand colors (same palette as the app icon)
val Navy = Color(0xFF0A0F2C)
val NavySurface = Color(0xFF141A45)
val NavyVariant = Color(0xFF1D2558)
val Violet = Color(0xFF8B5CF6)
val Cyan = Color(0xFF22D3EE)
val Pink = Color(0xFFF472B6)

/** Gradient used on the hero card at the top of the home screen and in the editor preview. */
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF6D3FE0), Color(0xFF0E7490)))

private val DarkColors = darkColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    secondary = Cyan,
    onSecondary = Navy,
    tertiary = Pink,
    onTertiary = Navy,
    background = Navy,
    onBackground = Color(0xFFF5F7FF),
    surface = NavySurface,
    onSurface = Color(0xFFF5F7FF),
    surfaceVariant = NavyVariant,
    onSurfaceVariant = Color(0xFFB4BCE0),
    outline = Color(0xFF3A4380)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6D3FE0),
    onPrimary = Color.White,
    secondary = Color(0xFF0E8FA8),
    onSecondary = Color.White,
    tertiary = Color(0xFFD9468F),
    onTertiary = Color.White,
    background = Color(0xFFF5F6FF),
    onBackground = Color(0xFF12163A),
    surface = Color.White,
    onSurface = Color(0xFF12163A),
    surfaceVariant = Color(0xFFE8EAFB),
    onSurfaceVariant = Color(0xFF4B5280),
    outline = Color(0xFFB7BCE0)
)

@Composable
fun DayTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
