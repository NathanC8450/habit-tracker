package com.nathancameron.habit.ui.game

import com.nathancameron.habit.ui.theme.TimeField
import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.nathancameron.habit.ui.theme.AppTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.ui.home.HomeViewModel
import com.nathancameron.habit.ui.home.StatPill
import com.nathancameron.habit.ui.home.TonightCard
import com.nathancameron.habit.ui.home.WalkCard
import com.nathancameron.habit.ui.home.WeekPlanner
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import com.nathancameron.habit.ui.theme.Sun
import com.nathancameron.habit.ui.theme.Violet
import com.nathancameron.habit.widget.TonightWidget

@Composable
fun TodayScreen(
    gameVm: GameViewModel,
    repo: WorkoutRepository,
    service: WorkoutService,
    onStart: (templateId: String) -> Unit,
    onHistory: () -> Unit,
    onLibrary: () -> Unit,
) {
    val homeVm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(repo, service) } })
    val home by homeVm.state.collectAsStateWithLifecycle()
    val game by gameVm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            homeVm.refresh()
            gameVm.refresh()
        }
    }

    val h = home
    val g = game
    if (h == null || g == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LaunchedEffect(h.tonight.plan.kind, h.tonight.template?.id, h.dayStreak, h.weekStreak) {
        TonightWidget.refresh(context)
    }

    var editing by remember { mutableStateOf<HabitRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PlayerHeader(g) }
        item { QuestsCard(g, gameVm::claimChest) }
        item { TonightCard(h, onStart) }
        item { BonusCard(onStart) }
        item {
            androidx.compose.material3.OutlinedButton(onClick = onLibrary, modifier = Modifier.fillMaxWidth()) {
                Text("📖 Exercise library: how to do every exercise")
            }
        }
        item {
            HabitsCard(
                rows = g.habits,
                editMode = editMode,
                onToggleEdit = { editMode = !editMode },
                onTap = { row -> if (editMode) editing = row else gameVm.toggleHabit(row) },
                onUndo = gameVm::undoHabit,
                onAdd = { adding = true },
            )
        }
        item { WalkCard(h.walkedToday, homeVm::setWalked) }
        item { WeekPlanner(h) { day -> homeVm.toggleDay(h.planWeekStart, h.plannedDays, day) } }
        item {
            TextButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("Workout history & backfill") }
        }
    }

    editing?.let { row ->
        HabitDialog(
            initial = row.habit,
            onSave = { n, e, t, w, c, r -> gameVm.saveHabit(row.habit.id, n, e, t, w, c, r); editing = null },
            onDelete = { gameVm.deleteHabit(row.habit.id); editing = null },
            onDismiss = { editing = null },
        )
    }
    if (adding) {
        HabitDialog(
            initial = null,
            onSave = { n, e, t, w, c, r -> gameVm.saveHabit(null, n, e, t, w, c, r); adding = false },
            onDelete = null,
            onDismiss = { adding = false },
        )
    }
}

@Composable
fun PlayerHeader(g: GameUiState) {
    val level = g.wallet.level
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Level ${level.level}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            StatPill("🔥 ${g.streak}" + if (g.freezeTokens > 0) "  🧊${g.freezeTokens}" else "", Coral)
            Spacer(Modifier.width(6.dp))
            StatPill("🪙 ${g.wallet.coins}", Sun)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { level.xpIntoLevel.toFloat() / level.xpForNextLevel },
            modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
            color = Accent.violet,
        )
        Text(
            "${level.xpIntoLevel} / ${level.xpForNextLevel} XP to level ${level.level + 1}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun QuestsCard(g: GameUiState, onClaim: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Daily quests", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            g.quests.forEach { q ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (q.done) "✅" else "⬜", fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        q.quest.title,
                        modifier = Modifier.weight(1f),
                        textDecoration = if (q.done) TextDecoration.LineThrough else null,
                    )
                    if (q.quest.target > 1) Text("${q.progress}/${q.quest.target}", fontWeight = FontWeight.Bold)
                }
            }
            when {
                g.chestClaimed -> Text("🎁 Chest opened. New quests tomorrow!", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                g.allQuestsDone -> Button(
                    onClick = onClaim,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Coral),
                ) { Text("🎁 Open chest  (+${Economy.CHEST_XP} XP, +${Economy.CHEST_COINS} 🪙)", fontWeight = FontWeight.Bold) }
                else -> Text(
                    "🔒 Finish all 3 to open today's chest",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun HabitsCard(
    rows: List<HabitRow>,
    editMode: Boolean,
    onToggleEdit: () -> Unit,
    onTap: (HabitRow) -> Unit,
    onUndo: (HabitRow) -> Unit,
    onAdd: () -> Unit,
) {
    // Daily habits first; "N a week" habits whose week is already done sink to the bottom.
    val ordered = rows.sortedBy { if (it.progress.weekGoalMet && !it.checkedToday) 1 else 0 }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Habits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text("${rows.count { it.checkedToday }}/${rows.size}", fontWeight = FontWeight.Bold)
                TextButton(onClick = onToggleEdit) { Text(if (editMode) "Done" else "Edit") }
            }
            if (rows.isEmpty()) Text("No habits yet. Add one below.", style = MaterialTheme.typography.bodySmall)
            ordered.forEach { row -> HabitRowView(row, editMode, onTap = { onTap(row) }, onUndo = { onUndo(row) }) }
            TextButton(onClick = onAdd) { Text("+ Add habit") }
        }
    }
}

@Composable
private fun HabitRowView(row: HabitRow, editMode: Boolean, onTap: () -> Unit, onUndo: () -> Unit) {
    val p = row.progress
    val h = row.habit
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onTap)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(h.emoji, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                h.name,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (row.checkedToday) TextDecoration.LineThrough else null,
            )
            TierLabel(h.tier)
            val use24h = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
            val details = buildList {
                if (!h.isDaily) add(if (p.weekGoalMet) "✓ ${p.daysThisWeek}/${h.perWeek} this week, goal met" else "${p.daysThisWeek}/${h.perWeek} this week")
                h.reminderMinute?.let { add("⏰ " + com.nathancameron.habit.domain.TimeOfDay.format(it, use24h)) }
            }
            if (details.isNotEmpty()) Text(details.joinToString("  ·  "), style = MaterialTheme.typography.labelSmall)
        }
        when {
            editMode -> Text("✏️", fontSize = 20.sp)
            h.target > 1 -> {
                if (p.countToday > 0) TextButton(onClick = onUndo) { Text("−", fontWeight = FontWeight.Black) }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (row.checkedToday) Mint else MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${p.countToday}/${h.target}",
                        fontWeight = FontWeight.Black,
                        color = if (row.checkedToday) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            else -> Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (row.checkedToday) Mint else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { if (row.checkedToday) Text("✓", fontWeight = FontWeight.Black, color = Color.White) }
        }
    }
}


@Composable
fun TierLabel(tier: Tier) {
    val color = when (tier) {
        Tier.LIGHT -> Accent.mint
        Tier.MEDIUM -> Accent.sun
        Tier.HEAVY -> Accent.coral
    }
    Text(
        "${tier.label} · +${tier.xp} XP · +${tier.coins} 🪙",
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun HabitDialog(
    initial: com.nathancameron.habit.domain.game.Habit?,
    onSave: (name: String, emoji: String, tier: Tier, perWeek: Int, target: Int, reminderMinute: Int?) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var emoji by remember { mutableStateOf(initial?.emoji ?: "") }
    var tier by remember { mutableStateOf(initial?.tier ?: Tier.LIGHT) }
    var perWeek by remember { mutableStateOf(initial?.perWeek ?: 7) }
    var target by remember { mutableStateOf(initial?.target ?: 1) }
    var reminder by remember { mutableStateOf(initial?.reminderMinute) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete == null) "New habit" else "Edit habit") },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppTextField(value = name, onValueChange = { name = it }, label = { Text("Habit") }, singleLine = true)
                AppTextField(value = emoji, onValueChange = { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true)
                Text("How hard is this for you?", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tier.values().forEach { t ->
                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t.label) })
                    }
                }
                TierLabel(tier)
                Stepper("How often", if (perWeek >= 7) "Every day" else "$perWeek days a week",
                    onMinus = { perWeek = (perWeek - 1).coerceAtLeast(1) }, onPlus = { perWeek = (perWeek + 1).coerceAtMost(7) })
                Stepper("Times per day", if (target == 1) "Once" else "$target times (tap each one)",
                    onMinus = { target = (target - 1).coerceAtLeast(1) }, onPlus = { target = (target + 1).coerceAtMost(20) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Reminder", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(
                        checked = reminder != null,
                        onCheckedChange = { on -> reminder = if (on) 20 * 60 else null },
                    )
                }
                reminder?.let { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Remind me at", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        TimeField(minuteOfDay = r, onChange = { reminder = it }, sheetTitle = "Remind me at", large = false)
                    }
                    Text("Only if it's not done yet (or, for weekly habits, if the week's goal isn't met).", style = MaterialTheme.typography.labelSmall)
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete habit", color = Accent.coral) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, emoji, tier, perWeek, target, reminder) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.FilledTonalButton(onClick = onMinus) { Text("−") }
            Text(value, Modifier.weight(1f).padding(horizontal = 8.dp), fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.material3.FilledTonalButton(onClick = onPlus) { Text("+") }
        }
    }
}

@Composable
private fun BonusCard(onStart: (String) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Extra sessions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            Text(
                "Optional add-ons: +60 XP each. They don't replace tonight's session.",
                style = MaterialTheme.typography.bodySmall,
            )
            Program.bonuses.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💥", fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, fontWeight = FontWeight.SemiBold)
                        Text("~${t.minutes} min · ${t.exerciseIds.size} exercises", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(onClick = { onStart(t.id) }) { Text("Start") }
                }
            }
        }
    }
}
