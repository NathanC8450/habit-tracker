package com.nathancameron.habit.ui.game

import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.game.Achievement
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import com.nathancameron.habit.ui.theme.Sun
import com.nathancameron.habit.ui.theme.Violet
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

sealed interface Celebration {
    data class LevelUp(val level: Int) : Celebration
    data class Unlocked(val achievements: List<Achievement>) : Celebration
    data class ChestOpened(val xp: Int, val coins: Int) : Celebration
    /** Small, non-blocking: shown as a snackbar. */
    data class Toast(val text: String) : Celebration
}

/**
 * App-wide celebration bus. Anything that changes progress calls [check] afterwards; it unlocks
 * achievements, detects level-ups and emits events for [CelebrationHost] to show.
 */
class Celebrations(private val game: GameService) {
    private val _events = MutableSharedFlow<Celebration>(extraBufferCapacity = 16)
    val events: SharedFlow<Celebration> = _events
    private val mutex = Mutex() // two quick taps must not unlock (and pay) the same achievement twice

    fun emit(c: Celebration) {
        _events.tryEmit(c)
    }

    suspend fun check() = mutex.withLock {
        val unlocked = game.evaluateAchievements()
        if (unlocked.isNotEmpty()) emit(Celebration.Unlocked(unlocked))
        game.pendingLevelUp()?.let {
            game.markLevelCelebrated(it)
            emit(Celebration.LevelUp(it))
        }
    }
}

/** Shows big celebrations one at a time as dialogs; toasts go to [onToast]. */
@Composable
fun CelebrationHost(celebrations: Celebrations, onToast: suspend (String) -> Unit) {
    val queue = remember { mutableStateListOf<Celebration>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(celebrations) {
        celebrations.events.collect { c ->
            // Snackbars suspend until dismissed, so they run on their own and never hold up dialogs.
            if (c is Celebration.Toast) scope.launch { onToast(c.text) } else queue.add(c)
        }
    }
    val current = queue.firstOrNull() ?: return
    val dismiss = { queue.removeAt(0); Unit }

    Box(Modifier.fillMaxSize()) {
        Confetti(Modifier.fillMaxSize())
        AlertDialog(
            onDismissRequest = dismiss,
            confirmButton = { Button(onClick = dismiss) { Text("Let's go!") } },
            title = null,
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (current) {
                        is Celebration.LevelUp -> {
                            Text("⭐", fontSize = 56.sp)
                            Text("Level ${current.level}!", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Accent.violet)
                            Text("You keep showing up. That's the whole game.", textAlign = TextAlign.Center)
                        }
                        is Celebration.Unlocked -> {
                            Text("🏆", fontSize = 56.sp)
                            Text(
                                if (current.achievements.size == 1) "Achievement unlocked!" else "${current.achievements.size} achievements unlocked!",
                                fontSize = 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                            )
                            current.achievements.forEach {
                                Text("${it.emoji} ${it.name}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(it.description, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                            }
                            Text("+${current.achievements.size * Economy.ACHIEVEMENT_COINS} coins", color = Accent.coral, fontWeight = FontWeight.Bold)
                        }
                        is Celebration.ChestOpened -> {
                            Text("🎁", fontSize = 56.sp)
                            Text("Daily chest opened!", fontSize = 24.sp, fontWeight = FontWeight.Black)
                            Text("+${current.xp} XP, +${current.coins} coins", fontWeight = FontWeight.Bold, color = Accent.coral)
                        }
                        is Celebration.Toast -> Unit
                    }
                }
            },
        )
    }
}

private data class Particle(val x: Float, val speed: Float, val size: Float, val drift: Float, val color: Color, val phase: Float)

@Composable
fun Confetti(modifier: Modifier = Modifier) {
    // "Remove animations" in Android's accessibility settings sets the animator scale to 0: no confetti then.
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    if (reduceMotion) return
    val particles = remember {
        val colors = listOf(Violet, Coral, Mint, Sun, Color(0xFF4DA3FF))
        List(90) {
            Particle(
                x = Random.nextFloat(),
                speed = 0.5f + Random.nextFloat(),
                size = 6f + Random.nextFloat() * 10f,
                drift = (Random.nextFloat() - 0.5f) * 0.15f,
                color = colors.random(),
                phase = Random.nextFloat(),
            )
        }
    }
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier) {
        particles.forEach { p ->
            val progress = ((t * p.speed + p.phase) % 1f)
            val x = ((p.x + p.drift * progress) % 1f) * size.width
            val y = progress * (size.height + 40f) - 20f
            drawRect(p.color, topLeft = Offset(x, y), size = Size(p.size, p.size * 0.6f))
        }
    }
}
