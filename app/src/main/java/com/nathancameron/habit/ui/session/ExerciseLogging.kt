package com.nathancameron.habit.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.workout.ExerciseCatalog
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.Recovery
import com.nathancameron.habit.domain.workout.RecoveryNote
import com.nathancameron.habit.domain.workout.SkipReason
import com.nathancameron.habit.ui.theme.Accent
import com.nathancameron.habit.ui.theme.AppTextField
import com.nathancameron.habit.ui.theme.mutedText
import java.time.LocalDate

/** Done / Fell short / Couldn't do it, at the bottom of an open exercise. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusActions(entry: EntryState) {
    val view = LocalView.current
    var choosingReason by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                entry.markDone()
                view.performHapticFeedback(
                    if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM
                    else android.view.HapticFeedbackConstants.VIRTUAL_KEY,
                )
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Done: log these sets", style = MaterialTheme.typography.titleSmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { entry.status = ExerciseStatus.MISSED; entry.skipReason = null },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text("Fell short") }
            OutlinedButton(onClick = { choosingReason = !choosingReason }, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Couldn't do it")
            }
        }
        if (choosingReason) {
            Text("What stopped you?", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkipReason.values().forEach { r ->
                    FilterChip(selected = false, onClick = { entry.markSkipped(r); choosingReason = false }, label = { Text(r.label) })
                }
            }
            Text(
                "Joint pain steps this exercise down a level for next time. The other reasons leave your level alone.",
                style = MaterialTheme.typography.bodySmall, color = mutedText,
            )
        }
    }
}

/** A logged exercise folds down to one line, so the next one is easy to find. */
@Composable
fun LoggedSummary(entry: EntryState, onRemove: (() -> Unit)?) {
    val p = entry.planned
    val unit = if (p.exercise.measure == Measure.SECONDS) "s" else " reps"
    val status = entry.status ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.exercise.name, style = MaterialTheme.typography.titleSmall)
            val line = when (status) {
                ExerciseStatus.SKIPPED -> "Couldn't do it: ${entry.skipReason?.label?.lowercase() ?: "no reason given"}"
                else -> "${status.label}: " + entry.values.joinToString(", ") { "$it" } + unit + weightText(entry.weights)
            }
            Text(
                line, style = MaterialTheme.typography.bodySmall,
                color = when (status) {
                    ExerciseStatus.DONE -> Accent.mint
                    ExerciseStatus.MISSED -> Accent.sun
                    ExerciseStatus.SKIPPED -> mutedText
                },
            )
        }
        TextButton(onClick = entry::reopen) { Text("Change") }
        onRemove?.let { TextButton(onClick = it) { Text("Remove") } }
    }
}

/** "Last time: 10, 10, 9 reps at 8 kg" so you know what to beat. */
@Composable
fun LastTimeLine(entry: EntryState) {
    val last = entry.planned.last ?: return
    if (last.values.isEmpty()) return
    val unit = if (entry.planned.exercise.measure == Measure.SECONDS) " s" else " reps"
    val kg = last.weights.filterNotNull().distinct()
    val weight = when {
        kg.isEmpty() -> ""
        kg.size == 1 -> " at ${formatKg(kg.first())} kg"
        else -> " at " + last.weights.joinToString(", ") { it?.let(::formatKg) ?: "0" } + " kg"
    }
    val levelNote = if (!entry.planned.isCustom && last.level != entry.planned.level) " (level ${last.level})" else ""
    Text(
        "Last time: " + last.values.joinToString(", ") + unit + weight + levelNote,
        style = MaterialTheme.typography.bodySmall, color = Accent.violet,
    )
}

/** The weight button at the end of each set row: "8 kg", or "Add kg" for bodyweight sets. */
@Composable
fun SetWeightButton(entry: EntryState, index: Int) {
    var editing by remember { mutableStateOf(false) }
    val kg = entry.weights.getOrNull(index)
    TextButton(
        onClick = { editing = true },
        modifier = Modifier.heightIn(min = 48.dp).semantics {
            contentDescription = if (kg == null) "Add weight for set ${index + 1}" else "Set ${index + 1} weight, ${formatKg(kg)} kilograms. Change"
        },
    ) { Text(kg?.let { "${formatKg(it)} kg" } ?: "Add kg") }
    if (editing) {
        WeightDialog(
            title = "Set ${index + 1} weight",
            initial = kg ?: entry.weightKg ?: 8.0,
            showApplyToRest = index < entry.weights.lastIndex,
            owned = entry.planned.ownedKg,
            onSave = { w, rest -> entry.setWeight(index, w, rest); editing = false },
            onDismiss = { editing = false },
        )
    }
}

/** Stepper for one set's weight, per dumbbell: half kilos, or between the dumbbells you own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeightDialog(
    title: String,
    initial: Double,
    showApplyToRest: Boolean,
    onSave: (kg: Double?, applyToRest: Boolean) -> Unit,
    onDismiss: () -> Unit,
    /** Owned dumbbells: − and + step between these, and each is one tap away. */
    owned: List<Double> = emptyList(),
) {
    var w by remember { mutableStateOf(initial) }
    var rest by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SetStepper(
                    label = "Weight", value = 0, unit = "",
                    onChange = { d -> w = com.nathancameron.habit.domain.workout.Dumbbells.step(w, owned, up = d > 0) },
                    display = "${formatKg(w)} kg",
                )
                if (owned.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        owned.forEach { kg -> FilterChip(selected = w == kg, onClick = { w = kg }, label = { Text("${formatKg(kg)} kg") }) }
                    }
                }
                Text("Per dumbbell, or the total for one bar or kettlebell.", style = MaterialTheme.typography.bodySmall, color = mutedText)
                if (showApplyToRest) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.heightIn(min = 48.dp).toggleable(rest, role = Role.Checkbox) { rest = it },
                    ) {
                        Checkbox(checked = rest, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Use for the remaining sets too")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(w, rest && showApplyToRest) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave(null, rest && showApplyToRest) }) { Text("No weight") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Move, replace or remove an exercise mid-workout. */
@Composable
fun ExerciseMenu(
    name: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onReplace: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    superset: Pair<String, () -> Unit>? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "More options for $name" }) { Text("More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (canMoveUp) DropdownMenuItem(text = { Text("Move up") }, onClick = { open = false; onMove(-1) })
            if (canMoveDown) DropdownMenuItem(text = { Text("Move down") }, onClick = { open = false; onMove(1) })
            superset?.let { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() }) }
            onReplace?.let { DropdownMenuItem(text = { Text("Replace with another exercise") }, onClick = { open = false; it() }) }
            onRemove?.let { DropdownMenuItem(text = { Text("Remove") }, onClick = { open = false; it() }) }
        }
    }
}

/** " at 8 kg", or " at 8, 8, 10 kg" when sets differ; empty with no weights. */
fun weightText(weights: List<Double?>): String {
    val kg = weights.filterNotNull().distinct()
    return when {
        kg.isEmpty() -> ""
        kg.size == 1 && weights.all { it != null } -> " at ${formatKg(kg.first())} kg"
        else -> " at " + weights.joinToString(", ") { it?.let(::formatKg) ?: "0" } + " kg"
    }
}

fun formatKg(kg: Double): String = if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(kg)

/** One line of recovery advice, shown on an exercise or in the picker. */
@Composable
fun RecoveryLine(note: RecoveryNote?, date: LocalDate) {
    note ?: return
    Text("Heads up: " + Recovery.describe(note, date), style = MaterialTheme.typography.bodySmall, color = Accent.coral)
}

/** Pick a program exercise, or describe something else. Recovery notes show next to each group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExerciseSheet(
    recovery: (MuscleGroup) -> RecoveryNote?,
    date: LocalDate,
    onPick: (String) -> Unit,
    onCustom: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Name of the exercise being replaced, or null when adding. */
    replacing: String? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Text(replacing?.let { "Replace $it with" } ?: "Add an exercise", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (replacing != null) "Just for this workout. Your plan stays the same." else "Did something instead of, or as well as, the plan? Add it here.",
                    style = MaterialTheme.typography.bodySmall, color = mutedText,
                )
                Spacer(Modifier.height(8.dp))
                onCustom?.let { Button(onClick = it, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Something not on this list") } }
            }
            MuscleGroup.values().forEach { group ->
                item {
                    Spacer(Modifier.height(12.dp))
                    Text(group.label, style = MaterialTheme.typography.titleMedium)
                    RecoveryLine(recovery(group), date)
                }
                items(Program.exercises.values.filter { ExerciseCatalog.groupOf(it.id) == group }.toList(), key = { it.id }) { e ->
                    TextButton(onClick = { onPick(e.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(e.name, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/** An exercise that isn't in the program: name, muscle group, sets × reps (or seconds), weight. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomExerciseDialog(
    onAdd: (name: String, group: MuscleGroup, measure: Measure, sets: Int, target: Int, weightKg: Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    var measure by remember { mutableStateOf(Measure.REPS) }
    var sets by remember { mutableIntStateOf(3) }
    var target by remember { mutableIntStateOf(10) }
    var weight by remember { mutableStateOf<Double?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun submit() {
        when {
            name.isBlank() -> error = "Give it a name, like \"Pull-ups\""
            group == null -> error = "Pick the muscle group it worked most"
            else -> onAdd(name.trim(), group!!, measure, sets, target, weight)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add your own exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    value = name, onValueChange = { name = it.take(40); error = null },
                    label = { Text("Exercise") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                )
                Text("Worked mostly", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MuscleGroup.values().forEach { g ->
                        FilterChip(selected = group == g, onClick = { group = g; error = null }, label = { Text(g.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = measure == Measure.REPS, onClick = { measure = Measure.REPS; target = 10 }, label = { Text("Reps") })
                    FilterChip(selected = measure == Measure.SECONDS, onClick = { measure = Measure.SECONDS; target = 30 }, label = { Text("Timed") })
                }
                SetStepper("Sets", sets, "", onChange = { sets = (sets + it).coerceIn(1, 10) })
                val step = if (measure == Measure.SECONDS) 5 else 1
                SetStepper(if (measure == Measure.SECONDS) "Seconds" else "Reps", target, "", onChange = { target = (target + it * step).coerceIn(1, 600) })
                val w = weight
                if (w == null) TextButton(onClick = { weight = 8.0 }) { Text("Add weight used") }
                else SetStepper("Weight", 0, "", onChange = { d -> weight = (w + d * 0.5).coerceIn(0.5, 200.0) }, display = "${formatKg(w)} kg")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { Button(onClick = ::submit) { Text("Add exercise") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Shown when you finish with exercises still unmarked. */
@Composable
fun UnmarkedDialog(count: Int, onDone: () -> Unit, onSkipped: () -> Unit, onKeepGoing: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepGoing,
        title = { Text("$count exercise${if (count == 1) "" else "s"} not marked") },
        text = { Text("Did you do ${if (count == 1) "it" else "them"} with the reps shown, or not get to ${if (count == 1) "it" else "them"}?") },
        confirmButton = { Button(onClick = onDone) { Text("Did them, save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onKeepGoing) { Text("Keep going") }
                TextButton(onClick = onSkipped) { Text("Didn't get to them") }
            }
        },
    )
}
