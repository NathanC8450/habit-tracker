package com.nathancameron.habit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    background = Color.White,
    onBackground = Color(0xFF1A1530),
    surface = Color.White,
    onSurface = Color(0xFF1A1530),
    surfaceVariant = Color(0xFFF1EEFB),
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

/**
 * Bold blocks: each part of the app owns one solid colour. Violet = tonight's workout, mint = habits
 * and done things, coral = streaks, sun = coins and rewards. Light theme uses the full-strength
 * colours with dark ink; dark theme uses deeper, dimmed versions with light text (easier at night).
 * Every text pair here is at least 4.5:1.
 */
@Immutable
data class BlockColors(val container: Color, val content: Color, val muted: Color)

object Blocks {
    private val violetLight = BlockColors(Violet, Color.White, Color(0xFFE4DDFF))
    private val mintLight = BlockColors(Mint, Color(0xFF1A1530), Color(0xFF0B3D31))
    private val coralLight = BlockColors(Coral, Color(0xFF1A1530), Color(0xFF3B0A04))
    private val sunLight = BlockColors(Sun, Color(0xFF1A1530), Color(0xFF4A3300))
    private val violetDark = BlockColors(Color(0xFF3A2A8C), Color(0xFFF1EDFF), Color(0xFFCFC4FF))
    private val mintDark = BlockColors(Color(0xFF0F4F41), Color(0xFFD7FFF2), Color(0xFF9FE9D4))
    private val coralDark = BlockColors(Color(0xFF6E2219), Color(0xFFFFE3DE), Color(0xFFFFB8AD))
    private val sunDark = BlockColors(Color(0xFF5A4100), Color(0xFFFFF0CC), Color(0xFFF5D27A))

    val violet: BlockColors @Composable get() = if (isSystemInDarkTheme()) violetDark else violetLight
    val mint: BlockColors @Composable get() = if (isSystemInDarkTheme()) mintDark else mintLight
    val coral: BlockColors @Composable get() = if (isSystemInDarkTheme()) coralDark else coralLight
    val sun: BlockColors @Composable get() = if (isSystemInDarkTheme()) sunDark else sunLight

    /** Quiet sections (quests, planner): neutral tint, normal text colours. */
    val neutral: BlockColors
        @Composable get() = MaterialTheme.colorScheme.let { BlockColors(it.surfaceVariant, it.onSurface, it.onSurfaceVariant) }
}

/** Text colour for secondary lines inside a [Block]. */
val LocalBlockMuted = staticCompositionLocalOf { Color.Unspecified }

/** A solid colour section. Content inherits the block's text colour. */
@Composable
fun Block(
    colors: BlockColors,
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.container)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.content, LocalBlockMuted provides colors.muted) {
            content()
        }
    }
}

/** Muted text colour: the block's own when inside a [Block], otherwise onSurfaceVariant. */
val mutedText: Color
    @Composable get() = LocalBlockMuted.current.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant }

// Type scale from the design system: one family, personality from weight. Numerals are Black.
private val AppTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        displayMedium = t.displayMedium.copy(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, letterSpacing = 0.sp),
        displaySmall = t.displaySmall.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black),
        headlineLarge = t.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold),
        titleLarge = t.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
        titleSmall = t.titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
        bodyLarge = t.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodySmall = t.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = t.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun HabitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
