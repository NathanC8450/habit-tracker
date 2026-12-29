package com.nathancameron.habit.ui.session

import androidx.compose.foundation.clickable
import com.nathancameron.habit.ui.library.DemoView
import com.nathancameron.habit.domain.workout.Demos
import com.nathancameron.habit.domain.workout.Swaps
import com.nathancameron.habit.domain.workout.WarmUps
import com.nathancameron.habit.domain.workout.SessionTemplate
import com.nathancameron.habit.ui.form.FormCheckScreen
import com.nathancameron.habit.domain.form.FormSpecs
import com.nathancameron.habit.ui.library.GuideContent
import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.app.DatePickerDialog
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.domain.SessionOutcome
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.Advice
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.ExerciseGuide
import com.nathancameron.habit.domain.workout.ExerciseGuides
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

@Composable
fun SessionScreen(
    templateId: String,
    instanceKey: Int,
    service: WorkoutService,
    onClose: () -> Unit,
    health: com.nathancameron.habit.data.health.HealthData? = null,
    initialExerciseId: String? = null,
) {
    // A fresh key per start, so a finished session's ViewModel is never reused.
    val vm: SessionViewModel = viewModel(
        key = "session-$templateId-$instanceKey",
        factory = viewModelFactory { initializer { SessionViewModel(templateId, service, health, initialExerciseId) } },
    )
    val session = vm.session
    // Form check opens over the workout; the workout's state lives in the ViewModel and is untouched.
    var formFor by remember { mutableStateOf<EntryState?>(null) }
    var addingExercise by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf<EntryState?>(null) }
    val context = LocalContext.current
    var addingCustom by remember { mutableStateOf(false) }
    var confirmingUnmarked by remember { mutableStateOf(false) }
    formFor?.let { entry ->
        val spec = FormSpecs.forExercise(entry.planned.exercise.id)
        if (spec != null) {
            FormCheckScreen(
                spec = spec,
                sets = entry.planned.sets,
                firstUncheckedSet = (0 until entry.planned.sets).firstOrNull { it !in entry.formScores } ?: 0,
                onResult = { r ->
                    r.setIndex?.let { i ->
                        entry.values[i] = r.reps
                        entry.formScores[i] = r.score
                    }
                },
                onClose = { formFor = null },
            )
            return
        }
    }

    // Rest over: sound and vibration come from the rest timer (each switchable in Settings);
    // on screen, a calm block for a few seconds plus a spoken announcement. No flashing.
    var restOver by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(vm.restFinishedCount) {
        if (vm.restFinishedCount > 0) {
            @Suppress("DEPRECATION") view.announceForAccessibility("Rest over. Time for your next set.")
            if (com.nathancameron.habit.rest.RestPrefs.popup(context)) {
                restOver = true
                delay(3_000)
                restOver = false
            }
        }
    }

    Scaffold(
        bottomBar = {
            when {
                vm.restRemaining > 0 -> RestBar(vm)
                restOver -> RestOverBar()
            }
        },
    ) { padding ->
        if (session == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
              Block(Blocks.violet) {
                Text(session.template.name, style = MaterialTheme.typography.headlineMedium)
                Text(
                    when (session.template.kind) {
                        SessionKind.MAIN -> "Slow, controlled reps. Stop about 2 reps before you'd fail."
                        SessionKind.KEEPER -> "Easy on purpose. Showing up is the win tonight."
                        SessionKind.BONUS -> "Muscle-growth session: finish each set with 1–2 reps left."
                        SessionKind.EXTRA -> "Log each exercise as you finish it."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                session.template.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = mutedText)
                }
              }
            }
            item { DateCard(vm) }
            session.restartAfterDays?.let { days ->
                item {
                    Block(Blocks.sun, padding = 12.dp) {
                        Column {
                            Text("Welcome back: a gentle restart", fontWeight = FontWeight.Bold)
                            Text(
                                "$days days since your last workout, so today is eased: bottom of each range and one set fewer. " +
                                    "Your levels haven't changed, and next time is back to normal.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            if (session.exercises.isNotEmpty() && session.restartAfterDays == null) {
                item { AdaptRow(vm.adapt, vm::adapt) }
            }
            if (session.template.kind != SessionKind.KEEPER && session.template.kind != SessionKind.EXTRA) {
                item { WarmUpCard(session.template) }
            }
            if (vm.entries.isEmpty()) {
                item {
                    Text(
                        "Nothing here yet. Add what you did, from the program or your own.",
                        style = MaterialTheme.typography.bodyMedium, color = mutedText,
                    )
                }
            }
            itemsIndexed(vm.entries, key = { _, e -> e.key }) { index, entry ->
                val rest = Program.restSecondsFor(session.template.kind, entry.planned.exercise.id)
                ExerciseCard(
                    entry, rest,
                    onFormCheck = { formFor = entry },
                    swaps = if (entry.planned.isCustom) emptyList() else Swaps.forExercise(entry.planned.exercise.id, vm.entries.map { it.planned.exercise.id }),
                    onSwap = { id -> vm.swap(entry, id) },
                    recovery = vm.recoveryFor(entry.planned.group),
                    date = vm.date,
                    onRemove = if (entry.added) ({ vm.remove(entry) }) else null,
                    canMoveUp = index > 0,
                    canMoveDown = index < vm.entries.lastIndex,
                    onMove = { vm.move(entry, it) },
                    onReplace = { replacing = entry },
                    next = vm.entries.getOrNull(index + 1),
                    previous = vm.entries.getOrNull(index - 1),
                    onSuperset = { vm.toggleSuperset(entry) },
                ) { vm.startRest(context, rest) }
            }
            item {
                OutlinedButton(onClick = { addingExercise = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (session.template.kind == SessionKind.EXTRA) "Add an exercise" else "Add an exercise (extra or replacement)")
                }
            }
            item {
                vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val logged = vm.entries.size - vm.unmarked
                Text(
                    "$logged of ${vm.entries.size} exercises logged",
                    style = MaterialTheme.typography.labelLarge, color = mutedText,
                )
                Button(
                    onClick = { if (vm.unmarked > 0) confirmingUnmarked = true else vm.finish() },
                    enabled = !vm.saving && vm.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(
                        if (vm.date == vm.today) "Finish and claim XP" else "Log for ${vm.date.format(DAY)}",
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
        }
    }

    replacing?.let { target ->
        AddExerciseSheet(
            recovery = vm::recoveryFor,
            date = vm.date,
            onPick = { id -> vm.replace(target, id); replacing = null },
            onCustom = null,
            onDismiss = { replacing = null },
            replacing = target.planned.exercise.name,
        )
    }
    if (addingExercise) {
        AddExerciseSheet(
            recovery = vm::recoveryFor,
            date = vm.date,
            onPick = { id -> vm.addExercise(id); addingExercise = false },
            onCustom = { addingExercise = false; addingCustom = true },
            onDismiss = { addingExercise = false },
        )
    }
    if (addingCustom) {
        CustomExerciseDialog(
            onAdd = { n, g, m, s, t, w -> vm.addCustom(n, g, m, s, t, w); addingCustom = false },
            onDismiss = { addingCustom = false },
        )
    }
    if (confirmingUnmarked) {
        UnmarkedDialog(
            count = vm.unmarked,
            onDone = { confirmingUnmarked = false; vm.finish(com.nathancameron.habit.domain.workout.ExerciseStatus.DONE) },
            onSkipped = { confirmingUnmarked = false; vm.finish(com.nathancameron.habit.domain.workout.ExerciseStatus.SKIPPED) },
            onKeepGoing = { confirmingUnmarked = false },
        )
    }

    vm.outcome?.let { OutcomeDialog(it, onClose) }
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

/** Today / Yesterday / Earlier… so paper notes can be backfilled up to 14 days. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DateCard(vm: SessionViewModel) {
    val context = LocalContext.current
    val yesterday = vm.today.minusDays(1)
    val isEarlier = vm.date != vm.today && vm.date != yesterday
    Block(Blocks.neutral, padding = 12.dp) {
        Column {
            Text("Logging for", style = MaterialTheme.typography.labelLarge)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = vm.date == vm.today, onClick = { vm.chooseDate(vm.today) }, label = { Text("Today") })
                FilterChip(selected = vm.date == yesterday, onClick = { vm.chooseDate(yesterday) }, label = { Text("Yesterday") })
                FilterChip(
                    selected = isEarlier,
                    onClick = {
                        val zone = ZoneId.systemDefault()
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> vm.chooseDate(LocalDate.of(y, m + 1, d)) },
                            vm.date.year, vm.date.monthValue - 1, vm.date.dayOfMonth,
                        ).apply {
                            datePicker.minDate = vm.earliestDate.atStartOfDay(zone).toInstant().toEpochMilli()
                            datePicker.maxDate = vm.today.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
                        }.show()
                    },
                    label = { Text(if (isEarlier) vm.date.format(DAY) else "Pick a date") },
                )
            }
        }
    }
}

@Composable
private fun RestBar(vm: SessionViewModel) {
    val m = vm.restRemaining / 60
    val sec = vm.restRemaining % 60
    Block(Blocks.violet, Modifier.navigationBarsPadding().padding(12.dp)) {
        val ink = LocalContentColor.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("Rest", style = MaterialTheme.typography.labelLarge, color = mutedText)
                Text("$m:${sec.toString().padStart(2, '0')}", style = MaterialTheme.typography.displayMedium)
            }
            TextButton(onClick = { vm.addRest(15) }) { Text("+15 s", color = ink, style = MaterialTheme.typography.labelLarge) }
            Button(
                onClick = vm::skipRest,
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = Blocks.violet.container),
            ) { Text("Skip rest") }
        }
    }
}

/** Shrink today's session before you start: short on time, or low energy. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AdaptRow(current: com.nathancameron.habit.domain.workout.Adapt, onPick: (com.nathancameron.habit.domain.workout.Adapt) -> Unit) {
    Column {
        Text("How's today?", style = MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.nathancameron.habit.domain.workout.Adapt.values().forEach { a ->
                FilterChip(selected = current == a, onClick = { onPick(a) }, label = { Text(a.label) })
            }
        }
        Text(current.help + " Exercises you've already logged stay as they are.", style = MaterialTheme.typography.bodySmall, color = mutedText)
    }
}

@Composable
private fun RestOverBar() {
    Block(Blocks.mint, Modifier.navigationBarsPadding().padding(12.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text("Rest over", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Time for your next set.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WarmUpCard(template: SessionTemplate) {
    val moves = remember(template.id) { WarmUps.forTemplate(template) }
    val done = remember(template.id) { androidx.compose.runtime.mutableStateListOf<String>() }
    Block(Blocks.neutral) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Warm-up, about 5 min", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${done.size}/${moves.size}", fontWeight = FontWeight.Bold, color = Accent.violet)
            }
            Text("Matched to what this session trains. Tap each one as you finish it.", style = MaterialTheme.typography.bodySmall)
            moves.forEach { m ->
                val ticked = m.name in done
                Row(
                    Modifier.fillMaxWidth().clickable { if (ticked) done.remove(m.name) else done.add(m.name) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = ticked, onCheckedChange = { if (it) done.add(m.name) else done.remove(m.name) })
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(m.amount, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    entry: EntryState,
    restSeconds: Int,
    onFormCheck: () -> Unit,
    swaps: List<com.nathancameron.habit.domain.workout.Exercise>,
    onSwap: (String) -> Unit,
    recovery: com.nathancameron.habit.domain.workout.RecoveryNote? = null,
    date: java.time.LocalDate = java.time.LocalDate.now(),
    onRemove: (() -> Unit)? = null,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMove: (Int) -> Unit = {},
    onReplace: (() -> Unit)? = null,
    next: EntryState? = null,
    previous: EntryState? = null,
    onSuperset: () -> Unit = {},
    onRest: () -> Unit,
) {
    var showingWhy by remember { mutableStateOf(false) }
    if (showingWhy) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showingWhy = false },
            title = { Text("Why these targets") },
            text = { Text(entry.planned.why) },
            confirmButton = { TextButton(onClick = { showingWhy = false }) { Text("Got it") } },
        )
    }
    val pairedFromPrevious = previous?.supersetWithNext == true
    val pairedWithNext = entry.supersetWithNext && next != null
    var choosingSwap by remember { mutableStateOf(false) }
    if (choosingSwap) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { choosingSwap = false },
            title = { Text("Swap ${entry.planned.exercise.name} for…") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Just for this workout. Your plan stays the same.", style = MaterialTheme.typography.bodySmall)
                    swaps.forEach { ex ->
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onSwap(ex.id); choosingSwap = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(ex.name, fontWeight = FontWeight.Bold)
                                ExerciseGuides.forExercise(ex.id)?.let { Text(it.type, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingSwap = false }) { Text("Keep this one") } },
        )
    }
    val p = entry.planned
    val level = p.exercise.level(p.level)
    val unit = if (p.exercise.measure == Measure.SECONDS) "s" else "reps"
    val step = if (p.exercise.measure == Measure.SECONDS) 5 else 1

    if (entry.status != null) {
        // Logged: fold down to a summary line so the next exercise is easy to find.
        Block(if (entry.status == com.nathancameron.habit.domain.workout.ExerciseStatus.DONE) Blocks.mint else Blocks.neutral, padding = 12.dp) {
            LoggedSummary(entry, onRemove)
        }
        return
    }
    Block(Blocks.neutral) {
        Column {
            val guide = ExerciseGuides.forExercise(p.exercise.id)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.exercise.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (entry.added) Text("Added", style = MaterialTheme.typography.labelMedium, color = mutedText)
                ExerciseMenu(
                    p.exercise.name, canMoveUp, canMoveDown, onMove, onReplace, onRemove,
                    superset = next?.takeIf {
                        com.nathancameron.habit.domain.workout.Supersets.canPair(p.exercise.id, it.planned.exercise.id) && !pairedFromPrevious
                    }?.let { n -> (if (entry.supersetWithNext) "Stop the superset" else "Superset with ${n.planned.exercise.name}") to onSuperset },
                )
            }
            when {
                pairedWithNext -> Text(
                    "Superset with ${next!!.planned.exercise.name}: do a set of this, then a set of that, then rest.",
                    style = MaterialTheme.typography.labelLarge, color = Accent.violet,
                )
                pairedFromPrevious -> Text(
                    "Superset with ${previous!!.planned.exercise.name}: rest after each pair.",
                    style = MaterialTheme.typography.labelLarge, color = Accent.violet,
                )
            }
            if (p.cautions.isNotEmpty()) {
                Text(
                    "Looking after your " + p.cautions.joinToString(" and ") { it.label.lowercase() } +
                        ": slow reps, a range that feels comfortable, and stop at pain 6.",
                    style = MaterialTheme.typography.bodySmall, color = Accent.coral,
                )
            }
            RecoveryLine(recovery, date)
            LastTimeLine(entry)
            guide?.let { Text(it.type, style = MaterialTheme.typography.labelMedium, color = mutedText) }
            if (!p.isCustom) {
                Text("Level ${p.level} of ${p.exercise.maxLevel}: ${level.name}", style = MaterialTheme.typography.labelLarge, color = Accent.violet)
                Text(level.cue, style = MaterialTheme.typography.bodySmall)
                p.exercise.jointNote?.let {
                    Text("Joint note: $it", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                }
                Text(
                    "Aim for ${level.min} to ${level.max} $unit, ${p.sets} sets" + if (p.exercise.perSide) " (log your weaker side)" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (p.why.isNotBlank()) {
                    TextButton(onClick = { showingWhy = true }, contentPadding = PaddingValues(0.dp)) { Text("Why these targets?") }
                }
            }
            Text("Rest ${formatRest(restSeconds)} between sets", style = MaterialTheme.typography.labelLarge)
            guide?.let { HowToSection(it, p.exercise.id) }
            if (swaps.isNotEmpty()) {
                TextButton(onClick = { choosingSwap = true }) { Text("Swap exercise (no kit, no space, sore joint)") }
            }
            if (FormSpecs.forExercise(p.exercise.id) != null) {
                androidx.compose.material3.FilledTonalButton(onClick = onFormCheck, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Check my form with the camera") }
            }
            if (entry.formScores.isNotEmpty()) {
                Text(
                    "Form: " + entry.formScores.entries.sortedBy { it.key }.joinToString("  ") { (i, sc) -> "set ${i + 1}: $sc" },
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Accent.violet,
                )
            }
            Spacer(Modifier.height(8.dp))

            entry.values.forEachIndexed { i, value ->
                val type = entry.types.getOrNull(i) ?: com.nathancameron.habit.domain.workout.SetType.WORKING
                val working = entry.types.take(i + 1).count { it == com.nathancameron.habit.domain.workout.SetType.WORKING }
                val label = if (type == com.nathancameron.habit.domain.workout.SetType.WORKING) "Set $working" else type.short
                SetStepper(
                    label = label,
                    value = value,
                    unit = unit,
                    onChange = { entry.values[i] = (value + it * step).coerceAtLeast(0) },
                    trailing = { SetWeightButton(entry, i) },
                )
                if (type != com.nathancameron.habit.domain.workout.SetType.WORKING) {
                    TextButton(onClick = { entry.removeSet(i) }) { Text("Remove this ${type.label.lowercase()}") }
                }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.types.none { it == com.nathancameron.habit.domain.workout.SetType.WARM_UP }) {
                    TextButton(onClick = entry::addWarmUp) { Text("Add warm-up set") }
                }
                TextButton(onClick = entry::addDropSet) { Text("Add drop set") }
            }
            Text(
                "Warm-up and drop sets are logged but don't count toward levelling up.",
                style = MaterialTheme.typography.bodySmall, color = mutedText,
            )
            if (pairedWithNext) {
                Text("No rest here: go straight to ${next!!.planned.exercise.name}.", style = MaterialTheme.typography.bodySmall, color = mutedText)
            } else {
                androidx.compose.material3.OutlinedButton(onClick = onRest, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(if (pairedFromPrevious) "Start ${formatRest(restSeconds)} rest after the pair" else "Start ${formatRest(restSeconds)} rest")
                }
            }

            Spacer(Modifier.height(8.dp))
            EffortAndPain(
                effort = entry.effort,
                onEffort = { entry.effort = it },
                pain = entry.pain,
                onPain = { entry.pain = it },
            )
            Spacer(Modifier.height(8.dp))
            StatusActions(entry)
        }
    }
}

/** − value + stepper; shared with the history edit dialog. */
@Composable
fun SetStepper(
    label: String,
    value: Int,
    unit: String,
    onChange: (delta: Int) -> Unit,
    trailing: @Composable () -> Unit = {},
    /** Overrides the "value unit" readout (e.g. "8.5 kg"). */
    display: String? = null,
) {
    // With large text the readout and the weight button move to their own line rather than wrap.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
    val readout = display ?: "$value $unit".trim()
    Column {
        if (large) Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clearAndSetSemantics {})
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!large) Text(label, Modifier.width(72.dp).clearAndSetSemantics {})
            FilledTonalButton(onClick = { onChange(-1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp).semantics { contentDescription = "Less, $label" }) {
                Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
            }
            Text(
                readout,
                Modifier.widthIn(min = 76.dp).padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$label: $readout" },
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 1,
            )
            FilledTonalButton(onClick = { onChange(1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp).semantics { contentDescription = "More, $label" }) {
                Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
            }
            if (!large) trailing()
        }
        if (large) trailing()
    }
}

/** Effort chips and the joint-pain tick; shared with the history edit dialog. */
@Composable
fun EffortAndPain(effort: Effort, onEffort: (Effort) -> Unit, pain: Int, onPain: (Int) -> Unit) {
    Text("How did it feel?", style = MaterialTheme.typography.labelLarge)
    Text("Easy: 3 or more reps left. Good: about 2 left. Grind: 0 or 1 left.", style = MaterialTheme.typography.bodySmall, color = mutedText)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Effort.EASY to "Easy", Effort.GOOD to "Good", Effort.HARD to "Grind").forEach { (e, label) ->
            FilterChip(selected = effort == e, onClick = { onEffort(e) }, label = { Text(label) })
        }
    }
    PainPicker(pain, onPain)
}

/** Joint pain 0–10 with traffic-light advice. Muscle burn doesn't count. */
@Composable
fun PainPicker(pain: Int, onPain: (Int) -> Unit) {
    val zone = com.nathancameron.habit.domain.workout.PainScale.zone(pain)
    Spacer(Modifier.height(8.dp))
    Text("Joint pain, 0 to 10", style = MaterialTheme.typography.labelLarge)
    Text("Pain in the joint itself, not muscle burn. 0 is none.", style = MaterialTheme.typography.bodySmall, color = mutedText)
    androidx.compose.material3.Slider(
        value = pain.toFloat(),
        onValueChange = { onPain(it.toInt()) },
        valueRange = 0f..10f,
        steps = 9,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "Joint pain"
            stateDescription = "$pain of 10, ${zone.label.lowercase()}"
        },
    )
    if (pain > 0) {
        val colors = when (zone) {
            com.nathancameron.habit.domain.workout.PainZone.GREEN -> Blocks.mint
            com.nathancameron.habit.domain.workout.PainZone.AMBER -> Blocks.sun
            com.nathancameron.habit.domain.workout.PainZone.RED -> Blocks.coral
        }
        Block(colors, padding = 12.dp, modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Column {
                Text("$pain of 10: ${zone.label}", fontWeight = FontWeight.Bold)
                Text(zone.advice, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OutcomeDialog(outcome: SessionOutcome, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { Button(onClick = onClose) { Text("Nice") } },
        title = { Text("+${outcome.xp} XP", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    outcome.multiplier >= 2.0 -> Text("Welcome back! Comeback bonus: double XP for this session.", color = Accent.coral, fontWeight = FontWeight.Bold)
                    outcome.multiplier > 1.0 -> Text("Streak bonus ×${"%.2f".format(outcome.multiplier)}", color = Accent.coral)
                }
                if (outcome.records.isNotEmpty()) {
                    Block(Blocks.sun, padding = 12.dp) {
                        Column {
                            Text(
                                if (outcome.records.size == 1) "New personal record" else "${outcome.records.size} new personal records",
                                fontWeight = FontWeight.Bold,
                            )
                            outcome.records.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                outcome.outcomes.forEach { o ->
                    val advice = o.advice ?: return@forEach
                    val icon = when (advice) {
                        is Advice.LevelUp -> "⬆️"
                        is Advice.LevelDown -> "⬇️"
                        is Advice.Hold -> "➡️"
                    }
                    Text(
                        "$icon ${o.exercise.name}: ${advice.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (advice is Advice.LevelUp) Mint else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    )
}


private fun formatRest(seconds: Int): String =
    if (seconds % 60 == 0) "${seconds / 60} min" else if (seconds > 60) "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else "${seconds}s"

/** A clear button that expands the demo and full guide in place (the workout stays on screen). */
@Composable
private fun HowToSection(guide: ExerciseGuide, exerciseId: String) {
    var open by remember { mutableStateOf(false) }
    FilledTonalButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) {
        Text(if (open) "Hide how-to" else "How to do it, with form tips")
    }
    if (open) {
        Demos.forExercise(exerciseId)?.let { DemoView(it, "Animated demo of the exercise. Tap to pause.", height = 150.dp) }
        GuideContent(guide, compact = true)
    }
}
