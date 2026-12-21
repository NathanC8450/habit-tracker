package com.nathancameron.habit.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.data.LoggedSession
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.sessionEmoji
import com.nathancameron.habit.domain.workout.TodayKind
import com.nathancameron.habit.domain.workout.WeekRules
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import com.nathancameron.habit.ui.theme.Sun
import com.nathancameron.habit.widget.TonightWidget
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(
    repo: WorkoutRepository,
    service: WorkoutService,
    onStart: (templateId: String) -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(repo, service) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.refresh() }
    }

    Scaffold { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        // Home state is recomputed after every DB write (session logged, edited, deleted),
        // so this keeps the home-screen widget in step without wiring every screen to it.
        LaunchedEffect(s.tonight.plan.kind, s.tonight.template?.id, s.dayStreak, s.weekStreak) {
            TonightWidget.refresh(context)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { LevelHeader(s) }
            item { TonightCard(s, onStart) }
            item { WalkCard(s.walkedToday, vm::setWalked) }
            item { WeekPlanner(s) { day -> vm.toggleDay(s.planWeekStart, s.plannedDays, day) } }
            if (s.recent.isNotEmpty()) {
                item { Text("Recent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(s.recent, key = { it.id }) { RecentRow(it) }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onHistory) { Text("History & backfill") }
                    TextButton(onClick = onSettings) { Text("Settings") }
                }
            }
        }
    }
}

@Composable
private fun LevelHeader(s: HomeUiState) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Level ${s.level.level}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            StatPill("🔥 ${s.dayStreak}d", Coral)
            Spacer(Modifier.padding(4.dp))
            StatPill("📅 ${s.weekStreak}w", Sun)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { s.level.xpIntoLevel.toFloat() / s.level.xpForNextLevel },
            modifier = Modifier.fillMaxWidth().height(10.dp),
        )
        Text(
            "${s.level.xpIntoLevel} / ${s.level.xpForNextLevel} XP to level ${s.level.level + 1}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun StatPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Card(colors = CardDefaults.cardColors(containerColor = color)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun TonightCard(s: HomeUiState, onStart: (String) -> Unit) {
    val t = s.tonight
    val container = when (t.plan.kind) {
        TodayKind.MAIN -> MaterialTheme.colorScheme.primary
        TodayKind.KEEPER -> MaterialTheme.colorScheme.secondary
        TodayKind.DONE -> Mint
    }
    Card(colors = CardDefaults.cardColors(containerColor = container), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(
                when (t.plan.kind) {
                    TodayKind.MAIN -> "Tonight: main session"
                    TodayKind.KEEPER -> "Tonight: streak-keeper"
                    TodayKind.DONE -> "Done today ✅"
                },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
            )
            Text(t.plan.reason, style = MaterialTheme.typography.bodyMedium)
            Text("Main sessions this week: ${s.mainsThisWeek}/${WeekRules.MAINS_PER_WEEK}", style = MaterialTheme.typography.bodySmall)
            val template = t.template
            if (template != null) {
                Spacer(Modifier.height(10.dp))
                Text("${template.name}, about ${template.minutes} min", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onStart(template.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = container),
                ) { Text("Start", fontWeight = FontWeight.Bold) }
                if (t.plan.kind == TodayKind.MAIN) {
                    // A tired evening still counts: swap the main session for a keeper without guilt.
                    OutlinedButton(onClick = { onStart(Program.keeperFor(s.today).id) }) { Text("Rough night? Do a keeper instead") }
                }
            }
        }
    }
}

@Composable
internal fun WalkCard(walked: Boolean, onToggle: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🐕 Dog walk", fontWeight = FontWeight.Bold)
                Text("20 minutes of daily cardio, +${com.nathancameron.habit.domain.game.ActivityType.DOG_WALK.baseXp} XP", style = MaterialTheme.typography.bodySmall)
            }
            FilterChip(selected = walked, onClick = { onToggle(!walked) }, label = { Text(if (walked) "Walked" else "Tick") })
        }
    }
}

@Composable
internal fun WeekPlanner(s: HomeUiState, onToggle: (DayOfWeek) -> Unit) {
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral) {
        Column {
            Text(
                if (s.planningNextWeek) "Plan next week's 2 main evenings" else "This week's main evenings",
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Leave a day between them. No pick by Wednesday? Wednesday becomes the main session.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DayOfWeek.values().forEach { day ->
                    val selected = day in s.plannedDays
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .clickable { onToggle(day) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2),
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (s.plannedDays.size >= WeekRules.MAINS_PER_WEEK) {
                Text("Two picked. Untick one to change it.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RecentRow(session: LoggedSession) {
    val name = Program.allTemplates[session.templateId]?.name ?: session.templateId
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(sessionEmoji(session.kind))
        Spacer(Modifier.padding(4.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            Text(session.date.toString(), style = MaterialTheme.typography.bodySmall)
        }
        Text("+${session.xp} XP", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}
