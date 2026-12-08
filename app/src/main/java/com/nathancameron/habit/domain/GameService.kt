package com.nathancameron.habit.domain

import com.nathancameron.habit.data.CheckIn
import com.nathancameron.habit.data.GameRepository
import com.nathancameron.habit.data.HabitCheck
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.game.Achievement
import com.nathancameron.habit.domain.game.Achievements
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.DayFacts
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.Freezes
import com.nathancameron.habit.domain.game.Gamification
import com.nathancameron.habit.domain.game.GuessResult
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.HabitSuggestion
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.QuestProgress
import com.nathancameron.habit.domain.game.Quests
import com.nathancameron.habit.domain.game.Reward
import com.nathancameron.habit.domain.game.Stats
import com.nathancameron.habit.domain.game.Streaks
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.game.Wallet
import com.nathancameron.habit.domain.game.WordDay
import com.nathancameron.habit.domain.game.WordGame
import java.time.LocalDate
import java.util.UUID

sealed interface FreezeResult {
    data class Bought(val held: Int) : FreezeResult
    data class NotEnough(val short: Int) : FreezeResult
    data object AtMax : FreezeResult
}

sealed interface RedeemResult {
    data class Redeemed(val reward: Reward, val coinsLeft: Int) : RedeemResult
    data class NotEnough(val short: Int) : RedeemResult
}

/** The game layer on top of habits, workouts and the ledger. Pure Kotlin, so it's unit-tested. */
class GameService(
    private val game: GameRepository,
    private val workout: WorkoutRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private fun id() = UUID.randomUUID().toString()

    fun currentDate(): LocalDate = today()

    // ------------------------------------------------------------ setup

    /** Default rewards and the level-up baseline. Habits come from the setup questionnaire. */
    suspend fun ensureSeeded() {
        if (game.flag(FLAG_SEEDED) != null) return
        DEFAULT_REWARDS.forEach { (emoji, name, cost) -> game.upsertReward(Reward(id(), name, emoji, cost)) }
        game.setFlag(FLAG_SEEDED, "1")
        // Don't throw a level-up party for XP earned before this version existed.
        if (game.flag(FLAG_CELEBRATED_LEVEL) == null) game.setFlag(FLAG_CELEBRATED_LEVEL, wallet().level.level.toString())
    }

    // ------------------------------------------------------------ setup questionnaire

    suspend fun needsOnboarding(): Boolean = game.flag(FLAG_ONBOARDED) == null

    suspend fun profile(): Profile? = game.flag(FLAG_PROFILE)?.let(Onboarding::decode)

    /** Baseline exercise levels the questionnaire picked (empty before setup). */
    suspend fun startingLevels(): Map<String, Int> = Onboarding.decodeLevels(game.flag(FLAG_STARTING_LEVELS))

    /**
     * Saves the answers, sets starting levels and adds the chosen habits (skipping any you already
     * have, so redoing setup never duplicates). The caller then replays workout levels.
     */
    suspend fun completeOnboarding(profile: Profile, habits: List<HabitSuggestion>) {
        ensureSeeded()
        game.setFlag(FLAG_PROFILE, Onboarding.encode(profile))
        game.setFlag(FLAG_STARTING_LEVELS, Onboarding.encodeLevels(Onboarding.startingLevels(profile)))
        val existing = game.habits()
        var order = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        habits.filter { s -> existing.none { it.name.equals(s.name, ignoreCase = true) } }.forEach { s ->
            game.upsertHabit(Habit(id(), s.name, s.emoji, s.tier, order++))
        }
        game.setFlag(FLAG_ONBOARDED, "1")
    }

    // ------------------------------------------------------------ totals

    suspend fun wallet(): Wallet {
        val activities = workout.activities()
        val sessionXps = workout.sessionDetails().map { it.session.xp }
        val walkXps = List(activities.count { it.type == ActivityType.DOG_WALK }) { ActivityType.DOG_WALK.baseXp }
        return Economy.wallet(sessionXps, walkXps, game.ledger())
    }

    /** Days you showed up at all: workout, walk, habit, word or check-in. */
    suspend fun activeDates(): Set<LocalDate> =
        (workout.activities().map { it.date } +
            game.checks().map { it.date } +
            game.wordDays().filter { it.guesses.isNotEmpty() }.map { it.date } +
            game.checkIns().map { it.date }).toSet()

    // ------------------------------------------------------------ reads for the UI

    suspend fun habits(): List<Habit> = game.habits()
    suspend fun rewards(): List<Reward> = game.rewards()
    suspend fun checkedHabitIds(date: LocalDate = today()): Set<String> =
        game.checks().filter { it.date == date }.map { it.habitId }.toSet()
    suspend fun unlockTimes(): Map<String, Long> = game.unlockTimes()

    // ------------------------------------------------------------ habits

    /** Returns the XP earned, or 0 if it was already ticked today. */
    suspend fun checkHabit(habitId: String, date: LocalDate = today()): Int {
        if (game.checks().any { it.habitId == habitId && it.date == date }) return 0
        val habit = game.habits().firstOrNull { it.id == habitId } ?: return 0
        val multiplier = Streaks.multiplier(activeDates(), date)
        val xp = Streaks.habitXp(habit.tier, multiplier)
        val check = HabitCheck(id(), habitId, date)
        game.checkHabit(check, LedgerEntry(id(), date, LedgerSource.HABIT, check.id, xp, habit.tier.coins, habit.name))
        return xp
    }

    suspend fun uncheckHabit(habitId: String, date: LocalDate = today()) {
        game.checks().firstOrNull { it.habitId == habitId && it.date == date }?.let { game.uncheckHabit(it.id) }
    }

    suspend fun saveHabit(id: String?, name: String, emoji: String, tier: Tier) {
        val existing = game.habits()
        val order = existing.firstOrNull { it.id == id }?.sortOrder ?: ((existing.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        game.upsertHabit(Habit(id ?: id(), name.trim(), emoji.ifBlank { "✅" }, tier, order))
    }

    suspend fun deleteHabit(habitId: String) = game.deleteHabit(habitId)

    // ------------------------------------------------------------ quests & chest

    suspend fun dayFacts(date: LocalDate = today()): DayFacts {
        val habits = game.habits().associateBy { it.id }
        val checks = game.checks().filter { it.date == date }
        val activities = workout.activities().filter { it.date == date }
        return DayFacts(
            habitsChecked = checks.size,
            heavyChecked = checks.count { habits[it.habitId]?.tier == Tier.HEAVY },
            trained = activities.any { it.type != ActivityType.DOG_WALK },
            walked = activities.any { it.type == ActivityType.DOG_WALK },
            wordPlayed = game.wordDays().any { it.date == date && it.finished },
            checkedIn = game.checkIns().any { it.date == date },
        )
    }

    suspend fun quests(date: LocalDate = today()): List<QuestProgress> {
        val facts = dayFacts(date)
        return Quests.forDate(date, game.habits()).map { Quests.progress(it, facts) }
    }

    suspend fun chestClaimed(date: LocalDate = today()): Boolean =
        game.ledger().any { it.source == LedgerSource.CHEST && it.sourceId == date.toString() }

    /** True if the chest was opened now. */
    suspend fun claimChest(date: LocalDate = today()): Boolean {
        if (chestClaimed(date) || !quests(date).all { it.done }) return false
        game.addLedger(listOf(LedgerEntry(id(), date, LedgerSource.CHEST, date.toString(), Economy.CHEST_XP, Economy.CHEST_COINS, "Daily chest")))
        return true
    }

    // ------------------------------------------------------------ word game

    suspend fun wordDay(date: LocalDate = today()): WordDay =
        game.wordDays().firstOrNull { it.date == date } ?: WordDay(date, emptyList())

    suspend fun guessWord(raw: String, date: LocalDate = today()): GuessResult {
        val result = WordGame.guess(wordDay(date), raw)
        if (result is GuessResult.Accepted) {
            val day = result.day
            val reward = if (day.finished) {
                val (xp, coins) = WordGame.reward(day)
                LedgerEntry(id(), date, LedgerSource.WORD, date.toString(), xp, coins, if (day.solved) "Solved in ${day.guesses.size}" else "Played")
            } else null
            game.saveWordDay(day, reward)
        }
        return result
    }

    // ------------------------------------------------------------ check-in

    suspend fun checkIn(date: LocalDate = today()): CheckIn? = game.checkIns().firstOrNull { it.date == date }

    /** Saves (or edits) today's check-in; only the first save of the day pays. */
    suspend fun saveCheckIn(mood: Int, text: String, date: LocalDate = today()): Boolean {
        val first = checkIn(date) == null
        val reward = if (first) LedgerEntry(id(), date, LedgerSource.CHECKIN, date.toString(), Economy.CHECKIN_XP, Economy.CHECKIN_COINS, "Check-in") else null
        game.saveCheckIn(CheckIn(date, mood.coerceIn(1, 5), text.trim()), reward)
        return first
    }

    // ------------------------------------------------------------ rewards shop

    suspend fun saveReward(id: String?, name: String, emoji: String, cost: Int) =
        game.upsertReward(Reward(id ?: id(), name.trim(), emoji.ifBlank { "🎁" }, cost.coerceAtLeast(1)))

    suspend fun deleteReward(rewardId: String) = game.deleteReward(rewardId)

    suspend fun redeem(rewardId: String, date: LocalDate = today()): RedeemResult? {
        val reward = game.rewards().firstOrNull { it.id == rewardId } ?: return null
        val coins = wallet().coins
        if (coins < reward.cost) return RedeemResult.NotEnough(reward.cost - coins)
        game.addLedger(listOf(LedgerEntry(id(), date, LedgerSource.REWARD, reward.id, 0, -reward.cost, reward.name)))
        return RedeemResult.Redeemed(reward, coins - reward.cost)
    }

    // ------------------------------------------------------------ streak freezes

    suspend fun frozenDates(): Set<LocalDate> = Freezes.decode(game.flag(FLAG_FROZEN))

    /** Freezes held right now: bought minus used. */
    suspend fun freezeTokens(): Int =
        game.ledger().count { it.source == LedgerSource.FREEZE } - frozenDates().size

    suspend fun currentStreak(date: LocalDate = today()): Int = Streaks.current(activeDates(), date, frozenDates())

    suspend fun buyFreeze(date: LocalDate = today()): FreezeResult {
        val held = freezeTokens()
        if (held >= Freezes.MAX_HELD) return FreezeResult.AtMax
        val coins = wallet().coins
        if (coins < Freezes.PRICE) return FreezeResult.NotEnough(Freezes.PRICE - coins)
        game.addLedger(listOf(LedgerEntry(id(), date, LedgerSource.FREEZE, id(), 0, -Freezes.PRICE, "Streak freeze")))
        return FreezeResult.Bought(held + 1)
    }

    /** Spends freezes on missed days just before today, if that saves the streak. Returns the days frozen. */
    suspend fun applyFreezes(date: LocalDate = today()): List<LocalDate> {
        val frozen = frozenDates()
        val days = Freezes.daysToFreeze(activeDates(), frozen, date, freezeTokens())
        if (days.isNotEmpty()) game.setFlag(FLAG_FROZEN, Freezes.encode(frozen + days))
        return days
    }

    // ------------------------------------------------------------ achievements & level-ups

    suspend fun stats(): Stats {
        val activities = workout.activities()
        val habits = game.habits().associateBy { it.id }
        val checks = game.checks()
        val words = game.wordDays()
        val ledger = game.ledger()
        val active = activeDates()
        val frozen = frozenDates()
        return Stats(
            level = wallet().level.level,
            mains = activities.count { it.type == ActivityType.MAIN_SESSION },
            keepers = activities.count { it.type == ActivityType.KEEPER },
            walks = activities.count { it.type == ActivityType.DOG_WALK },
            habitChecks = checks.size,
            heavyChecks = checks.count { habits[it.habitId]?.tier == Tier.HEAVY },
            wordsSolved = words.count { it.solved },
            bestWordGuesses = words.filter { it.solved }.minOfOrNull { it.guesses.size },
            checkins = game.checkIns().size,
            chests = ledger.count { it.source == LedgerSource.CHEST },
            rewardsRedeemed = ledger.count { it.source == LedgerSource.REWARD },
            longestStreak = Streaks.longest(active, frozen),
            comebacks = Streaks.comebacks(active),
            weekStreak = Gamification.weekStreak(activities, today()),
            bonuses = activities.count { it.type == ActivityType.BONUS },
            freezesUsed = frozen.size,
        )
    }

    /**
     * Unlocks anything newly earned and pays its coins. Call after anything that changes stats.
     * Unlocking can itself push you over a level (Level 5 → more coins → …), so it loops until stable.
     */
    suspend fun evaluateAchievements(date: LocalDate = today()): List<Achievement> {
        val unlockedNow = mutableListOf<Achievement>()
        repeat(3) {
            val fresh = Achievements.newlyUnlocked(stats(), game.unlocked())
            if (fresh.isEmpty()) return unlockedNow
            game.unlock(
                fresh.map { it.id },
                fresh.map { LedgerEntry(id(), date, LedgerSource.ACHIEVEMENT, it.id, 0, Economy.ACHIEVEMENT_COINS, it.name) },
            )
            unlockedNow += fresh
        }
        return unlockedNow
    }

    /** A level reached but not yet celebrated, if any. */
    suspend fun pendingLevelUp(): Int? {
        val level = wallet().level.level
        val celebrated = game.flag(FLAG_CELEBRATED_LEVEL)?.toIntOrNull() ?: 1
        return if (level > celebrated) level else null
    }

    suspend fun markLevelCelebrated(level: Int) = game.setFlag(FLAG_CELEBRATED_LEVEL, level.toString())

    companion object {
        const val FLAG_SEEDED = "seeded_v1"
        const val FLAG_CELEBRATED_LEVEL = "celebrated_level"
        const val FLAG_ONBOARDED = "onboarded"
        const val FLAG_PROFILE = "profile"
        const val FLAG_STARTING_LEVELS = "starting_levels"
        const val FLAG_FROZEN = "frozen_dates"
        val DEFAULT_REWARDS = listOf(
            Triple("🎮", "Guilt-free gaming hour", 150),
            Triple("🍕", "Takeaway night", 400),
            Triple("🛍️", "New gym gear", 1000),
        )
    }
}
