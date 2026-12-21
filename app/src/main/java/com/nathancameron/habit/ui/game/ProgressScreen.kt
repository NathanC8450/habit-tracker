package com.nathancameron.habit.ui.game

import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.game.StrengthReport
import androidx.compose.foundation.clickable
import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nathancameron.habit.domain.game.ExerciseInsight
import com.nathancameron.habit.domain.game.HabitRate
import com.nathancameron.habit.domain.game.Insights
import com.nathancameron.habit.domain.game.InsightsCalc
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.WeekRules
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import com.nathancameron.habit.ui.theme.Sun
import com.nathancameron.habit.ui.theme.Violet
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val Ice = Color(0xFF8ED1FC)
private val DayMonth = DateTimeFormatter.ofPattern("d MMM")
private val MOOD_EMOJI = listOf("😣", "😕", "😐", "🙂", "😄")

@Composable
fun ProgressScreen(gameVm: GameViewModel, onOpenExercise: (String) -> Unit) {
    val insightsState by gameVm.insights.collectAsStateWithLifecycle()
    val gameState by gameVm.state.collectAsStateWithLifecycle()
    val i = insightsState
    val today = gameState?.today ?: LocalDate.now()
    if (i == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Progress", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black) }
        i.strength?.let { s -> item { StrengthCard(s) } }
        item { Section("Showing up · last ${InsightsCalc.HEATMAP_WEEKS} weeks") { Heatmap(i, today) } }
        item { Section("XP per week") { WeeklyXpBars(i.weeklyXp, today) } }
        if (i.moods.isNotEmpty()) item { Section("Mood (recent check-ins)") { Moods(i.moods) } }
        item {
            Section("Habits · last ${InsightsCalc.HABIT_WINDOW_DAYS} days") {
                if (i.habitRates.isEmpty()) Text("No habits yet.", style = MaterialTheme.typography.bodySmall)
                i.habitRates.forEach { HabitRateRow(it) }
            }
        }
        item {
            Text("Exercises", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            Text("Tap an exercise for how to do it and its full level ladder.", style = MaterialTheme.typography.bodySmall)
        }
        if (i.exercises.isEmpty()) item { Text("Log a workout and your levels and personal bests show up here.", style = MaterialTheme.typography.bodySmall) }
        items(i.exercises, key = { it.exercise.id }) { ExerciseCard(it) { onOpenExercise(it.exercise.id) } }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            content()
        }
    }
}

/** GitHub-style grid: one column per week (oldest left), Monday at the top. */
@Composable
private fun Heatmap(i: Insights, today: LocalDate) {
    val weeks = InsightsCalc.HEATMAP_WEEKS
    val firstMonday = WeekRules.weekStart(today).minusWeeks((weeks - 1).toLong())
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().aspectRatio(weeks / 7f)) {
        val cell = size.width / weeks
        val gap = cell * 0.15f
        for (w in 0 until weeks) for (d in 0 until 7) {
            val date = firstMonday.plusWeeks(w.toLong()).plusDays(d.toLong())
            if (date > today) continue
            val score = i.dayScores[date] ?: 0
            val color = when {
                date in i.frozen && score == 0 -> Ice
                score == 0 -> empty
                score == 1 -> Mint.copy(alpha = 0.35f)
                score == 2 -> Mint.copy(alpha = 0.55f)
                score <= 4 -> Mint.copy(alpha = 0.8f)
                else -> Mint
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(w * cell + gap / 2, d * cell + gap / 2),
                size = Size(cell - gap, cell - gap),
                cornerRadius = CornerRadius(cell * 0.2f),
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Less", style = MaterialTheme.typography.labelSmall)
        listOf(empty, Mint.copy(alpha = 0.35f), Mint.copy(alpha = 0.55f), Mint.copy(alpha = 0.8f), Mint).forEach {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).then(Modifier.padding(0.dp))) {
                Canvas(Modifier.fillMaxSize()) { drawRect(it) }
            }
        }
        Text("More", style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp))) { Canvas(Modifier.fillMaxSize()) { drawRect(Ice) } }
        Text("Freeze", style = MaterialTheme.typography.labelSmall)
    }
    val active = i.dayScores.keys.count { it > today.minusDays(28) && it <= today }
    Text("Active $active of the last 28 days", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun WeeklyXpBars(weeks: List<Pair<LocalDate, Int>>, today: LocalDate) {
    val max = (weeks.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val thisWeek = WeekRules.weekStart(today)
    Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        weeks.forEach { (start, xp) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (xp > 0) xp.toString() else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                val fraction = xp.toFloat() / max
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((100 * fraction).dp.coerceAtLeast(3.dp))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                ) {
                    Canvas(Modifier.fillMaxSize()) { drawRect(if (start == thisWeek) Coral else Violet) }
                }
                Text(start.format(DayMonth), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
    Text("This week so far: ${weeks.lastOrNull()?.second ?: 0} XP", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Moods(moods: List<Pair<LocalDate, Int>>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        moods.forEach { (_, m) -> Text(MOOD_EMOJI.getOrElse(m - 1) { "😐" }, fontSize = 20.sp) }
    }
    val avg = moods.map { it.second }.average()
    Text("Average %.1f / 5".format(avg), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun HabitRateRow(r: HabitRate) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${r.habit.emoji} ${r.habit.name}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("${r.percent}%", fontWeight = FontWeight.Black, color = if (r.percent >= 80) Accent.mint else if (r.percent >= 50) Accent.sun else Accent.coral)
        }
        LinearProgressIndicator(
            progress = { r.percent / 100f },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (r.percent >= 80) Accent.mint else if (r.percent >= 50) Accent.sun else Accent.coral,
        )
        Text("${r.done} of ${r.expected}" + if (r.habit.isDaily) " days" else " (${r.habit.perWeek}× a week)", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ExerciseCard(e: ExerciseInsight, onOpen: () -> Unit) {
    val unit = if (e.exercise.measure == Measure.SECONDS) "s" else " reps"
    Card(Modifier.fillMaxWidth().clickable(onClickLabel = "Open guide", onClick = onOpen)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.exercise.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text("Level ${e.currentLevel}/${e.exercise.maxLevel}", color = Accent.violet, fontWeight = FontWeight.Black)
            }
            LinearProgressIndicator(
                progress = { e.currentLevel.toFloat() / e.exercise.maxLevel },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Accent.violet,
            )
            Text(e.exercise.level(e.currentLevel).name, style = MaterialTheme.typography.bodySmall)
            e.best?.let {
                Text(
                    "🏅 Best: ${it.value}$unit at level ${it.level} (${it.date.format(DayMonth)})",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                )
            }
            e.recentForm?.let { recent ->
                Text(
                    "🎥 Form $recent (last ${minOf(5, e.formScores.size)} checks) · best ${e.bestForm}",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                    color = if (recent >= 85) Accent.mint else if (recent >= 60) Accent.sun else Accent.coral,
                )
                FormDots(e.formScores.takeLast(12).map { it.second })
            }
            Text("${e.sessions} session${if (e.sessions == 1) "" else "s"} logged", style = MaterialTheme.typography.labelSmall)
            if (e.changes.isNotEmpty()) {
                Text(
                    e.changes.takeLast(4).joinToString("   ") { c -> "⬆ L${c.level} ${c.date.format(DayMonth)}" },
                    style = MaterialTheme.typography.labelSmall, color = Accent.mint, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun StrengthCard(s: StrengthReport) {
    Card(Modifier.fillMaxWidth(), colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Strength Score", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${s.overall}", fontSize = 56.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(" / 100", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(bottom = 10.dp))
                Spacer(Modifier.weight(1f))
                val change = s.monthChange
                Text(
                    when {
                        change > 0 -> "+$change in 30 days"
                        change < 0 -> "$change in 30 days"
                        else -> "Level up to grow it"
                    },
                    fontWeight = FontWeight.Bold,
                    color = if (change >= 0) Accent.mint else Accent.coral,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            Text(
                "How far up each exercise's ladder you are, counting reps within your level. Top of every ladder = 100.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            MuscleGroup.values().forEach { g ->
                val v = s.byGroup[g] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${g.emoji} ${g.label}", Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    LinearProgressIndicator(
                        progress = { v / 100f },
                        modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)),
                        color = Accent.violet,
                    )
                    Text("$v", Modifier.width(36.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

/** One dot per checked session, coloured by score, oldest left. */
@Composable
private fun FormDots(scores: List<Int>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        scores.forEach { sc ->
            val c = if (sc >= 85) Mint else if (sc >= 60) Sun else Coral
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp))) { Canvas(Modifier.fillMaxSize()) { drawRect(c) } }
        }
    }
}
