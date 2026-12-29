package com.nathancameron.habit.domain.workout

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Coming back after a break. Strength fades slowly, but tendons and the "feel" of an exercise
 * come back faster if the first session back is easy: bottom of the rep range and one set fewer.
 * Levels are never cut; the next session is back to normal.
 */
object Restart {
    const val AFTER_DAYS = 7

    /** Days since the last workout before [today], or null with no history. */
    fun daysOff(workoutDates: List<LocalDate>, today: LocalDate): Int? =
        workoutDates.filter { it.isBefore(today) }.maxOrNull()?.let { ChronoUnit.DAYS.between(it, today).toInt() }

    fun sets(planned: Int): Int = (planned - 1).coerceAtLeast(2).coerceAtMost(planned)
}

/** Snap a suggested weight to dumbbells you actually own. */
object Dumbbells {
    /** The nearest owned weight, preferring the lighter one on a tie. No dumbbells listed: unchanged. */
    fun snap(kg: Double?, owned: List<Double>): Double? {
        if (kg == null || owned.isEmpty()) return kg
        return owned.sorted().minWith(compareBy<Double> { kotlin.math.abs(it - kg) }.thenBy { it })
    }

    /** The next owned weight up or down from [kg], or a half-kilo step when none are listed. */
    fun step(kg: Double, owned: List<Double>, up: Boolean): Double {
        if (owned.isEmpty()) return (kg + if (up) 0.5 else -0.5).coerceIn(0.5, 200.0)
        val sorted = owned.sorted()
        return if (up) sorted.firstOrNull { it > kg } ?: sorted.last() else sorted.lastOrNull { it < kg } ?: sorted.first()
    }
}

/** "Why this target?" in plain words, matching the rules in [ProgressionEngine]. */
object Explain {
    fun targets(exercise: Exercise, level: Int, lastAtLevel: List<Int>?, easing: Boolean): String {
        val l = exercise.level(level)
        val unit = if (exercise.measure == Measure.SECONDS) " s" else " reps"
        val step = if (exercise.measure == Measure.SECONDS) "5 s" else "1 rep"
        val levelUp = "Hit ${l.max}$unit on every set, feeling Easy or Good, to level up."
        return when {
            easing -> "Gentle restart: you've had a week or more off, so it's the bottom of the range (${l.min}$unit) and one set fewer. " +
                "Your level stays; next session is back to normal."
            lastAtLevel.isNullOrEmpty() -> "First time at level $level, so you start at the bottom of the range: ${l.min}$unit. $levelUp"
            else -> "Last time at this level you did ${lastAtLevel.joinToString(", ")}$unit. Each set aims $step more, " +
                "between ${l.min} and ${l.max}. $levelUp"
        }
    }

    fun weight(lastKg: Double?, levelKg: Double?, chosen: Double?, owned: List<Double>): String {
        chosen ?: return ""
        val base = when {
            lastKg != null -> "Weight: what you used last time."
            levelKg != null -> "Weight: what this level is written for."
            else -> ""
        }
        val source = lastKg ?: levelKg
        val snapped = if (owned.isNotEmpty() && source != null && source != chosen) " Snapped to your nearest dumbbells." else ""
        return base + snapped
    }
}

/** Ways to shrink today's session before you start, without touching your plan. */
enum class Adapt(val label: String, val help: String) {
    AS_PLANNED("As planned", "The full session."),
    SHORT_ON_TIME("Short on time", "Two sets of each, same targets."),
    TIRED("Low energy", "Bottom of each range and one set fewer."),
}

object Adapting {
    /** Sets and targets for [mode], from the planned ones. */
    fun apply(mode: Adapt, exercise: Exercise, level: Int, sets: Int, targets: List<Int>): Pair<Int, List<Int>> = when (mode) {
        Adapt.AS_PLANNED -> sets to targets
        Adapt.SHORT_ON_TIME -> minOf(2, sets).let { n -> n to targets.take(n) }
        Adapt.TIRED -> Restart.sets(sets).let { n -> n to List(n) { exercise.level(level).min } }
    }
}

/**
 * Pairs of exercises that work well back to back (different muscles, same spot, same kit), so
 * you can alternate sets and rest once per pair. Sets and rest per exercise stay the same.
 */
object Supersets {
    private val PAIRS = listOf(
        "push_up" to "db_row",
        "ohp" to "band_row",
        "db_curl" to "overhead_tri_ext",
        "hammer_curl" to "floor_tri_ext",
        "close_grip_push_up" to "db_curl",
        "goblet_box_squat" to "dead_bug",
        "split_squat" to "side_plank",
        "rdl" to "bird_dog",
        "glute_bridge" to "calf_raise",
    )

    fun partner(id: String, inSession: List<String>): String? =
        PAIRS.firstNotNullOfOrNull { (a, b) ->
            when (id) {
                a -> b.takeIf { it in inSession }
                b -> a.takeIf { it in inSession }
                else -> null
            }
        }

    /** Can [a] and [b] (in that order, next to each other) be paired? Any two different muscle groups can. */
    fun canPair(a: String, b: String): Boolean = a != b && ExerciseCatalog.groupOf(a) != ExerciseCatalog.groupOf(b)
}

/**
 * Workouts from other apps (via Health Connect), turned into recovery load: about one "hard set"
 * per 12 minutes for the muscles the activity works most, capped at 8.
 */
object OutsideWorkouts {
    enum class Kind(val label: String, val groups: List<MuscleGroup>) {
        RUN("Running", listOf(MuscleGroup.LEGS)),
        CYCLE("Cycling", listOf(MuscleGroup.LEGS)),
        HIKE("Hiking", listOf(MuscleGroup.LEGS)),
        SPORT("Team sport", listOf(MuscleGroup.LEGS)),
        SWIM("Swimming", listOf(MuscleGroup.PULL, MuscleGroup.PUSH)),
        ROW("Rowing", listOf(MuscleGroup.PULL, MuscleGroup.LEGS)),
        CLIMB("Climbing", listOf(MuscleGroup.PULL, MuscleGroup.ARMS)),
    }

    const val MINUTES_PER_SET = 12
    const val MAX_SETS = 8

    fun load(kind: Kind, date: LocalDate, minutes: Long): List<LoadEntry> {
        val sets = (minutes / MINUTES_PER_SET).toInt().coerceIn(0, MAX_SETS)
        if (sets == 0) return emptyList()
        return kind.groups.map { LoadEntry(date, it, sets, SessionKind.EXTRA, outside = "${kind.label}, $minutes min") }
    }
}
