package com.nathancameron.habit.domain.game

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Tiered rewards by mental load: the harder a habit is for you, the more it pays.
 * You pick the tier, because only you know what's hard (brushing your teeth at 1am can be HEAVY).
 */
enum class Tier(val label: String, val xp: Int, val coins: Int) {
    LIGHT("Light", 10, 4),
    MEDIUM("Medium", 25, 10),
    HEAVY("Heavy", 50, 20),
}

data class Habit(
    val id: String,
    val name: String,
    val emoji: String,
    val tier: Tier,
    val sortOrder: Int,
    /** 7 = every day; fewer = "N days a week" (rest days never look missed). */
    val perWeek: Int = 7,
    /** Taps needed for the day to count, e.g. 8 glasses of water. XP pays once, on completion. */
    val target: Int = 1,
    /** Optional reminder, minutes after midnight (e.g. 1200 = 20:00). */
    val reminderMinute: Int? = null,
) {
    val isDaily: Boolean get() = perWeek >= 7
    val scheduleLabel: String get() = buildString {
        append(if (isDaily) "Daily" else "$perWeek times a week")
        if (target > 1) append(", $target times a day")
    }
}

/** One habit's state for a given day. */
data class HabitProgress(
    val habit: Habit,
    val countToday: Int,
    val doneToday: Boolean,
    /** Days completed this week (Mon–Sun), for "N days a week" habits. */
    val daysThisWeek: Int,
) {
    val weekGoalMet: Boolean get() = !habit.isDaily && daysThisWeek >= habit.perWeek
}

data class CheckOutcome(val xp: Int, val count: Int, val target: Int, val completed: Boolean)

data class Reward(val id: String, val name: String, val emoji: String, val cost: Int)

/** Where a ledger entry came from. Workout XP lives on the session/walk rows themselves. */
enum class LedgerSource { HABIT, CHEST, WORD, CHECKIN, ACHIEVEMENT, REWARD, FREEZE }

data class LedgerEntry(
    val id: String,
    val date: LocalDate,
    val source: LedgerSource,
    val sourceId: String?,
    val xp: Int,
    val coins: Int,
    val note: String? = null,
)

data class Wallet(val totalXp: Int, val coins: Int) {
    val level: LevelProgress get() = Gamification.levelProgress(totalXp)
}

object Economy {
    const val WALK_COINS = 2
    const val CHEST_XP = 60
    const val CHEST_COINS = 30
    const val CHECKIN_XP = 20
    const val CHECKIN_COINS = 5
    const val ACHIEVEMENT_COINS = 25

    /** Workouts pay coins too: a quarter of their XP (so a main session ≈ 25 coins). */
    fun workoutCoins(sessionXp: Int): Int = sessionXp / 4

    fun wallet(sessionXps: List<Int>, walkXps: List<Int>, ledger: List<LedgerEntry>): Wallet = Wallet(
        totalXp = sessionXps.sum() + walkXps.sum() + ledger.sumOf { it.xp },
        coins = sessionXps.sumOf(::workoutCoins) + walkXps.size * WALK_COINS + ledger.sumOf { it.coins },
    )
}

/**
 * App-wide "showing up" streak: any day with anything logged (workout, walk, habit, word, check-in).
 * Like the workout streak, today never breaks it before the day is over.
 */
object Streaks {

    /**
     * Frozen days (streak freezes) keep a run unbroken but don't add to its length, like Duolingo.
     */
    fun current(activeDates: Set<LocalDate>, today: LocalDate, frozen: Set<LocalDate> = emptySet()): Int {
        var cursor = if (today in activeDates) today else today.minusDays(1)
        var n = 0
        while (cursor in activeDates || cursor in frozen) {
            if (cursor in activeDates) n++
            cursor = cursor.minusDays(1)
        }
        return n
    }

    fun longest(activeDates: Set<LocalDate>, frozen: Set<LocalDate> = emptySet()): Int {
        val linked = activeDates + frozen
        var best = 0
        for (d in linked) {
            if (d.minusDays(1) in linked) continue // only start counting at the beginning of a run
            var n = 0
            var c = d
            while (c in linked) {
                if (c in activeDates) n++
                c = c.plusDays(1)
            }
            best = maxOf(best, n)
        }
        return best
    }

    /** Number of comebacks: active days that followed a gap of 3+ days. */
    fun comebacks(activeDates: Set<LocalDate>): Int {
        val sorted = activeDates.sorted()
        return sorted.zipWithNext().count { (a, b) -> ChronoUnit.DAYS.between(a, b) >= Gamification.COMEBACK_GAP_DAYS }
    }

    /**
     * XP multiplier for something done on [date]: ×2 after a 3+ day gap (welcome back), otherwise
     * +5% per day of current streak, capped at ×1.5. Never below ×1: missing days costs nothing.
     */
    fun multiplier(activeDatesBefore: Set<LocalDate>, date: LocalDate): Double {
        val before = activeDatesBefore.filter { it < date }.toSet()
        val last = before.maxOrNull() ?: return 1.0
        if (ChronoUnit.DAYS.between(last, date) >= Gamification.COMEBACK_GAP_DAYS) return Gamification.COMEBACK_MULTIPLIER
        return (1.0 + current(before, date.minusDays(1)) * 0.05).coerceAtMost(1.5)
    }

    fun habitXp(tier: Tier, multiplier: Double): Int = (tier.xp * multiplier).roundToInt()
}

// ---------------------------------------------------------------- streak freezes

/**
 * Streak freezes: bought with coins, held (max 2), and spent automatically on days you miss, so one
 * bad day (illness, travel) doesn't wipe a long streak.
 */
object Freezes {
    const val PRICE = 100
    const val MAX_HELD = 2

    /**
     * Which missed days to freeze now. Looks at the run of missed days just before today (today isn't
     * over yet). Freezes them only if there was a streak before the gap and there are enough tokens
     * to cover all of it; partially covering a gap wouldn't save anything.
     */
    fun daysToFreeze(activeDates: Set<LocalDate>, frozen: Set<LocalDate>, today: LocalDate, tokens: Int): List<LocalDate> {
        if (tokens <= 0 || activeDates.isEmpty()) return emptyList()
        val earliest = activeDates.min()
        val gap = mutableListOf<LocalDate>()
        var d = today.minusDays(1)
        while (d !in activeDates && d !in frozen) {
            if (d < earliest) return emptyList() // no streak before the gap
            gap += d
            if (gap.size > tokens) return emptyList()
            d = d.minusDays(1)
        }
        return gap.reversed()
    }

    fun encode(dates: Set<LocalDate>): String = dates.sorted().joinToString(",") { it.toEpochDay().toString() }

    fun decode(raw: String?): Set<LocalDate> =
        raw.orEmpty().split(",").mapNotNull { it.trim().toLongOrNull()?.let(LocalDate::ofEpochDay) }.toSet()
}

// ---------------------------------------------------------------- daily quests

enum class QuestType { HABITS, HEAVY_HABIT, WORKOUT, WALK, WORD, CHECKIN }

data class Quest(val type: QuestType, val target: Int, val title: String)

/** What happened on one day; quests are judged against this. */
data class DayFacts(
    val habitsChecked: Int,
    val heavyChecked: Int,
    val trained: Boolean,
    val walked: Boolean,
    val wordPlayed: Boolean,
    val checkedIn: Boolean,
)

data class QuestProgress(val quest: Quest, val progress: Int) {
    val done: Boolean get() = progress >= quest.target
}

/**
 * Three quests a day, the same all day (seeded by date). The workout quest is always there,
 * because it's the main goal; the other two rotate so days don't feel identical.
 */
object Quests {

    fun forDate(date: LocalDate, habits: List<Habit>): List<Quest> {
        val pool = mutableListOf(
            Quest(QuestType.WALK, 1, "Walk the dog"),
            Quest(QuestType.WORD, 1, "Play today's word"),
            Quest(QuestType.CHECKIN, 1, "Do the evening check-in"),
        )
        if (habits.isNotEmpty()) {
            val target = minOf(habits.size, 2 + Math.floorMod(date.toEpochDay(), 2L).toInt())
            pool += Quest(QuestType.HABITS, target, "Complete $target habits")
        }
        if (habits.any { it.tier == Tier.HEAVY }) {
            pool += Quest(QuestType.HEAVY_HABIT, 1, "Complete a Heavy habit")
        }
        val random = Random(date.toEpochDay() * 31 + 7)
        return listOf(Quest(QuestType.WORKOUT, 1, "Do tonight's workout (keeper counts)")) +
            pool.shuffled(random).take(2)
    }

    fun progress(quest: Quest, facts: DayFacts): QuestProgress = QuestProgress(
        quest,
        when (quest.type) {
            QuestType.HABITS -> facts.habitsChecked
            QuestType.HEAVY_HABIT -> facts.heavyChecked
            QuestType.WORKOUT -> if (facts.trained) 1 else 0
            QuestType.WALK -> if (facts.walked) 1 else 0
            QuestType.WORD -> if (facts.wordPlayed) 1 else 0
            QuestType.CHECKIN -> if (facts.checkedIn) 1 else 0
        }.coerceAtMost(quest.target),
    )
}

// ---------------------------------------------------------------- achievements

data class Stats(
    val level: Int,
    val mains: Int,
    val keepers: Int,
    val walks: Int,
    val habitChecks: Int,
    val heavyChecks: Int,
    val wordsSolved: Int,
    val bestWordGuesses: Int?,
    val checkins: Int,
    val chests: Int,
    val rewardsRedeemed: Int,
    val longestStreak: Int,
    val comebacks: Int,
    val weekStreak: Int,
    val bonuses: Int = 0,
    val freezesUsed: Int = 0,
    /** Exercises logged with a camera form score of 90+ / 85+. */
    val form90: Int = 0,
    val form85: Int = 0,
    val strengthScore: Int = 0,
)

data class Achievement(
    val id: String,
    val emoji: String,
    val name: String,
    val description: String,
    val unlocked: (Stats) -> Boolean,
)

object Achievements {

    val all: List<Achievement> = listOf(
        Achievement("first_main", "💪", "First Rep", "Finish your first main session") { it.mains >= 1 },
        Achievement("mains_10", "🏋️", "Getting Strong", "Finish 10 main sessions") { it.mains >= 10 },
        Achievement("mains_25", "🦾", "Iron Habit", "Finish 25 main sessions") { it.mains >= 25 },
        Achievement("bonus_1", "💥", "Extra Credit", "Finish a bonus workout") { it.bonuses >= 1 },
        Achievement("bonus_10", "🦍", "Pump Club", "Finish 10 bonus workouts") { it.bonuses >= 10 },
        Achievement("keepers_10", "✨", "Keeper of the Flame", "Do 10 keepers") { it.keepers >= 10 },
        Achievement("walks_30", "🐕", "Good Walker", "Log 30 dog walks") { it.walks >= 30 },
        Achievement("streak_3", "🔥", "Warming Up", "Show up 3 days in a row") { it.longestStreak >= 3 },
        Achievement("streak_7", "🔥", "On Fire", "Show up 7 days in a row") { it.longestStreak >= 7 },
        Achievement("streak_30", "☄️", "Unstoppable", "Show up 30 days in a row") { it.longestStreak >= 30 },
        Achievement("weeks_4", "📅", "A Month of Mains", "4 weeks in a row with a main session") { it.weekStreak >= 4 },
        Achievement("freeze_used", "🧊", "Safety Net", "Have a streak freeze save your streak") { it.freezesUsed >= 1 },
        Achievement("form_clean", "🎯", "Clean Set", "Score 90+ on a camera form check") { it.form90 >= 1 },
        Achievement("form_master", "🥋", "Form Master", "Score 85+ on 10 form-checked exercises") { it.form85 >= 10 },
        Achievement("strength_25", "📈", "Getting There", "Reach a Strength Score of 25") { it.strengthScore >= 25 },
        Achievement("strength_50", "🏔️", "Halfway Up", "Reach a Strength Score of 50") { it.strengthScore >= 50 },
        Achievement("comeback", "🔄", "Welcome Back", "Come back after a break of 3+ days") { it.comebacks >= 1 },
        Achievement("habits_25", "✅", "Ticker", "Complete 25 habits") { it.habitChecks >= 25 },
        Achievement("habits_100", "💯", "Centurion", "Complete 100 habits") { it.habitChecks >= 100 },
        Achievement("heavy_10", "🪨", "Heavy Lifter", "Complete 10 Heavy habits") { it.heavyChecks >= 10 },
        Achievement("word_1", "🔤", "Wordsmith", "Solve your first daily word") { it.wordsSolved >= 1 },
        Achievement("word_3_guesses", "🧠", "Big Brain", "Solve a word in 3 guesses or fewer") { (it.bestWordGuesses ?: 99) <= 3 },
        Achievement("word_20", "📚", "Lexicon", "Solve 20 daily words") { it.wordsSolved >= 20 },
        Achievement("checkin_7", "📝", "Reflector", "Do 7 evening check-ins") { it.checkins >= 7 },
        Achievement("chest_1", "🎁", "Treasure!", "Open your first daily chest") { it.chests >= 1 },
        Achievement("chest_10", "👑", "Quest Master", "Open 10 daily chests") { it.chests >= 10 },
        Achievement("reward_1", "🛍️", "Treat Yourself", "Redeem your first reward") { it.rewardsRedeemed >= 1 },
        Achievement("level_5", "⭐", "Level 5", "Reach level 5") { it.level >= 5 },
        Achievement("level_10", "🌟", "Level 10", "Reach level 10") { it.level >= 10 },
    )

    fun newlyUnlocked(stats: Stats, alreadyUnlocked: Set<String>): List<Achievement> =
        all.filter { it.id !in alreadyUnlocked && it.unlocked(stats) }
}
