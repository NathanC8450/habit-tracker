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
    /** v6: how it went. Skipped exercises have no sets. */
    val status: ExerciseStatus = ExerciseStatus.DONE,
    val skipReason: SkipReason? = null,
    /** v6: weight used, per dumbbell, in kg. Null for bodyweight and bands. */
    val weightKg: Double? = null,
    /** v6: set for exercises that aren't in the program ("custom:…" ids). */
    val customName: String? = null,
    val customGroup: MuscleGroup? = null,
    val customMeasure: Measure? = null,
    /** v7: weight per set, per dumbbell, in kg (null = bodyweight for that set). */
    val setWeights: List<Double?> = emptyList(),
) {
    /** The heaviest weight used, for history and PRs. */
    val topWeightKg: Double? get() = setWeights.filterNotNull().maxOrNull() ?: weightKg

    val isCustom: Boolean get() = exerciseId.startsWith(CustomExercises.PREFIX)

    /**
     * What progression should see, or null if it should ignore this entry. Skipped exercises
     * don't count, except a skip for joint pain, which steps down like any other joint pain.
     * Custom exercises have no ladder.
     */
    fun forProgression(): ExerciseResult? = when {
        isCustom -> null
        status == ExerciseStatus.SKIPPED && skipReason == SkipReason.JOINT_PAIN -> copy(jointPain = true, setValues = emptyList())
        status == ExerciseStatus.SKIPPED -> null
        else -> this
    }
}

/** How an exercise in a session went. */
enum class ExerciseStatus(val label: String) {
    DONE("Done"),
    /** Tried every set but fell short of the target. Still counts: progression may hold or step down. */
    MISSED("Fell short"),
    /** Didn't do it at all. */
    SKIPPED("Couldn't do it"),
}

enum class SkipReason(val label: String) {
    JOINT_PAIN("Joint pain"),
    NO_KIT("No equipment or space"),
    NO_TIME("Ran out of time"),
    TOO_TIRED("Too tired or sore"),
    OTHER("Something else"),
}

/** Exercises you add yourself (a run of pull-ups at the park, a class). They have no ladder. */
object CustomExercises {
    const val PREFIX = "custom:"

    fun id(name: String): String =
        PREFIX + name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "exercise" }

    /** A one-level stand-in so custom exercises fit the same logging screens. */
    fun exercise(name: String, measure: Measure, sets: Int, min: Int, max: Int): Exercise = Exercise(
        id = id(name), name = name.trim(), measure = measure, sets = sets, perSide = false, jointNote = null,
        levels = listOf(Level(1, name.trim(), "Your own exercise", min, max)),
    )
}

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
            // (A skip for joint pain arrives here too, via ExerciseResult.forProgression.)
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
