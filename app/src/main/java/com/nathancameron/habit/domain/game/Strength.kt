package com.nathancameron.habit.domain.game

import com.nathancameron.habit.domain.workout.Exercise
import com.nathancameron.habit.domain.workout.ExerciseCatalog
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ReplayEntry
import java.time.LocalDate

data class StrengthReport(
    /** 0–100 overall: the average of the muscle groups. */
    val overall: Int,
    val byGroup: Map<MuscleGroup, Int>,
    /** Overall score 30 days ago, for "+N this month". */
    val monthAgo: Int,
) {
    val monthChange: Int get() = overall - monthAgo
}

/**
 * Strength Score, built for bodyweight and fixed-dumbbell training: how far up each exercise's
 * ladder you are, counting progress inside your current level (reps towards the top of its range).
 * Top of every ladder = 100.
 */
object StrengthScore {
    const val MONTH_DAYS = 30L

    /** 0–100 for one exercise at [level], where [lastSets] are your most recent sets at that level. */
    fun exerciseScore(ex: Exercise, level: Int, lastSets: List<Int>?): Double {
        val l = ex.level(level)
        val within = lastSets?.takeIf { it.isNotEmpty() }?.let {
            ((it.average() - l.min) / (l.max - l.min).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        } ?: 0.0
        return 100.0 * ((level.coerceIn(1, ex.maxLevel) - 1) + within) / ex.maxLevel
    }

    fun compute(entries: List<ReplayEntry>, baseline: Map<String, Int>, asOf: LocalDate): StrengthReport {
        fun at(date: LocalDate): Pair<Int, Map<MuscleGroup, Int>> {
            val upTo = entries.filter { it.date <= date }.sortedWith(compareBy({ it.date }, { it.createdAt }))
            val levels = LevelReplay.replay(upTo, baseline)
            val perExercise = Program.exercises.values.associate { ex ->
                val level = (levels[ex.id] ?: 1).coerceIn(1, ex.maxLevel)
                val last = upTo.asReversed().asSequence()
                    .flatMap { it.results.asSequence() }
                    .firstOrNull { it.exerciseId == ex.id && it.level == level }?.setValues
                ex.id to exerciseScore(ex, level, last)
            }
            val groups = MuscleGroup.values().associateWith { g ->
                perExercise.filterKeys { ExerciseCatalog.groupOf(it) == g }.values.let { if (it.isEmpty()) 0.0 else it.average() }.toInt()
            }
            return groups.values.average().toInt() to groups
        }
        val (overall, groups) = at(asOf)
        return StrengthReport(overall, groups, at(asOf.minusDays(MONTH_DAYS)).first)
    }
}
