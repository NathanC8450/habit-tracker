package com.nathancameron.habit.ui.library

import com.nathancameron.habit.domain.workout.Demos
import com.nathancameron.habit.ui.form.FormCheckScreen
import com.nathancameron.habit.domain.form.FormSpecs
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.CatalogEntry
import com.nathancameron.habit.domain.workout.ExerciseCatalog
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.SessionTemplate
import com.nathancameron.habit.ui.theme.Accent
import com.nathancameron.habit.ui.theme.AppTextField

/**
 * Every exercise with its guide. Opens on [initialExerciseId] when given (e.g. from Progress or a
 * workout); back from an exercise page returns to the list, back from the list leaves.
 */
@Composable
fun ExerciseLibraryScreen(
    repo: WorkoutRepository,
    service: WorkoutService,
    initialExerciseId: String?,
    onBack: () -> Unit,
    /** Opens an "extra exercises" log with this exercise added. */
    onLog: (String) -> Unit = {},
) {
    val levels by repo.observeLevels().collectAsStateWithLifecycle(initialValue = emptyMap())
    val tonight by produceState<SessionTemplate?>(initialValue = null) { value = service.tonight().template }
    val entries = remember(levels) { ExerciseCatalog.entries(levels) }
    var selectedId by rememberSaveable { mutableStateOf(initialExerciseId) }
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var lessonId by rememberSaveable { mutableStateOf<String?>(null) }
    val lesson = lessonId?.let { com.nathancameron.habit.domain.workout.Lessons.byId(it) }
    BackHandler(enabled = lesson != null) { lessonId = null }

    val selected = entries.firstOrNull { it.exercise.id == selectedId }
    var practising by remember { mutableStateOf<String?>(null) }
    practising?.let { id ->
        FormSpecs.forExercise(id)?.let { spec ->
            FormCheckScreen(spec = spec, sets = 0, firstUncheckedSet = 0, onResult = {}, onClose = { practising = null })
            return
        }
    }
    // Opened straight onto an exercise → back leaves; opened from the list → back returns to it.
    BackHandler(enabled = selected != null && initialExerciseId == null) { selectedId = null }

    Scaffold { padding ->
        if (lesson != null) {
            LessonDetail(lesson, Modifier.padding(padding)) { lessonId = null }
            return@Scaffold
        }
        if (selected != null) {
            val progress by androidx.compose.runtime.produceState(emptyList<com.nathancameron.habit.domain.workout.ProgressPoint>(), selected.exercise.id) {
                repo.observeSessionDetails().collect { details ->
                    value = com.nathancameron.habit.domain.workout.ExerciseProgress.points(
                        details.flatMap { d -> d.exercises.filter { it.exerciseId == selected.exercise.id }.map { d.session.date to it.toResult() } },
                    )
                }
            }
            ExerciseDetail(selected, Modifier.padding(padding), progress, onPractise = { practising = selected.exercise.id }, onLog = { onLog(selected.exercise.id) }) {
                if (initialExerciseId == null) selectedId = null else onBack()
            }
            return@Scaffold
        }
        val filtering = query.isNotBlank() || group != null
        val results = ExerciseCatalog.filter(entries, query, group)
        val tonightEntries = ExerciseCatalog.forTemplate(entries, tonight)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Back") }
                Text("Exercise library", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text("How to do every exercise, with your current level on each.", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                AppTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("Search, e.g. triceps or 20 kg") }, modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("All") }) }
                    items(MuscleGroup.values().toList()) { g ->
                        FilterChip(selected = group == g, onClick = { group = if (group == g) null else g }, label = { Text("${g.emoji} ${g.label}") })
                    }
                }
            }
            if (!filtering && tonightEntries.isNotEmpty()) {
                item { SectionTitle("Tonight: ${tonight?.let(ExerciseCatalog::shortName) ?: ""}") }
                items(tonightEntries, key = { "tonight-" + it.exercise.id }) { ExerciseRow(it) { selectedId = it.exercise.id } }
            }
            if (!filtering) {
                item { SectionTitle("Learn the basics") }
                items(com.nathancameron.habit.domain.workout.Lessons.ALL, key = { "lesson-" + it.id }) { l ->
                    LessonRow(l) { lessonId = l.id }
                }
            }
            if (filtering) {
                item { SectionTitle(if (results.isEmpty()) "No exercises match. Try another word." else "${results.size} exercises") }
                items(results, key = { "r-" + it.exercise.id }) { ExerciseRow(it) { selectedId = it.exercise.id } }
            } else {
                MuscleGroup.values().forEach { g ->
                    val inGroup = results.filter { it.group == g }
                    if (inGroup.isNotEmpty()) {
                        item(key = "h-${g.name}") { SectionTitle("${g.emoji} ${g.label}") }
                        items(inGroup, key = { "g-" + it.exercise.id }) { ExerciseRow(it) { selectedId = it.exercise.id } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun ExerciseRow(c: CatalogEntry, onOpen: () -> Unit) {
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).clickable(onClickLabel = "Open guide", onClick = onOpen), padding = 0.dp) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.exercise.name, fontWeight = FontWeight.Bold)
                c.guide?.let { Text(it.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(c.usedIn.joinToString(", ", prefix = "In ") { ExerciseCatalog.shortName(it) }, style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Level ${c.level}/${c.exercise.maxLevel}", fontWeight = FontWeight.Black, color = Accent.violet)
                Text("Guide ›", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun ExerciseDetail(c: CatalogEntry, modifier: Modifier, progress: List<com.nathancameron.habit.domain.workout.ProgressPoint>, onPractise: () -> Unit, onLog: () -> Unit, onBack: () -> Unit) {
    val e = c.exercise
    val unit = if (e.measure == Measure.SECONDS) "s" else " reps"
    val rest = Program.restSecondsFor(SessionKind.MAIN, e.id)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Back") }
            Text(e.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            c.guide?.let { Text(it.type, style = MaterialTheme.typography.titleSmall, color = Accent.coral, fontWeight = FontWeight.Bold) }
        }
        Demos.forExercise(e.id)?.let { demo ->
            item {
                DemoView(demo, "Animated demo of ${e.name}. Tap to pause.", height = 220.dp)
                Text("Moving at the real tempo. The coral dot marks the joint doing the work. Tap to pause.", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.violet, padding = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val now = e.level(c.level)
                    Text("You're on level ${c.level} of ${e.maxLevel}", fontWeight = FontWeight.Black)
                    Text(now.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${now.cue}. ${now.min} to ${now.max}$unit, ${e.sets} sets")
                    Text(
                        "Rest ${if (rest % 60 == 0) "${rest / 60} min" else "${rest}s"} between sets" + if (e.perSide) ", log your weaker side" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item { ProgressChart(progress, e.measure) }
        item {
            androidx.compose.material3.Button(onClick = onLog, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Log this exercise", fontWeight = FontWeight.Bold)
            }
            Text("Did it outside a session? Log it here; it counts as an extra.", style = MaterialTheme.typography.bodySmall)
        }
        if (FormSpecs.forExercise(e.id) != null) {
            item {
                androidx.compose.material3.FilledTonalButton(onClick = onPractise, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Practise with the camera form check", fontWeight = FontWeight.Bold)
                }
                Text(
                    "Prop your phone side-on; the camera counts reps and scores your form. Nothing is recorded.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        e.jointNote?.let { note -> item { Text("Joint note: $note", style = MaterialTheme.typography.bodyMedium) } }
        c.guide?.let { g -> item { com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) { Box(Modifier.padding(16.dp)) { GuideContent(g) } } } }
        item {
            com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Level ladder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "When every set reaches the top of the range and it felt Easy or Good, you move up. Joint pain moves you down.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    e.levels.forEach { l ->
                        val current = l.number == c.level
                        val done = l.number < c.level
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (done) "✓" else l.number.toString(), fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp),
                                color = if (done) Accent.mint else MaterialTheme.colorScheme.onSurface)
                            Column(Modifier.weight(1f)) {
                                Text(l.name, fontWeight = if (current) FontWeight.Black else FontWeight.SemiBold)
                                Text("${l.cue}. ${l.min} to ${l.max}$unit", style = MaterialTheme.typography.bodySmall)
                            }
                            if (current) Text("You", fontWeight = FontWeight.Black, color = Accent.violet)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { c.level.toFloat() / e.maxLevel },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
        item {
            Text(
                "Used in: " + c.usedIn.joinToString { ExerciseCatalog.shortName(it) },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
