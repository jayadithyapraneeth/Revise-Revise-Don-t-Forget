package com.reviserevise.enhanced.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E4E79),
    onPrimary = Color.White,
    secondary = Color(0xFF2B6E63),
    background = Color(0xFFF6F7F9),
    surface = Color.White,
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AC5F4),
    onPrimary = Color(0xFF0A2A43),
    secondary = Color(0xFF8CD3C5),
    background = Color(0xFF11151C),
    surface = Color(0xFF181E27),
    error = Color(0xFFF2B8B5)
)

@Composable
fun ReviseReviseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
