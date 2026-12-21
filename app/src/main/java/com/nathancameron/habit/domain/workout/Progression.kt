package com.nathancameron.habit.domain.workout

/**
 * How hard the exercise felt, in reps-in-reserve terms.
 * EASY = 3+ reps left, GOOD = about 2 left (the target), HARD = 0–1 left.
 */
enum class Effort { EASY, GOOD, HARD }

data class ExerciseResult(
    val exerciseId: String,
    val level: Int,
    /** Reps or seconds per set. For per-side exercises, log the weaker side. */
    val setValues: List<Int>,
    val effort: Effort,
    /** Pain in the joint itself (not muscle burn). Always wins over everything else. */
    val jointPain: Boolean,
    /** Average camera form score (0–100) for this exercise's checked sets, if any. */
    val formScore: Int? = null,
)

sealed interface Advice {
    val message: String

    data class LevelUp(val toLevel: Int, override val message: String) : Advice
    data class Hold(override val message: String) : Advice
    data class LevelDown(val toLevel: Int, override val message: String) : Advice
}

/**
 * Double progression on a ladder: build reps within the level's range; when every set reaches
 * the top of the range without grinding, move up a level. Joint pain always steps down.
 * Only main sessions feed this. Keepers are about showing up, not progressing.
 */
object ProgressionEngine {

    fun advise(exercise: Exercise, result: ExerciseResult): Advice {
        val level = exercise.level(result.level)
        val unit = if (exercise.measure == Measure.SECONDS) "s" else " reps"

        if (result.jointPain) {
            return if (result.level > 1) {
                Advice.LevelDown(
                    result.level - 1,
                    "Joint pain logged: drop to level ${result.level - 1} next time, with slow reps and a shorter range.",
                )
            } else {
                Advice.Hold("Joint pain logged at level 1: shorten the range. If it keeps happening, swap the exercise or get it checked.")
            }
        }

        val working = result.setValues.take(exercise.sets)
        val completedAllSets = working.size >= exercise.sets
        val allAtTop = completedAllSets && working.all { it >= level.max }

        if (allAtTop && result.effort != Effort.HARD) {
            return if (result.level < exercise.maxLevel) {
                val next = exercise.level(result.level + 1)
                Advice.LevelUp(result.level + 1, "Level up! Next time: ${next.name}, ${next.min}–${next.max}$unit.")
            } else {
                Advice.Hold("Top of the ladder: add a 4th set or slow the lowering to 4 s.")
            }
        }

        if (allAtTop) {
            return Advice.Hold("You hit the top of the range, but it was a grind. Repeat this level until it feels GOOD.")
        }

        val average = if (working.isEmpty()) 0.0 else working.average()
        if (result.effort == Effort.HARD && average < level.min && result.level > 1) {
            return Advice.LevelDown(
                result.level - 1,
                "Well under ${level.min}$unit and hard: drop to level ${result.level - 1} and build back up.",
            )
        }

        return Advice.Hold("Keep building towards ${level.max}$unit on every set.")
    }

    /**
     * Target for next time: one more than last time on each set, clamped to the level's range.
     * With no history at this level, start at the bottom of the range.
     */
    fun targetsFor(exercise: Exercise, level: Int, sets: Int, lastAtThisLevel: List<Int>?): List<Int> {
        val l = exercise.level(level)
        val step = if (exercise.measure == Measure.SECONDS) 5 else 1
        return List(sets) { i ->
            val previous = lastAtThisLevel?.getOrNull(i)
            if (previous == null) l.min else (previous + step).coerceIn(l.min, l.max)
        }
    }
}
