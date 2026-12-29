package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.StrengthScore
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
import com.nathancameron.habit.domain.game.CheckOutcome
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.Insights
import com.nathancameron.habit.domain.game.InsightsCalc
import com.nathancameron.habit.domain.game.HabitProgress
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
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.WeekRules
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

    /**
     * Saves profile edits made after setup (limitations, dumbbells, readiness). Starting levels
     * stay as set up, so editing a limitation never rewrites your progress.
     */
    suspend fun saveProfile(profile: Profile) {
        game.setFlag(FLAG_PROFILE, Onboarding.encode(profile))
    }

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
        habitProgress(date).filter { it.doneToday }.map { it.habit.id }.toSet()

    /** Count today, done today, and days done this week, for every habit. */
    suspend fun habitProgress(date: LocalDate = today()): List<HabitProgress> {
        val checks = game.checks()
        val weekStart = WeekRules.weekStart(date)
        return game.habits().map { h ->
            val mine = checks.filter { it.habitId == h.id }
            val perDay = mine.groupingBy { it.date }.eachCount()
            val today = perDay[date] ?: 0
            HabitProgress(
                habit = h,
                countToday = today,
                doneToday = today >= h.target,
                daysThisWeek = perDay.count { (d, n) -> n >= h.target && d >= weekStart && d <= date },
            )
        }
    }
    suspend fun unlockTimes(): Map<String, Long> = game.unlockTimes()

    // ------------------------------------------------------------ habits

    /**
     * One tap. For a count habit (target > 1) each tap adds one; XP and coins pay once, on the tap
     * that reaches the target. Taps past the target are ignored. Returns what happened.
     */
    suspend fun checkHabit(habitId: String, date: LocalDate = today()): CheckOutcome? {
        val habit = game.habits().firstOrNull { it.id == habitId } ?: return null
        val count = game.checks().count { it.habitId == habitId && it.date == date }
        if (count >= habit.target) return CheckOutcome(0, count, habit.target, completed = true)
        val check = HabitCheck(id(), habitId, date)
        val completes = count + 1 >= habit.target
        if (!completes) {
            game.checkHabit(check, null)
            return CheckOutcome(0, count + 1, habit.target, completed = false)
        }
        val xp = Streaks.habitXp(habit.tier, Streaks.multiplier(activeDates(), date))
        game.checkHabit(check, LedgerEntry(id(), date, LedgerSource.HABIT, check.id, xp, habit.tier.coins, habit.name))
        return CheckOutcome(xp, count + 1, habit.target, completed = true)
    }

    /** Undo one tap. If it un-completes the day, the check that paid out is the one removed (refunding it). */
    suspend fun uncheckHabit(habitId: String, date: LocalDate = today()) {
        val todays = game.checks().filter { it.habitId == habitId && it.date == date }
        if (todays.isEmpty()) return
        val paid = game.ledger().filter { it.source == LedgerSource.HABIT }.mapNotNull { it.sourceId }.toSet()
        val victim = todays.firstOrNull { it.id in paid } ?: todays.last()
        game.uncheckHabit(victim.id)
    }

    suspend fun saveHabit(
        id: String?,
        name: String,
        emoji: String,
        tier: Tier,
        perWeek: Int = 7,
        target: Int = 1,
        reminderMinute: Int? = null,
    ) {
        val existing = game.habits()
        val order = existing.firstOrNull { it.id == id }?.sortOrder ?: ((existing.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        game.upsertHabit(
            Habit(
                id = id ?: id(), name = name.trim(), emoji = emoji.ifBlank { "✅" }, tier = tier, sortOrder = order,
                perWeek = perWeek.coerceIn(1, 7), target = target.coerceIn(1, 50),
                reminderMinute = reminderMinute?.let { Math.floorMod(it, 24 * 60) },
            )
        )
    }

    suspend fun deleteHabit(habitId: String) = game.deleteHabit(habitId)

    // ------------------------------------------------------------ quests & chest

    suspend fun dayFacts(date: LocalDate = today()): DayFacts {
        val done = habitProgress(date).filter { it.doneToday }
        val activities = workout.activities().filter { it.date == date }
        return DayFacts(
            habitsChecked = done.size,
            heavyChecked = done.count { it.habit.tier == Tier.HEAVY },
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

    // ------------------------------------------------------------ progress & insights

    suspend fun insights(date: LocalDate = today()): Insights {
        val details = workout.sessionDetails()
        val activities = workout.activities()
        val ledger = game.ledger()
        val checks = game.checks()
        val habits = game.habits()
        val words = game.wordDays()
        val checkIns = game.checkIns()

        val completed: Map<String, Set<LocalDate>> = habits.associate { h ->
            h.id to checks.filter { it.habitId == h.id }.groupingBy { it.date }.eachCount()
                .filterValues { it >= h.target }.keys
        }
        val scores = mutableMapOf<LocalDate, Int>()
        fun bump(d: LocalDate, n: Int = 1) { scores[d] = (scores[d] ?: 0) + n }
        activities.forEach { bump(it.date) }
        completed.values.flatten().forEach { bump(it) }
        words.filter { it.guesses.isNotEmpty() }.forEach { bump(it.date) }
        checkIns.forEach { bump(it.date) }

        val xpByDate = mutableMapOf<LocalDate, Int>()
        details.forEach { xpByDate.merge(it.session.date, it.session.xp, Int::plus) }
        activities.filter { it.type == ActivityType.DOG_WALK }.forEach { xpByDate.merge(it.date, ActivityType.DOG_WALK.baseXp, Int::plus) }
        ledger.filter { it.xp > 0 }.forEach { xpByDate.merge(it.date, it.xp, Int::plus) }

        val entries = details.map { d ->
            ReplayEntry(d.session.date, d.session.createdAt, d.session.kind, d.exercises.map { it.toResult() })
        }
        return Insights(
            dayScores = scores,
            frozen = frozenDates(),
            weeklyXp = InsightsCalc.weeklyXp(xpByDate, date),
            habitRates = InsightsCalc.habitRates(habits, completed, date),
            exercises = InsightsCalc.exerciseInsights(entries, startingLevels()),
            moods = checkIns.sortedBy { it.date }.takeLast(14).map { it.date to it.mood },
            strength = StrengthScore.compute(entries, startingLevels(), date),
        )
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
        val details = workout.sessionDetails()
        val formScores = details.flatMap { d -> d.exercises.mapNotNull { it.formScore } }
        val replayEntries = details.map { d -> ReplayEntry(d.session.date, d.session.createdAt, d.session.kind, d.exercises.map { it.toResult() }) }
        return Stats(
            level = wallet().level.level,
            mains = activities.count { it.type == ActivityType.MAIN_SESSION },
            keepers = activities.count { it.type == ActivityType.KEEPER },
            walks = activities.count { it.type == ActivityType.DOG_WALK },
            // Completions are the checks that paid out (count habits take several taps per completion).
            habitChecks = ledger.count { it.source == LedgerSource.HABIT },
            heavyChecks = ledger.filter { it.source == LedgerSource.HABIT }.count { e ->
                habits[checks.firstOrNull { it.id == e.sourceId }?.habitId]?.tier == Tier.HEAVY
            },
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
            form90 = formScores.count { it >= 90 },
            form85 = formScores.count { it >= 85 },
            strengthScore = StrengthScore.compute(replayEntries, startingLevels(), today()).overall,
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
