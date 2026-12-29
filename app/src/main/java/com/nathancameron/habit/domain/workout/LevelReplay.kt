package com.nathancameron.habit.domain.workout

import java.time.LocalDate

/** One logged session as the replay sees it. [createdAt] orders sessions on the same date. */
data class ReplayEntry(
    val date: LocalDate,
    val createdAt: Long,
    val kind: SessionKind,
    val results: List<ExerciseResult>,
)

/**
 * Recomputes every exercise's working level from scratch by replaying the log in date order.
 *
 * Levels are derived data, so after an edit, a delete or a backfilled session there's
 * no fragile "undo" step: start everyone at their baseline (level 1, or the starting level the
 * setup questionnaire picked) and walk the history again.
 *
 * - Main and bonus sessions: LevelUp / LevelDown advice sets the level; Hold leaves it alone.
 * - Keepers: only joint pain counts, and it can only step down.
 */
object LevelReplay {

    fun replay(entries: List<ReplayEntry>, baseline: Map<String, Int> = emptyMap()): Map<String, Int> {
        val levels = baseline.toMutableMap()
        timeline(entries, baseline).forEach { levels[it.exerciseId] = it.level }
        return levels
    }

    /** Every level change in date order, for the progress screen (and the source of [replay]). */
    fun timeline(entries: List<ReplayEntry>, baseline: Map<String, Int> = emptyMap()): List<LevelChange> {
        val changes = mutableListOf<LevelChange>()
        entries.sortedWith(compareBy<ReplayEntry>({ it.date }, { it.createdAt })).forEach { entry ->
            entry.results.forEach { logged ->
                val result = logged.forProgression() ?: return@forEach
                val exercise = Program.exercises[result.exerciseId] ?: return@forEach
                // Keepers and standalone extras only feed progression through joint pain.
                val light = entry.kind == SessionKind.KEEPER || entry.kind == SessionKind.EXTRA
                val counts = !light || result.jointPain
                if (!counts) return@forEach
                when (val advice = ProgressionEngine.advise(exercise, result)) {
                    is Advice.LevelUp -> changes += LevelChange(entry.date, exercise.id, advice.toLevel)
                    is Advice.LevelDown -> changes += LevelChange(entry.date, exercise.id, advice.toLevel)
                    is Advice.Hold -> Unit
                }
            }
        }
        return changes
    }
}

data class LevelChange(val date: LocalDate, val exerciseId: String, val level: Int)
