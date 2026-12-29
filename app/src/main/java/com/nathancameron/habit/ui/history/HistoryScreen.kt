package com.nathancameron.habit.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.data.LoggedExercise
import com.nathancameron.habit.data.SessionDetail
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.sessionEmoji
import com.nathancameron.habit.ui.session.EffortAndPain
import com.nathancameron.habit.ui.session.SetStepper
import com.nathancameron.habit.ui.theme.Mint
import java.time.format.DateTimeFormatter

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
fun HistoryScreen(
    repo: WorkoutRepository,
    service: WorkoutService,
    onLogSession: (templateId: String) -> Unit,
    onBack: () -> Unit,
) {
    val vm: HistoryViewModel = viewModel(factory = viewModelFactory { initializer { HistoryViewModel(repo, service) } })
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val walkDates by vm.walkDates.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<LoggedExercise?>(null) }
    var deleting by remember { mutableStateOf<SessionDetail?>(null) }
    var choosingTemplate by remember { mutableStateOf(false) }

    Scaffold { padding ->
        val list = sessions
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("History", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onBack) { Text("Done") }
                }
            }
            item { WalkStrip(vm.loggableDates, walkDates, vm::setWalk) }
            item {
                OutlinedButton(onClick = { choosingTemplate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Backfill a past session")
                }
            }
            if (list.isEmpty()) {
                item { Text("Nothing logged yet. Your first session will show up here.") }
            }
            items(list, key = { it.session.id }) { detail ->
                SessionCard(detail, onEdit = { editing = it }, onDelete = { deleting = detail })
            }
        }
    }

    editing?.let { log ->
        EditExerciseDialog(
            log = log,
            onDismiss = { editing = null },
            onSave = { values, effort, pain ->
                vm.saveEdit(log.id, values, effort, pain)
                editing = null
            },
        )
    }

    deleting?.let { detail ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this session?") },
            text = { Text("Its ${detail.session.xp} XP comes off your total and levels are recalculated.") },
            confirmButton = {
                Button(onClick = {
                    vm.delete(detail.session.id)
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } },
        )
    }

    if (choosingTemplate) {
        AlertDialog(
            onDismissRequest = { choosingTemplate = false },
            title = { Text("Which session?") },
            text = {
                Column {
                    Text("Pick it, then choose the date at the top of the session screen.", style = MaterialTheme.typography.bodySmall)
                    (listOf(Program.sessionA, Program.sessionB) + Program.keepers).forEach { t ->
                        TextButton(onClick = {
                            choosingTemplate = false
                            onLogSession(t.id)
                        }) { Text(t.name) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingTemplate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WalkStrip(
    dates: List<java.time.LocalDate>,
    walked: Set<java.time.LocalDate>,
    onToggle: (java.time.LocalDate, Boolean) -> Unit,
) {
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp)) {
            Text("🐕 Dog walks: tap a day to tick it", fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(top = 8.dp)) {
                items(dates) { d ->
                    val done = d in walked
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (done) Mint else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onToggle(d, !done) },
                            contentAlignment = Alignment.Center,
                        ) { Text(d.dayOfMonth.toString(), fontWeight = FontWeight.Bold) }
                        Text(d.dayOfWeek.name.take(2), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(detail: SessionDetail, onEdit: (LoggedExercise) -> Unit, onDelete: () -> Unit) {
    val s = detail.session
    val name = Program.allTemplates[s.templateId]?.name ?: s.templateId
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sessionEmoji(s.kind) + " " + name, fontWeight = FontWeight.Bold)
                    Text("${s.date.format(DAY)}, +${s.xp} XP", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
            detail.exercises.forEach { e ->
                val ex = Program.exercises[e.exerciseId]
                val unit = if ((e.customMeasure ?: ex?.measure) == Measure.SECONDS) "s" else ""
                val level = if (e.customName != null) "" else " L${e.level}"
                val line = if (e.status == com.nathancameron.habit.domain.workout.ExerciseStatus.SKIPPED) {
                    "${e.displayName}: couldn't do it (${e.skipReason?.label?.lowercase() ?: "no reason"})"
                } else {
                    "${e.displayName}$level: ${e.setValues.joinToString("/") { "$it$unit" }}" +
                        (e.weightKg?.let { " at ${com.nathancameron.habit.ui.session.formatKg(it)} kg" } ?: "") +
                        ", ${e.effort.name.lowercase()}" +
                        (if (e.status == com.nathancameron.habit.domain.workout.ExerciseStatus.MISSED) ", fell short" else "") +
                        if (e.jointPain) ", joint pain" else ""
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onEdit(e) }) { Text("Edit") }
                }
            }
        }
    }
}

@Composable
private fun EditExerciseDialog(
    log: LoggedExercise,
    onDismiss: () -> Unit,
    onSave: (List<Int>, Effort, Boolean) -> Unit,
) {
    val exercise = Program.exercises[log.exerciseId]
    val seconds = exercise?.measure == Measure.SECONDS
    val step = if (seconds) 5 else 1
    val values = remember(log.id) { mutableStateListOf<Int>().apply { addAll(log.setValues) } }
    var effort by remember(log.id) { mutableStateOf(log.effort) }
    var pain by remember(log.id) { mutableStateOf(log.jointPain) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${exercise?.name ?: log.exerciseId}") },
        text = {
            Column {
                values.forEachIndexed { i, v ->
                    SetStepper(
                        label = "Set ${i + 1}",
                        value = v,
                        unit = if (seconds) "s" else "reps",
                        onChange = { values[i] = (v + it * step).coerceAtLeast(0) },
                    )
                }
                EffortAndPain(effort, { effort = it }, pain, { pain = it })
            }
        },
        confirmButton = { Button(onClick = { onSave(values.toList(), effort, pain) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
