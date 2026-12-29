package com.nathancameron.habit.domain.workout

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One logged exercise as recovery sees it. */
data class LoadEntry(
    val date: LocalDate,
    val group: MuscleGroup,
    val sets: Int,
    val kind: SessionKind,
    /** Set for workouts from other apps (Health Connect), e.g. "Running, 40 min". */
    val outside: String? = null,
)

/** Why a muscle group might want a break. */
sealed interface RecoveryNote {
    val group: MuscleGroup

    /** Hard work on this group in the last 48 hours. */
    data class Resting(override val group: MuscleGroup, val sets: Double, val lastDate: LocalDate, val readyOn: LocalDate, val outside: List<String> = emptyList()) : RecoveryNote

    /** Plenty already today: more sets now add little. */
    data class EnoughToday(override val group: MuscleGroup, val sets: Double) : RecoveryNote

    /** Trained on most of the last few days, with no full day off. */
    data class NoDayOff(override val group: MuscleGroup, val days: Int) : RecoveryNote
}

/**
 * Recovery warnings, from the logs alone. The rules, and where they come from:
 *
 * - ACSM: train each muscle group 2–3 days a week with at least 48 hours between hard sessions
 *   for the same group. So a group with [HARD_SETS] or more working sets today or yesterday is
 *   "resting" until two days after it was last worked.
 * - Per-session volume shows diminishing returns past about 11 sets per muscle for growth
 *   (Pelland et al. / FAU meta-regression), so [ENOUGH_SETS] in one day earns an "enough" note.
 * - Training a group 4 of the last 4 days means no day off at all.
 *
 * Keeper sets count half (they're deliberately easy). Skipped exercises don't count. These are
 * nudges, not locks: the app never stops you logging.
 */
object Recovery {
    const val HARD_SETS = 4.0
    const val ENOUGH_SETS = 11.0
    const val STREAK_DAYS = 4

    private fun weight(kind: SessionKind) = if (kind == SessionKind.KEEPER) 0.5 else 1.0

    fun notes(entries: List<LoadEntry>, today: LocalDate): List<RecoveryNote> {
        val notes = mutableListOf<RecoveryNote>()
        for (group in MuscleGroup.values()) {
            val mine = entries.filter { it.group == group && !it.date.isAfter(today) }
            val todaySets = mine.filter { it.date == today }.sumOf { it.sets * weight(it.kind) }
            val yesterday = today.minusDays(1)
            val recentByDay = mine.filter { !it.date.isBefore(yesterday) }
                .groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.sets * weight(it.kind) } }
            val hardDays = recentByDay.filterValues { it >= HARD_SETS }

            when {
                todaySets >= ENOUGH_SETS -> notes += RecoveryNote.EnoughToday(group, todaySets)
                // Worked hard yesterday (today's own work isn't a reason to rest from today).
                hardDays.keys.any { it == yesterday } -> {
                    val last = yesterday
                    val outside = mine.filter { it.date == last }.mapNotNull { it.outside }.distinct()
                    notes += RecoveryNote.Resting(group, hardDays.getValue(last), last, last.plusDays(2), outside)
                }
                else -> {
                    val days = (0 until STREAK_DAYS).count { d -> mine.any { it.date == today.minusDays(d.toLong()) } }
                    if (days >= STREAK_DAYS) notes += RecoveryNote.NoDayOff(group, days)
                }
            }
        }
        return notes
    }

    /** The note for one group, if any. */
    fun noteFor(group: MuscleGroup, entries: List<LoadEntry>, today: LocalDate): RecoveryNote? =
        notes(entries, today).firstOrNull { it.group == group }

    /** A plain sentence for a note, from the point of view of "today". */
    fun describe(note: RecoveryNote, today: LocalDate): String = when (note) {
        is RecoveryNote.Resting -> {
            val wait = ChronoUnit.DAYS.between(today, note.readyOn)
            val what = if (note.outside.isNotEmpty()) note.outside.joinToString(", ") + ", from Health Connect" else "${fmt(note.sets)} sets"
            "${note.group.label}: worked hard yesterday ($what). " +
                if (wait <= 1) "Fresh again tomorrow; train something else tonight." else "Fresh again in $wait days."
        }
        is RecoveryNote.EnoughToday -> "${note.group.label}: ${fmt(note.sets)} sets today already. More now adds little; save it for next time."
        is RecoveryNote.NoDayOff -> "${note.group.label}: trained ${note.days} days running. Give it a full day off."
    }

    private fun fmt(sets: Double) = if (sets % 1.0 == 0.0) sets.toInt().toString() else "%.1f".format(sets)
}
