package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Achievements
import com.nathancameron.habit.domain.game.DayFacts
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.GuessResult
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.LetterState.HIT
import com.nathancameron.habit.domain.game.LetterState.MISS
import com.nathancameron.habit.domain.game.LetterState.PRESENT
import com.nathancameron.habit.domain.game.QuestType
import com.nathancameron.habit.domain.game.Quests
import com.nathancameron.habit.domain.game.Stats
import com.nathancameron.habit.domain.game.Streaks
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.game.WordDay
import com.nathancameron.habit.domain.game.WordGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GameRulesTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private fun d(n: Long) = mon.plusDays(n)

    // ---- economy ----

    @Test fun walletAddsWorkoutsWalksAndLedger() {
        val ledger = listOf(
            LedgerEntry("a", mon, LedgerSource.HABIT, "h", 25, 10),
            LedgerEntry("b", mon, LedgerSource.REWARD, "r", 0, -30),
        )
        val w = Economy.wallet(listOf(100, 30), listOf(10, 10), ledger)
        assertEquals(100 + 30 + 20 + 25, w.totalXp)
        assertEquals(25 + 7 + 4 + 10 - 30, w.coins)
    }

    // ---- streaks ----

    @Test fun streakCountsAnyActivityAndTodayDoesNotBreakIt() {
        val days = setOf(d(0), d(1), d(2))
        assertEquals(3, Streaks.current(days, d(3)))
        assertEquals(3, Streaks.current(days, d(2)))
        assertEquals(0, Streaks.current(days, d(4)))
    }

    @Test fun longestAndComebacks() {
        val days = setOf(d(0), d(1), d(5), d(6), d(7), d(8), d(20))
        assertEquals(4, Streaks.longest(days))
        assertEquals(2, Streaks.comebacks(days))
    }

    @Test fun multiplierRewardsComebacksAndStreaksButNeverPunishes() {
        assertEquals(1.0, Streaks.multiplier(emptySet(), d(0)), 1e-9)
        assertEquals(2.0, Streaks.multiplier(setOf(d(0)), d(4)), 1e-9)
        assertEquals(1.1, Streaks.multiplier(setOf(d(0), d(1)), d(2)), 1e-9)
        assertEquals(50, Streaks.habitXp(Tier.MEDIUM, 2.0))
    }

    // ---- quests ----

    private val habits = listOf(
        Habit("1", "Teeth", "🪥", Tier.LIGHT, 0),
        Habit("2", "Tidy", "🧹", Tier.MEDIUM, 1),
        Habit("3", "Bed on time", "🛏️", Tier.HEAVY, 2),
    )

    @Test fun threeQuestsAlwaysIncludingWorkoutAndStableForADay() {
        val q = Quests.forDate(mon, habits)
        assertEquals(3, q.size)
        assertEquals(QuestType.WORKOUT, q.first().type)
        assertEquals(q, Quests.forDate(mon, habits))
        assertEquals(3, q.map { it.type }.toSet().size)
    }

    @Test fun questsVaryAcrossDays() {
        val distinct = (0L until 14L).map { Quests.forDate(d(it), habits).map { q -> q.type } }.toSet()
        assertTrue(distinct.size > 3)
    }

    @Test fun noHabitQuestsWithoutHabits() {
        (0L until 30L).forEach { n ->
            assertTrue(Quests.forDate(d(n), emptyList()).none { it.type == QuestType.HABITS || it.type == QuestType.HEAVY_HABIT })
        }
    }

    @Test fun questProgressCapsAtTarget() {
        val facts = DayFacts(habitsChecked = 5, heavyChecked = 0, trained = true, walked = false, wordPlayed = true, checkedIn = false)
        val q = Quests.forDate(mon, habits).map { Quests.progress(it, facts) }
        q.forEach { assertTrue(it.progress <= it.quest.target) }
        assertTrue(q.first().done)
    }

    // ---- achievements ----

    private val zero = Stats(1, 0, 0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0)

    @Test fun achievementIdsUnique() {
        assertEquals(Achievements.all.size, Achievements.all.map { it.id }.toSet().size)
    }

    @Test fun unlocksOnlyNewOnes() {
        val s = zero.copy(mains = 1, longestStreak = 3, bestWordGuesses = 3, wordsSolved = 1)
        val ids = Achievements.newlyUnlocked(s, setOf("first_main")).map { it.id }.toSet()
        assertEquals(setOf("streak_3", "word_1", "word_3_guesses"), ids)
        assertTrue(Achievements.newlyUnlocked(zero, emptySet()).isEmpty())
    }

    // ---- word game ----

    @Test fun answerListIsCleanFiveLetterWords() {
        assertTrue(WordGame.ANSWERS.size > 300)
        WordGame.ANSWERS.forEach { assertTrue(it, it.length == 5 && it.all { c -> c in 'A'..'Z' }) }
        assertEquals(WordGame.ANSWERS.size, WordGame.ANSWERS.toSet().size)
    }

    @Test fun dailyAnswerIsStableAndChanges() {
        assertEquals(WordGame.answerFor(mon), WordGame.answerFor(mon))
        val week = (0L until 7L).map { WordGame.answerFor(d(it)) }.toSet()
        assertEquals(7, week.size)
    }

    @Test fun evaluateHandlesRepeatedLetters() {
        assertEquals(listOf(HIT, HIT, HIT, HIT, HIT), WordGame.evaluate("APPLE", "APPLE"))
        // Answer has one E; the hit claims it, so the other Es are misses.
        assertEquals(listOf(MISS, MISS, MISS, MISS, HIT), WordGame.evaluate("EERIE", "HOUSE"))
        assertEquals(listOf(PRESENT, MISS, MISS, PRESENT, MISS), WordGame.evaluate("ELBOW", "HOUSE"))
        // SPEED vs ABIDE: E present once only, D present.
        assertEquals(listOf(MISS, MISS, PRESENT, MISS, PRESENT), WordGame.evaluate("SPEED", "ABIDE"))
    }

    @Test fun guessValidationAndFinishing() {
        val answer = WordGame.answerFor(mon)
        var day = WordDay(mon, emptyList())
        assertTrue(WordGame.guess(day, "abc") is GuessResult.Rejected)
        assertTrue(WordGame.guess(day, "ab1de") is GuessResult.Rejected)
        day = (WordGame.guess(day, answer.lowercase()) as GuessResult.Accepted).day
        assertTrue(day.solved && day.finished)
        assertEquals(60 to 10, WordGame.reward(day))
        assertTrue(WordGame.guess(day, "QQQQQ") is GuessResult.Rejected)
    }

    @Test fun losingStillPaysALittle() {
        var day = WordDay(mon, emptyList())
        listOf("QQQQQ", "WWWWW", "XXXXX", "ZZZZZ", "JJJJJ", "VVVVV").forEach {
            day = (WordGame.guess(day, it) as GuessResult.Accepted).day
        }
        assertTrue(day.finished)
        assertFalse(day.solved)
        assertEquals(10 to 2, WordGame.reward(day))
    }

    @Test fun keyboardKeepsBestState() {
        val answer = WordGame.answerFor(mon)
        val miss = ('A'..'Z').first { it !in answer }
        val day = WordDay(mon, listOf("$miss$miss$miss$miss$miss", answer))
        val kb = WordGame.keyboard(day)
        assertEquals(MISS, kb[miss])
        answer.forEach { assertEquals(HIT, kb[it]) }
    }
}
