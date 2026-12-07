package com.nathancameron.habit.domain.workout

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** What today should be. */
enum class TodayKind { MAIN, KEEPER, DONE }

data class TodayPlan(val kind: TodayKind, val reason: String)

data class WeekState(
    val today: LocalDate,
    /** Evenings picked on Sunday for this week's main sessions (may be empty). */
    val plannedDays: Set<DayOfWeek>,
    /** Dates of main sessions completed this week (Mon–Sun). */
    val mainDatesThisWeek: List<LocalDate>,
    /** Most recent main session on any date, used for the rest-day rule across weeks. */
    val lastMainDate: LocalDate?,
    /** True if any main session or keeper is already logged today. */
    val trainedToday: Boolean,
)

/**
 * The flexible-schedule rules:
 * 1. On Sunday night, pick this week's two main evenings.
 * 2. If no main session has happened by Wednesday, Wednesday is the main session.
 * 3. If only one has happened by Saturday, the weekend gets the second.
 * 4. Never two main sessions on back-to-back days (knee recovery).
 * 5. Every other evening is a 5–10 min keeper.
 * 6. A missed main session isn't made up or doubled. The week still counts with one main session.
 */
object WeekRules {

    const val MAINS_PER_WEEK = 2

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun todaysPlan(s: WeekState): TodayPlan {
        if (s.trainedToday) return TodayPlan(TodayKind.DONE, "Done for today. The dog walk still counts.")

        val mainsDone = s.mainDatesThisWeek.size
        if (mainsDone >= MAINS_PER_WEEK) {
            return TodayPlan(TodayKind.KEEPER, "Both main sessions done this week; tonight's just a keeper.")
        }

        val recovering = s.lastMainDate == s.today.minusDays(1)
        if (recovering) {
            return TodayPlan(TodayKind.KEEPER, "You did a main session yesterday, so your knees get a light night.")
        }

        val dow = s.today.dayOfWeek
        if (dow in s.plannedDays) {
            return TodayPlan(TodayKind.MAIN, "You planned a main session for tonight.")
        }
        if (mainsDone == 0 && dow >= DayOfWeek.WEDNESDAY) {
            return TodayPlan(TodayKind.MAIN, "Deadline rule: no main session yet this week, so it's tonight.")
        }
        if (mainsDone == 1 && dow >= DayOfWeek.SATURDAY) {
            return TodayPlan(TodayKind.MAIN, "Last chance for this week's second main session.")
        }
        return TodayPlan(TodayKind.KEEPER, "A keeper tonight, 5–10 minutes.")
    }

    /** A week "counts" for the week streak with at least one main session. */
    fun weekCounts(mainsInWeek: Int): Boolean = mainsInWeek >= 1
}
