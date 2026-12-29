package com.nathancameron.habit.domain.game

import com.nathancameron.habit.domain.workout.WeekRules
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class ActivityType(val baseXp: Int) {
    MAIN_SESSION(100),
    KEEPER(30),
    BONUS(60),
    DOG_WALK(10),
    /** Exercises logged outside the plan: enough to count, never more than a keeper. */
    EXTRA(20),
}

/** How a logged session counts in XP, streaks and stats. */
fun com.nathancameron.habit.domain.workout.SessionKind.activityType(): ActivityType = when (this) {
    com.nathancameron.habit.domain.workout.SessionKind.MAIN -> ActivityType.MAIN_SESSION
    com.nathancameron.habit.domain.workout.SessionKind.KEEPER -> ActivityType.KEEPER
    com.nathancameron.habit.domain.workout.SessionKind.BONUS -> ActivityType.BONUS
    com.nathancameron.habit.domain.workout.SessionKind.EXTRA -> ActivityType.EXTRA
}

data class Activity(val date: LocalDate, val type: ActivityType)

data class LevelProgress(val level: Int, val xpIntoLevel: Int, val xpForNextLevel: Int)

/**
 * No punishment for missed days. A comeback is rewarded instead, and a running streak earns
 * a small bonus. XP is calculated when an activity is logged and stored with it, so later
 * rule changes never rewrite history.
 */
object Gamification {

    const val COMEBACK_GAP_DAYS = 3
    const val COMEBACK_MULTIPLIER = 2.0
    private const val STREAK_STEP = 0.05
    private const val STREAK_CAP = 1.5

    private fun isTraining(a: Activity) = a.type != ActivityType.DOG_WALK

    /**
     * Consecutive days of training (main or keeper) ending today. If nothing is logged yet
     * today, the streak ends yesterday: the evening isn't over.
     */
    fun dayStreak(history: List<Activity>, today: LocalDate): Int {
        val days = history.filter(::isTraining).map { it.date }.toSet()
        var cursor = if (today in days) today else today.minusDays(1)
        var streak = 0
        while (cursor in days) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /**
     * Consecutive weeks with at least one main session. The current week only adds to the
     * streak once it qualifies; an unfinished week never breaks it.
     */
    fun weekStreak(history: List<Activity>, today: LocalDate): Int {
        val mainsByWeek = history.filter { it.type == ActivityType.MAIN_SESSION }
            .groupingBy { WeekRules.weekStart(it.date) }.eachCount()
        val thisWeek = WeekRules.weekStart(today)
        var cursor = if (WeekRules.weekCounts(mainsByWeek[thisWeek] ?: 0)) thisWeek else thisWeek.minusWeeks(1)
        var streak = 0
        while (WeekRules.weekCounts(mainsByWeek[cursor] ?: 0)) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** Multiplier for a training activity logged on [date], given everything before it. */
    fun multiplier(historyBefore: List<Activity>, date: LocalDate): Double {
        val trainingDays = historyBefore.filter(::isTraining).map { it.date }.filter { it < date }
        val last = trainingDays.maxOrNull() ?: return 1.0 // first ever session: no bonus needed
        val gap = ChronoUnit.DAYS.between(last, date)
        if (gap >= COMEBACK_GAP_DAYS) return COMEBACK_MULTIPLIER
        val streakBefore = dayStreak(historyBefore.filter { it.date < date }, date.minusDays(1))
        return (1.0 + streakBefore * STREAK_STEP).coerceAtMost(STREAK_CAP)
    }

    fun xpFor(type: ActivityType, historyBefore: List<Activity>, date: LocalDate): Int {
        if (type == ActivityType.DOG_WALK) return type.baseXp
        return (type.baseXp * multiplier(historyBefore, date)).roundToInt()
    }

    /** Level n → n+1 costs 150 + 50·(n−1) XP: quick early levels, then a steady climb. */
    fun levelProgress(totalXp: Int): LevelProgress {
        var level = 1
        var remaining = totalXp
        while (true) {
            val cost = 150 + 50 * (level - 1)
            if (remaining < cost) return LevelProgress(level, remaining, cost)
            remaining -= cost
            level++
        }
    }
}
