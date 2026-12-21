package com.nathancameron.habit.ui.game

import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.nathancameron.habit.ui.theme.AppTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.LetterState
import com.nathancameron.habit.domain.game.WordDay
import com.nathancameron.habit.domain.game.WordGame
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import com.nathancameron.habit.ui.theme.Sun
import kotlinx.coroutines.launch

private val HitColor = Mint
private val PresentColor = Sun
private val MissColor = Color(0xFF8A8597)

@Composable
fun PlayScreen(gameVm: GameViewModel) {
    val state by gameVm.state.collectAsStateWithLifecycle()
    val g = state
    if (g == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PlayerHeader(g) }
        item { WordCard(g.word, gameVm) }
        item { CheckInCard(g.checkIn?.mood, g.checkIn?.text, gameVm::saveCheckIn) }
    }
}

@Composable
private fun WordCard(day: WordDay, vm: GameViewModel) {
    var input by remember(day.date) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = WordGame.keyboard(day)

    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🔤 Daily word", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            Text(
                when {
                    day.solved -> "Solved in ${day.guesses.size}! New word tomorrow."
                    day.finished -> "The word was ${day.answer}. New word tomorrow."
                    else -> "Guess the 5-letter word in 6 tries. Green = right spot, yellow = wrong spot."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(4.dp))
            for (row in 0 until WordGame.MAX_GUESSES) {
                val guess = day.guesses.getOrNull(row)
                val isCurrent = row == day.guesses.size && !day.finished
                val letters = guess ?: if (isCurrent) input.padEnd(5) else "     "
                val states = guess?.let { WordGame.evaluate(it, day.answer) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    for (i in 0 until WordGame.LENGTH) {
                        val bg = when (states?.get(i)) {
                            LetterState.HIT -> HitColor
                            LetterState.PRESENT -> PresentColor
                            LetterState.MISS -> MissColor
                            null -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                letters[i].toString().trim(),
                                fontSize = 22.sp, fontWeight = FontWeight.Black,
                                color = if (states != null) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            error?.let { Text(it, color = Accent.coral, style = MaterialTheme.typography.bodySmall) }
            if (!day.finished) {
                Spacer(Modifier.height(6.dp))
                val rows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
                rows.forEachIndexed { r, keys ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (r == 2) Key("⏎", 1.6f, MaterialTheme.colorScheme.primary) {
                            scope.launch {
                                error = vm.guess(input)
                                if (error == null) input = ""
                            }
                        }
                        keys.forEach { c ->
                            val bg = when (keyboard[c]) {
                                LetterState.HIT -> HitColor
                                LetterState.PRESENT -> PresentColor
                                LetterState.MISS -> MissColor
                                null -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            Key(c.toString(), 1f, bg) {
                                error = null
                                if (input.length < WordGame.LENGTH) input += c
                            }
                        }
                        if (r == 2) Key("⌫", 1.6f, MaterialTheme.colorScheme.surfaceVariant) {
                            error = null
                            input = input.dropLast(1)
                        }
                    }
                }
                Text("Solve it for up to +${WordGame.BEST_XP} XP and +${WordGame.SOLVE_COINS} coins. A failed game still pays +${WordGame.PLAY_XP} XP and +${WordGame.PLAY_COINS} coins.", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Key(label: String, weight: Float, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.weight(weight).height(44.dp).clip(RoundedCornerShape(6.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontWeight = FontWeight.Bold) }
}

private val MOODS = listOf("😣", "😕", "😐", "🙂", "😄")

@Composable
private fun CheckInCard(savedMood: Int?, savedText: String?, onSave: (Int, String) -> Unit) {
    var mood by remember(savedMood) { mutableIntStateOf(savedMood ?: 0) }
    var text by remember(savedText) { mutableStateOf(savedText ?: "") }
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📝 Evening check-in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            Text("How did today feel?", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MOODS.forEachIndexed { i, e ->
                    val selected = mood == i + 1
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { mood = i + 1 },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 24.sp) }
                }
            }
            AppTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("What did you do today?") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Button(onClick = { onSave(mood, text) }, enabled = mood > 0, modifier = Modifier.fillMaxWidth()) {
                Text(if (savedMood == null) "Save  (+${Economy.CHECKIN_XP} XP)" else "Update")
            }
        }
    }
}

