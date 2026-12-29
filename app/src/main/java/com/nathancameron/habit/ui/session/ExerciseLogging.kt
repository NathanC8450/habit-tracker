package com.nathancameron.habit.ui.session

import androidx.compose.foundation.layout.Arrangement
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
                else -> "${status.label}: " + entry.values.joinToString(", ") { "$it" } + unit +
                    (entry.weightKg?.let { " at ${formatKg(it)} kg" } ?: "")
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

/** Weight per dumbbell, in half-kilo steps. Bodyweight exercises can add one if you held something. */
@Composable
fun WeightRow(entry: EntryState) {
    val w = entry.weightKg
    if (w == null) {
        TextButton(onClick = { entry.weightKg = 8.0 }) { Text("Add weight used") }
        return
    }
    SetStepper(
        label = "Weight",
        value = 0, // unused: the label below shows the real value
        unit = "",
        onChange = { d -> entry.weightKg = (w + d * 0.5).coerceIn(0.5, 200.0) },
        display = "${formatKg(w)} kg",
        trailing = { TextButton(onClick = { entry.weightKg = null }) { Text("None") } },
    )
    Text("Per dumbbell. Used a different weight from the plan? Log what you actually lifted.", style = MaterialTheme.typography.bodySmall, color = mutedText)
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
    onCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Text("Add an exercise", style = MaterialTheme.typography.titleLarge)
                Text("Did something instead of, or as well as, the plan? Add it here.", style = MaterialTheme.typography.bodySmall, color = mutedText)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onCustom, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Something not on this list") }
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
