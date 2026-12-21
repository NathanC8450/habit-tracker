package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.QuestType
import com.nathancameron.habit.domain.game.Tier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FlexibleHabitTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private var date = mon
    private val repo = FakeGameRepo()
    private val game = GameService(repo, FakeRepo()) { date }

    private fun water() = runBlocking {
        game.saveHabit(null, "Water", "💧", Tier.LIGHT, target = 3)
        repo.habits.values.single { it.name == "Water" }
    }

    @Test fun countHabitPaysOnceOnTheCompletingTap() = runBlocking {
        val h = water()
        assertEquals(1, game.checkHabit(h.id)!!.count)
        assertEquals(0, repo.ledger.size)
        val second = game.checkHabit(h.id)!!
        assertFalse(second.completed)
        val third = game.checkHabit(h.id)!!
        assertTrue(third.completed)
        assertEquals(10, third.xp)
        assertEquals(0, game.checkHabit(h.id)!!.xp) // past the target: ignored
        assertEquals(3, repo.checks.size)
        assertTrue(h.id in game.checkedHabitIds())
    }

    @Test fun undoAfterCompletingRefundsAndReopensTheDay() = runBlocking {
        val h = water()
        repeat(3) { game.checkHabit(h.id) }
        game.uncheckHabit(h.id)
        assertEquals(0, repo.ledger.count { it.source == LedgerSource.HABIT })
        assertEquals(2, repo.checks.size)
        assertFalse(h.id in game.checkedHabitIds())
        val redo = game.checkHabit(h.id)!!
        assertTrue(redo.completed && redo.xp > 0)
    }

    @Test fun partialProgressDoesNotCountForQuestsOrStats() = runBlocking {
        val h = water()
        game.checkHabit(h.id)
        assertEquals(0, game.dayFacts().habitsChecked)
        repeat(2) { game.checkHabit(h.id) }
        assertEquals(1, game.dayFacts().habitsChecked)
        assertEquals(1, game.stats().habitChecks)
    }

    @Test fun weeklyHabitTracksDaysThisWeek() = runBlocking {
        game.saveHabit(null, "Gym", "🏋️", Tier.HEAVY, perWeek = 3)
        val h = repo.habits.values.single()
        game.checkHabit(h.id)
        date = mon.plusDays(2); game.checkHabit(h.id)
        date = mon.plusDays(4); game.checkHabit(h.id)
        val p = game.habitProgress().single()
        assertEquals(3, p.daysThisWeek)
        assertTrue(p.weekGoalMet)
        date = mon.plusDays(7) // next Monday: a fresh week
        assertEquals(0, game.habitProgress().single().daysThisWeek)
    }

    @Test fun saveClampsValuesAndNormalisesReminder() = runBlocking {
        game.saveHabit(null, "X", "", Tier.LIGHT, perWeek = 12, target = 0, reminderMinute = -30)
        val h = repo.habits.values.single()
        assertEquals(7, h.perWeek)
        assertEquals(1, h.target)
        assertEquals(24 * 60 - 30, h.reminderMinute)
        assertEquals("Daily", h.scheduleLabel)
        assertEquals("3 times a week, 8 times a day", h.copy(perWeek = 3, target = 8).scheduleLabel)
    }

    @Test fun heavyQuestCountsCompletedHeavyHabits() = runBlocking {
        game.saveHabit(null, "Phone down", "📵", Tier.HEAVY)
        val h = repo.habits.values.single()
        game.checkHabit(h.id)
        assertEquals(1, game.dayFacts().heavyChecked)
        assertEquals(1, game.stats().heavyChecks)
        assertTrue(QuestType.HEAVY_HABIT in QuestType.values())
    }
}
