package com.nathancameron.habit.domain

import com.nathancameron.habit.data.CheckIn
import com.nathancameron.habit.data.GameRepository
import com.nathancameron.habit.data.HabitCheck
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.Goal
import com.nathancameron.habit.domain.game.GuessResult
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.QuestType
import com.nathancameron.habit.domain.game.Reward
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.game.WordDay
import com.nathancameron.habit.domain.game.WordGame
import com.nathancameron.habit.domain.workout.Program
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FakeGameRepo : GameRepository {
    val habits = linkedMapOf<String, Habit>()
    val checks = mutableListOf<HabitCheck>()
    val ledger = mutableListOf<LedgerEntry>()
    val rewards = linkedMapOf<String, Reward>()
    val words = mutableMapOf<LocalDate, WordDay>()
    val checkIns = mutableMapOf<LocalDate, CheckIn>()
    val unlocked = mutableSetOf<String>()
    val flags = mutableMapOf<String, String>()

    override fun observeHabits(): Flow<List<Habit>> = emptyFlow()
    override fun observeChecks(): Flow<List<HabitCheck>> = emptyFlow()
    override fun observeLedger(): Flow<List<LedgerEntry>> = emptyFlow()
    override fun observeRewards(): Flow<List<Reward>> = emptyFlow()
    override fun observeWordDays(): Flow<List<WordDay>> = emptyFlow()
    override fun observeCheckIns(): Flow<List<CheckIn>> = emptyFlow()
    override fun observeUnlocked(): Flow<Map<String, Long>> = emptyFlow()

    override suspend fun habits() = habits.values.sortedBy { it.sortOrder }
    override suspend fun checks() = checks.toList()
    override suspend fun ledger() = ledger.toList()
    override suspend fun rewards() = rewards.values.toList()
    override suspend fun wordDays() = words.values.toList()
    override suspend fun checkIns() = checkIns.values.toList()
    override suspend fun unlockTimes() = unlocked.associateWith { 0L }

    override suspend fun upsertHabit(habit: Habit) { habits[habit.id] = habit }
    override suspend fun deleteHabit(habitId: String) { habits.remove(habitId) }
    override suspend fun checkHabit(check: HabitCheck, entry: LedgerEntry?) { checks += check; entry?.let { ledger += it } }
    override suspend fun uncheckHabit(checkId: String) {
        checks.removeAll { it.id == checkId }
        ledger.removeAll { it.source == LedgerSource.HABIT && it.sourceId == checkId }
    }
    override suspend fun addLedger(entries: List<LedgerEntry>) { ledger += entries }
    override suspend fun saveWordDay(day: WordDay, reward: LedgerEntry?) { words[day.date] = day; reward?.let { ledger += it } }
    override suspend fun saveCheckIn(checkIn: CheckIn, reward: LedgerEntry?) { checkIns[checkIn.date] = checkIn; reward?.let { ledger += it } }
    override suspend fun upsertReward(reward: Reward) { rewards[reward.id] = reward }
    override suspend fun deleteReward(rewardId: String) { rewards.remove(rewardId) }
    override suspend fun unlock(achievementIds: List<String>, rewards: List<LedgerEntry>) { unlocked += achievementIds; ledger += rewards }
    override suspend fun flag(key: String) = flags[key]
    override suspend fun setFlag(key: String, value: String) { flags[key] = value }
}

class GameServiceTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private var date = mon
    private val workoutRepo = FakeRepo()
    private val repo = FakeGameRepo()
    private val workout = WorkoutService(workoutRepo) { date }
    private val game = GameService(repo, workoutRepo) { date }

    private fun seeded() = runBlocking {
        game.completeOnboarding(Profile(), Onboarding.suggestedFor(Goal.STRENGTH))
        repo.habits.values.toList()
    }

    @Test fun seedsOnceWithDefaults() = runBlocking {
        game.ensureSeeded()
        game.ensureSeeded()
        assertTrue(repo.habits.isEmpty())
        assertEquals(GameService.DEFAULT_REWARDS.size, repo.rewards.size)
        assertEquals("1", repo.flags[GameService.FLAG_CELEBRATED_LEVEL])
    }

    @Test fun checkingPaysByTierOncePerDayAndUndoRefunds() = runBlocking {
        val heavy = seeded().first { it.tier == Tier.HEAVY }
        assertEquals(50, game.checkHabit(heavy.id)!!.xp)
        assertEquals(0, game.checkHabit(heavy.id)!!.xp)
        assertEquals(50, game.wallet().totalXp)
        assertEquals(Tier.HEAVY.coins, game.wallet().coins)
        game.uncheckHabit(heavy.id)
        assertEquals(0, game.wallet().totalXp)
    }

    @Test fun comebackDoublesHabitXp() = runBlocking {
        val light = seeded().first { it.tier == Tier.LIGHT }
        game.checkHabit(light.id)
        date = mon.plusDays(4)
        assertEquals(20, game.checkHabit(light.id)!!.xp)
    }

    @Test fun workoutsCountInWalletAndQuests() = runBlocking {
        seeded()
        val keeper = Program.keeperFor(mon)
        workout.logSession(keeper, emptyList())
        workout.setWalk(true)
        val w = game.wallet()
        assertEquals(30 + 10, w.totalXp)
        assertEquals(7 + Economy.WALK_COINS, w.coins)
        assertTrue(game.quests().first { it.quest.type == QuestType.WORKOUT }.done)
    }

    @Test fun chestOnlyOpensWhenAllQuestsDoneAndOnlyOnce() = runBlocking {
        val habits = seeded()
        assertFalse(game.claimChest())
        // Satisfy every possible quest type for today.
        workout.logSession(Program.keeperFor(mon), emptyList())
        workout.setWalk(true)
        habits.forEach { game.checkHabit(it.id) }
        game.guessWord(WordGame.answerFor(mon))
        game.saveCheckIn(4, "Did my keeper")
        assertTrue(game.quests().all { it.done })
        assertTrue(game.claimChest())
        assertFalse(game.claimChest())
        assertTrue(game.chestClaimed())
    }

    @Test fun wordGamePaysWhenFinished() = runBlocking {
        val answer = WordGame.answerFor(mon)
        val wrong = WordGame.ANSWERS.first { it != answer }
        assertTrue(game.guessWord(wrong) is GuessResult.Accepted)
        assertTrue(repo.ledger.none { it.source == LedgerSource.WORD })
        game.guessWord(answer)
        assertEquals(50, repo.ledger.single { it.source == LedgerSource.WORD }.xp)
        assertTrue(game.guessWord("ABCDE") is GuessResult.Rejected)
    }

    @Test fun checkInPaysOnlyOnceButCanBeEdited() = runBlocking {
        assertTrue(game.saveCheckIn(3, "ok"))
        assertFalse(game.saveCheckIn(5, "actually great"))
        assertEquals(5, game.checkIn()!!.mood)
        assertEquals(1, repo.ledger.count { it.source == LedgerSource.CHECKIN })
    }

    @Test fun redeemNeedsEnoughCoins() = runBlocking {
        seeded()
        val cheapest = repo.rewards.values.minBy { it.cost }
        val r = game.redeem(cheapest.id)
        assertTrue(r is RedeemResult.NotEnough)
        repo.ledger += LedgerEntry("x", mon, LedgerSource.CHEST, "bonus", 0, 1000)
        val ok = game.redeem(cheapest.id) as RedeemResult.Redeemed
        assertEquals(1000 - cheapest.cost, ok.coinsLeft)
    }

    @Test fun achievementsUnlockOnceAndPayCoins(): Unit = runBlocking {
        seeded()
        game.guessWord(WordGame.answerFor(mon))
        val first = game.evaluateAchievements().map { it.id }
        assertTrue("word_1" in first && "word_3_guesses" in first)
        assertTrue(game.evaluateAchievements().isEmpty())
        assertEquals(first.size * Economy.ACHIEVEMENT_COINS, repo.ledger.filter { it.source == LedgerSource.ACHIEVEMENT }.sumOf { it.coins })
    }

    @Test fun levelUpCelebratedOnce() = runBlocking {
        seeded()
        assertNull(game.pendingLevelUp())
        repo.ledger += LedgerEntry("x", mon, LedgerSource.CHEST, "bonus", 200, 0)
        assertEquals(2, game.pendingLevelUp())
        game.markLevelCelebrated(2)
        assertNull(game.pendingLevelUp())
    }

    @Test fun showingUpAnywhereCountsAsActive() = runBlocking {
        game.saveCheckIn(3, "")
        date = mon.plusDays(1)
        game.guessWord("QQQQQ")
        assertEquals(setOf(mon, mon.plusDays(1)), game.activeDates())
    }

    @Test fun onboardingSavesProfileAddsHabitsOnceAndFeedsReplay() = runBlocking {
        assertTrue(game.needsOnboarding())
        val profile = Profile(name = "Nathan", heightCm = 180, pushups = com.nathancameron.habit.domain.game.PushupBand.THREE_TEN,
            experience = com.nathancameron.habit.domain.game.Experience.SOME, joints = setOf(com.nathancameron.habit.domain.game.Joint.KNEES))
        val picks = Onboarding.suggestedFor(Goal.STRENGTH)
        game.completeOnboarding(profile, picks)
        game.completeOnboarding(profile, picks)
        assertFalse(game.needsOnboarding())
        assertEquals(picks.size, repo.habits.size)
        assertEquals(profile, game.profile())
        val w = WorkoutService(workoutRepo, { game.startingLevels() }) { date }
        val levels = w.recomputeLevels()
        assertEquals(2, levels["push_up"])
        assertEquals(1, levels["goblet_box_squat"]) // knees flagged → supported version
        assertEquals(2, levels["rdl"])
        assertEquals(2, w.planSession("main_a").exercises.first { it.exercise.id == "push_up" }.level)
    }
}
