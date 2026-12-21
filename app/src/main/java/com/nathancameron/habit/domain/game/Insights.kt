package com.nathancameron.habit.domain.game

import com.nathancameron.habit.domain.workout.Exercise
import com.nathancameron.habit.domain.workout.LevelChange
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.WeekRules
import java.time.LocalDate

data class HabitRate(val habit: Habit, val done: Int, val expected: Int) {
    val percent: Int get() = if (expected <= 0) 0 else minOf(100, done * 100 / expected)
}

/** Best single set at the highest level you've logged (reps or seconds). */
data class PersonalBest(val level: Int, val value: Int, val date: LocalDate)

data class ExerciseInsight(
    val exercise: Exercise,
    val currentLevel: Int,
    val sessions: Int,
    val best: PersonalBest?,
    val changes: List<LevelChange>,
    /** Camera form scores, oldest first. */
    val formScores: List<Pair<LocalDate, Int>> = emptyList(),
) {
    /** Average of your last 5 checked sessions. */
    val recentForm: Int? get() = formScores.takeLast(5).takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.toInt()
    val bestForm: Int? get() = formScores.maxOfOrNull { it.second }
}

data class Insights(
    /** How many things you did each day (workouts, walk, habits, word, check-in). */
    val dayScores: Map<LocalDate, Int>,
    val frozen: Set<LocalDate>,
    /** Monday of each week → XP earned that week, oldest first. */
    val weeklyXp: List<Pair<LocalDate, Int>>,
    val habitRates: List<HabitRate>,
    val exercises: List<ExerciseInsight>,
    /** Recent check-in moods (1–5), oldest first. */
    val moods: List<Pair<LocalDate, Int>>,
    val strength: StrengthReport? = null,
)

object InsightsCalc {
    const val HEATMAP_WEEKS = 16
    const val XP_WEEKS = 8
    const val HABIT_WINDOW_DAYS = 28

    fun weeklyXp(xpByDate: Map<LocalDate, Int>, today: LocalDate, weeks: Int = XP_WEEKS): List<Pair<LocalDate, Int>> {
        val thisWeek = WeekRules.weekStart(today)
        return (weeks - 1 downTo 0).map { back ->
            val start = thisWeek.minusWeeks(back.toLong())
            start to xpByDate.filterKeys { it >= start && it < start.plusWeeks(1) }.values.sum()
        }
    }

    /**
     * Completion over the last [window] days. "N a week" habits are judged against N per week, so a
     * 3×-a-week habit done 3 times every week scores 100%.
     */
    fun habitRates(
        habits: List<Habit>,
        completedDates: Map<String, Set<LocalDate>>,
        today: LocalDate,
        window: Int = HABIT_WINDOW_DAYS,
    ): List<HabitRate> {
        val from = today.minusDays((window - 1).toLong())
        return habits.map { h ->
            val done = completedDates[h.id].orEmpty().count { it in from..today }
            val expected = if (h.isDaily) window else (h.perWeek * window) / 7
            HabitRate(h, done, expected)
        }
    }

    fun exerciseInsights(entries: List<ReplayEntry>, baseline: Map<String, Int>): List<ExerciseInsight> {
        val timeline = LevelReplay.timeline(entries, baseline)
        val current = LevelReplay.replay(entries, baseline)
        val logged = entries.flatMap { e -> e.results.map { e.date to it } }.groupBy { it.second.exerciseId }
        return Program.exercises.values.mapNotNull { ex ->
            val mine = logged[ex.id].orEmpty()
            if (mine.isEmpty()) return@mapNotNull null
            val topLevel = mine.maxOf { it.second.level }
            val best = mine.filter { it.second.level == topLevel }
                .flatMap { (date, r) -> r.setValues.map { v -> PersonalBest(topLevel, v, date) } }
                .maxWithOrNull(compareBy<PersonalBest>({ it.value }, { -it.date.toEpochDay() }))
            ExerciseInsight(
                exercise = ex,
                currentLevel = (current[ex.id] ?: 1).coerceIn(1, ex.maxLevel),
                sessions = mine.size,
                best = best,
                changes = timeline.filter { it.exerciseId == ex.id },
                formScores = mine.sortedBy { it.first }.mapNotNull { (date, r) -> r.formScore?.let { date to it } },
            )
        }.sortedByDescending { it.sessions }
    }
}
