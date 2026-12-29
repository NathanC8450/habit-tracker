package com.nathancameron.habit.domain.workout

import java.time.LocalDate

/** One logged day of an exercise, for the progress chart. */
data class ProgressPoint(
    val date: LocalDate,
    val level: Int,
    /** Best single set (reps or seconds). */
    val best: Int,
    /** Heaviest set's weight, if any. */
    val topWeightKg: Double?,
    /** A personal record: best set yet at this level, or heaviest weight yet. */
    val record: Boolean,
)

object ExerciseProgress {
    /** [logs] in any order; skipped exercises and empty sets are left out. Oldest first. */
    fun points(logs: List<Pair<LocalDate, ExerciseResult>>): List<ProgressPoint> {
        val bestAtLevel = mutableMapOf<Int, Int>()
        var heaviest: Double? = null
        var first = true
        return logs
            .filter { (_, r) -> r.status != ExerciseStatus.SKIPPED && r.workingValues.isNotEmpty() }
            .sortedBy { it.first }
            .map { (date, r) ->
                val best = r.workingValues.max()
                val top = r.topWeightKg
                val prevBest = bestAtLevel[r.level]
                val record = !first && (
                    (prevBest != null && best > prevBest) ||
                        (top != null && heaviest != null && top > heaviest!!)
                    )
                bestAtLevel[r.level] = maxOf(prevBest ?: 0, best)
                if (top != null) heaviest = maxOf(heaviest ?: 0.0, top)
                first = false
                ProgressPoint(date, r.level, best, top, record)
            }
    }
}
