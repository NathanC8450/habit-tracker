package com.nathancameron.habit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Bright and game-like: violet primary, hot coral for streaks and XP, mint for "done".
val Violet = Color(0xFF6C4DF6)
val Coral = Color(0xFFFF6B5A)
val Mint = Color(0xFF1DD3A7)
val Sun = Color(0xFFFFC53D)

private val Light = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    secondary = Coral,
    onSecondary = Color.White,
    tertiary = Mint,
    onTertiary = Color(0xFF00382B),
    background = Color(0xFFF7F5FF),
    surface = Color.White,
    surfaceVariant = Color(0xFFECE8FF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9D86FF),
    secondary = Coral,
    tertiary = Mint,
    background = Color(0xFF14111F),
    surface = Color(0xFF1E1A2E),
    surfaceVariant = Color(0xFF2A2442),
)

@Composable
fun HabitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
