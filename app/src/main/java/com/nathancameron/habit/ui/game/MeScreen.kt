package com.nathancameron.habit.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nathancameron.habit.domain.game.Stats

@Composable
fun MeScreen(
    gameVm: GameViewModel,
    profileName: String?,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onRedoSetup: () -> Unit,
) {
    val state by gameVm.state.collectAsStateWithLifecycle()
    val g = state
    if (g == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val unlockedCount = g.achievements.count { it.unlockedAt != null }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            if (!profileName.isNullOrBlank()) {
                Text("Hey $profileName 👋", style = MaterialTheme.typography.titleMedium)
            }
            PlayerHeader(g)
        }
        item { StatsCard(g.stats, g.wallet.totalXp) }
        item {
            Text(
                "Achievements  $unlockedCount/${g.achievements.size}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black,
            )
        }
        items(g.achievements, key = { it.achievement.id }) { row ->
            val unlocked = row.unlockedAt != null
            // Earned ones are rewards (sun block); locked ones stay plain but fully readable.
            val colors = if (unlocked) com.nathancameron.habit.ui.theme.Blocks.sun else com.nathancameron.habit.ui.theme.Blocks.neutral
            com.nathancameron.habit.ui.theme.Block(colors, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (unlocked) row.achievement.emoji else "🔒", fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.achievement.name, style = MaterialTheme.typography.titleSmall)
                        Text(row.achievement.description, style = MaterialTheme.typography.bodySmall, color = com.nathancameron.habit.ui.theme.mutedText)
                    }
                    if (!unlocked) Text("Locked", style = MaterialTheme.typography.labelMedium, color = com.nathancameron.habit.ui.theme.mutedText)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onLibrary, modifier = Modifier.fillMaxWidth()) { Text("Exercise library") }
                OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("Workout history & backfill") }
                OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Settings") }
                OutlinedButton(onClick = onRedoSetup, modifier = Modifier.fillMaxWidth()) { Text("Redo setup questionnaire") }
            }
        }
    }
}

@Composable
private fun StatsCard(s: Stats, totalXp: Int) {
    val items = listOf(
        "⚡" to "$totalXp XP",
        "💪" to "${s.mains} mains",
        "✨" to "${s.keepers} keepers",
        "🐕" to "${s.walks} walks",
        "✅" to "${s.habitChecks} habits",
        "🔤" to "${s.wordsSolved} words",
        "🔥" to "${s.longestStreak}-day best",
        "📅" to "${s.weekStreak}-week run",
        "🎁" to "${s.chests} chests",
    )
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (emoji, label) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(emoji, fontSize = 22.sp)
                            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
