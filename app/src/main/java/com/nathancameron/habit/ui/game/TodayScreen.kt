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
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.semantics.semantics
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
    health: com.nathancameron.habit.data.health.HealthData? = null,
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

    val steps = health?.let { com.nathancameron.habit.ui.health.rememberStepsToday(it, h.walkedToday) }

    // Bold blocks, most important first: where you stand, tonight's workout, today's habits.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { StatBlocks(g) }
        item { TonightBlock(h, onStart) }
        item { RecoveryBlock(service, refreshKey = g.wallet.totalXp) }
        item {
            HabitsBlock(
                rows = g.habits,
                editMode = editMode,
                onToggleEdit = { editMode = !editMode },
                onTap = { row -> if (editMode) editing = row else gameVm.toggleHabit(row) },
                onUndo = gameVm::undoHabit,
                onAdd = { adding = true },
            )
        }
        item { QuestsBlock(g, gameVm::claimChest) }
        item { WalkBlock(h.walkedToday, steps, homeVm::setWalked) }
        item { BonusBlock(onStart) }
        item { WeekPlanner(h) { day -> homeVm.toggleDay(h.planWeekStart, h.plannedDays, day) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onLibrary) { Text("Exercise library") }
                TextButton(onClick = onHistory) { Text("Workout history") }
            }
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

/** Streak and coins as two solid blocks, with the level underneath. Shared by Today, Play and Me. */
@Composable
fun StatBlocks(g: GameUiState) {
    val level = g.wallet.level
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Block(Blocks.coral, Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("Day streak", style = MaterialTheme.typography.labelLarge, color = mutedText)
                Text("${g.streak}", style = MaterialTheme.typography.displayLarge)
                if (g.freezeTokens > 0) Text("${g.freezeTokens} freeze${if (g.freezeTokens == 1) "" else "s"} held", style = MaterialTheme.typography.labelSmall, color = mutedText)
            }
            Block(Blocks.sun, Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("Coins", style = MaterialTheme.typography.labelLarge, color = mutedText)
                Text("${g.wallet.coins}", style = MaterialTheme.typography.displayLarge)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Level ${level.level}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(12.dp))
            LinearProgressIndicator(
                progress = { level.xpIntoLevel.toFloat() / level.xpForNextLevel },
                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
            )
            Spacer(Modifier.width(12.dp))
            Text("${level.xpForNextLevel - level.xpIntoLevel} XP to go", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Kept for older call sites. */
@Composable
fun PlayerHeader(g: GameUiState) = StatBlocks(g)

@Composable
private fun TonightBlock(s: com.nathancameron.habit.ui.home.HomeUiState, onStart: (String) -> Unit) {
    val t = s.tonight
    val done = t.plan.kind == com.nathancameron.habit.domain.workout.TodayKind.DONE
    Block(if (done) Blocks.mint else Blocks.violet) {
        Text(
            when (t.plan.kind) {
                com.nathancameron.habit.domain.workout.TodayKind.MAIN -> "Tonight: main session"
                com.nathancameron.habit.domain.workout.TodayKind.KEEPER -> "Tonight: streak-keeper"
                com.nathancameron.habit.domain.workout.TodayKind.DONE -> "Done for today"
            },
            style = MaterialTheme.typography.labelLarge, color = mutedText,
        )
        val template = t.template
        Text(template?.name ?: "Nice work", style = MaterialTheme.typography.headlineMedium)
        Text(t.plan.reason, style = MaterialTheme.typography.bodyMedium, color = mutedText)
        Text(
            "Main sessions this week: ${s.mainsThisWeek} of ${com.nathancameron.habit.domain.workout.WeekRules.MAINS_PER_WEEK}",
            style = MaterialTheme.typography.labelMedium, color = mutedText,
        )
        if (template != null) {
            val ink = LocalContentColor.current
            Button(
                onClick = { onStart(template.id) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = Blocks.violet.container),
            ) { Text("Start session, about ${template.minutes} min", style = MaterialTheme.typography.titleSmall) }
            if (t.plan.kind == com.nathancameron.habit.domain.workout.TodayKind.MAIN) {
                // A tired evening still counts: swap the main session for a keeper without guilt.
                TextButton(onClick = { onStart(Program.keeperFor(s.today).id) }) {
                    Text("Rough night? Do a keeper instead", color = ink)
                }
            }
        }
    }
}

@Composable
private fun QuestsBlock(g: GameUiState, onClaim: () -> Unit) {
    Block(Blocks.neutral) {
        Text("Daily quests", style = MaterialTheme.typography.titleMedium)
        g.quests.forEach { q ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TickMark(q.done, size = 22.dp)
                Spacer(Modifier.width(10.dp))
                Text(q.quest.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (q.quest.target > 1) Text("${q.progress}/${q.quest.target}", style = MaterialTheme.typography.labelLarge)
            }
        }
        when {
            g.chestClaimed -> Text("Chest opened. New quests tomorrow.", style = MaterialTheme.typography.labelLarge, color = mutedText)
            g.allQuestsDone -> Button(
                onClick = onClaim,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blocks.sun.container, contentColor = Blocks.sun.content),
            ) { Text("Open chest: +${Economy.CHEST_XP} XP, +${Economy.CHEST_COINS} coins", style = MaterialTheme.typography.titleSmall) }
            else -> Text("Finish all 3 to open today's chest", style = MaterialTheme.typography.labelMedium, color = mutedText)
        }
    }
}

/** A round tick: filled with a check when done, an outline ring when not. Uses the block's ink. */
@Composable
private fun TickMark(done: Boolean, size: androidx.compose.ui.unit.Dp = 32.dp) {
    val ink = LocalContentColor.current
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (done) Modifier.background(ink) else Modifier.border(2.dp, ink, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = LocalBlockSurface.current, modifier = Modifier.size(size * 0.7f))
    }
}

/** The colour behind the current block, for marks cut out of the ink. */
private val LocalBlockSurface = androidx.compose.runtime.staticCompositionLocalOf { Color.White }

@Composable
private fun HabitsBlock(
    rows: List<HabitRow>,
    editMode: Boolean,
    onToggleEdit: () -> Unit,
    onTap: (HabitRow) -> Unit,
    onUndo: (HabitRow) -> Unit,
    onAdd: () -> Unit,
) {
    // Daily habits first; "N a week" habits whose week is already done sink to the bottom.
    val ordered = rows.sortedBy { if (it.progress.weekGoalMet && !it.checkedToday) 1 else 0 }
    val colors = Blocks.mint
    Block(colors) {
        androidx.compose.runtime.CompositionLocalProvider(LocalBlockSurface provides colors.container) {
            // Text buttons recolour their content to the theme's primary; keep the block's ink instead.
            val ink = LocalContentColor.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Habits", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${rows.count { it.checkedToday }} of ${rows.size}", style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onToggleEdit) { Text(if (editMode) "Done" else "Edit", color = ink, style = MaterialTheme.typography.labelLarge) }
            }
            if (rows.isEmpty()) Text("No habits yet. Add your first one.", style = MaterialTheme.typography.bodyMedium, color = mutedText)
            ordered.forEachIndexed { i, row ->
                if (i > 0) androidx.compose.material3.HorizontalDivider(color = LocalContentColor.current.copy(alpha = 0.25f))
                HabitRowView(row, editMode, onTap = { onTap(row) }, onUndo = { onUndo(row) })
            }
            TextButton(onClick = onAdd) { Text("+ Add habit", color = ink, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun HabitRowView(row: HabitRow, editMode: Boolean, onTap: () -> Unit, onUndo: () -> Unit) {
    val p = row.progress
    val h = row.habit
    val view = androidx.compose.ui.platform.LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = if (editMode) "Edit" else if (row.checkedToday) "Already done" else "Mark done") {
                if (!editMode && !row.checkedToday) {
                    view.performHapticFeedback(
                        if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM
                        else android.view.HapticFeedbackConstants.VIRTUAL_KEY,
                    )
                }
                onTap()
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(h.emoji, fontSize = 22.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name, style = MaterialTheme.typography.titleSmall)
            val use24h = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
            val details = buildList {
                add("${h.tier.label}, +${h.tier.xp} XP")
                if (!h.isDaily) add(if (p.weekGoalMet) "${p.daysThisWeek} of ${h.perWeek} this week, goal met" else "${p.daysThisWeek} of ${h.perWeek} this week")
                h.reminderMinute?.let { add("reminder " + com.nathancameron.habit.domain.TimeOfDay.format(it, use24h)) }
            }
            Text(details.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = mutedText)
        }
        when {
            editMode -> Icon(Icons.Filled.Edit, contentDescription = null)
            h.target > 1 -> {
                if (p.countToday > 0) { val ink = LocalContentColor.current; TextButton(onClick = onUndo) { Text("−", style = MaterialTheme.typography.titleLarge, color = ink) } }
                Text("${p.countToday}/${h.target}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                TickMark(row.checkedToday)
            }
            else -> TickMark(row.checkedToday)
        }
    }
}

@Composable
private fun WalkBlock(walked: Boolean, steps: Long?, onToggle: (Boolean) -> Unit) {
    Block(Blocks.neutral) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dog walk", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (steps != null) "%,d steps today. The walk counts as cardio: +%d XP, +%d coins".format(steps, ActivityType.DOG_WALK.baseXp, Economy.WALK_COINS) else "20 minutes of daily cardio: +${ActivityType.DOG_WALK.baseXp} XP, +${Economy.WALK_COINS} coins",
                    style = MaterialTheme.typography.bodySmall, color = mutedText,
                )
            }
            FilterChip(selected = walked, onClick = { onToggle(!walked) }, label = { Text(if (walked) "Walked" else "Log walk") },
                leadingIcon = if (walked) { { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) } } else null)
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
        "${tier.label}: +${tier.xp} XP, +${tier.coins} coins",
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
private fun BonusBlock(onStart: (String) -> Unit) {
    Block(Blocks.neutral) {
        Text("Extra sessions", style = MaterialTheme.typography.titleMedium)
        Text("Optional, about +${ActivityType.BONUS.baseXp} XP each. They don't replace tonight's session.", style = MaterialTheme.typography.bodySmall, color = mutedText)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Log other exercise", style = MaterialTheme.typography.titleSmall)
                Text("Something you did outside the plan, +${ActivityType.EXTRA.baseXp} XP", style = MaterialTheme.typography.labelSmall, color = mutedText)
            }
            androidx.compose.material3.FilledTonalButton(onClick = { onStart(Program.extra.id) }) { Text("Log") }
        }
        Program.bonuses.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.titleSmall)
                    Text("About ${t.minutes} min, ${t.exerciseIds.size} exercises", style = MaterialTheme.typography.labelSmall, color = mutedText)
                }
                androidx.compose.material3.FilledTonalButton(onClick = { onStart(t.id) }) { Text("Start") }
            }
        }
    }
}

/** Muscle groups that want a break today, from what you've logged. Hidden when everything's fresh. */
@Composable
private fun RecoveryBlock(service: WorkoutService, refreshKey: Any?) {
    var notes by remember { mutableStateOf<List<com.nathancameron.habit.domain.workout.RecoveryNote>>(emptyList()) }
    LaunchedEffect(refreshKey) { notes = runCatching { service.recovery() }.getOrDefault(emptyList()) }
    if (notes.isEmpty()) return
    val today = service.currentDate()
    Block(Blocks.coral) {
        Text("Recovery", style = MaterialTheme.typography.titleMedium)
        notes.forEach { n ->
            Text(com.nathancameron.habit.domain.workout.Recovery.describe(n, today), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            "Muscles grow between sessions: about 48 hours between hard work on the same group is the usual guide.",
            style = MaterialTheme.typography.bodySmall, color = mutedText,
        )
    }
}
