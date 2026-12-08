package com.nathancameron.habit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Bright and game-like: violet primary, hot coral for streaks and XP, mint for "done", sun for coins.
// These bright versions are for FILLS (backgrounds, confetti, chart bars). For TEXT use [Accent],
// which swaps in darker shades on light backgrounds so contrast meets WCAG AA (4.5:1).
val Violet = Color(0xFF5B3BE8)
val Coral = Color(0xFFFF6B5A)
val Mint = Color(0xFF1DD3A7)
val Sun = Color(0xFFFFC53D)

/** Text-safe accent colours: dark shades on light theme, bright ones on dark theme. All ≥ 5:1. */
object Accent {
    val mint: Color @Composable get() = if (isSystemInDarkTheme()) Mint else Color(0xFF00755C)
    val sun: Color @Composable get() = if (isSystemInDarkTheme()) Sun else Color(0xFF8A5A00)
    val coral: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF8577) else Color(0xFFC0392B)
    val violet: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFA893FF) else Violet
}

// Every role set explicitly (rather than Material's defaults) so text, labels and field borders
// stay high-contrast on our tinted backgrounds and in dialogs.
private val Light = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4DDFF),
    onPrimaryContainer = Color(0xFF1C0F5C),
    secondary = Color(0xFFC0392B),
    onSecondary = Color.White,
    tertiary = Color(0xFF00755C),
    onTertiary = Color.White,
    background = Color(0xFFF7F5FF),
    onBackground = Color(0xFF1A1530),
    surface = Color.White,
    onSurface = Color(0xFF1A1530),
    surfaceVariant = Color(0xFFECE8FF),
    onSurfaceVariant = Color(0xFF3F3A56),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAFF),
    surfaceContainer = Color(0xFFF6F3FF),
    surfaceContainerHigh = Color(0xFFF1EEFB),
    surfaceContainerHighest = Color(0xFFEAE6F7),
    outline = Color(0xFF5E5878),
    outlineVariant = Color(0xFFB9B3CF),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA893FF),
    onPrimary = Color(0xFF1C0F5C),
    primaryContainer = Color(0xFF3A2A8C),
    onPrimaryContainer = Color(0xFFE4DDFF),
    secondary = Color(0xFFFF8577),
    onSecondary = Color(0xFF3B0A04),
    tertiary = Mint,
    onTertiary = Color(0xFF00382B),
    background = Color(0xFF14111F),
    onBackground = Color(0xFFF4F1FF),
    surface = Color(0xFF1E1A2E),
    onSurface = Color(0xFFF4F1FF),
    surfaceVariant = Color(0xFF2A2442),
    onSurfaceVariant = Color(0xFFD3CCEC),
    surfaceContainerLowest = Color(0xFF110E1B),
    surfaceContainerLow = Color(0xFF1A1729),
    surfaceContainer = Color(0xFF1E1A2E),
    surfaceContainerHigh = Color(0xFF282338),
    surfaceContainerHighest = Color(0xFF332D45),
    outline = Color(0xFFA49CC4),
    outlineVariant = Color(0xFF4A4363),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun HabitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
