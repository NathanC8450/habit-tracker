package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.InsightsCalc
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.SessionKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InsightsTest {
    private val mon = LocalDate.of(2026, 12, 7)

    @Test fun weeklyXpBucketsByMondayOldestFirst() {
        val xp = mapOf(mon to 100, mon.plusDays(6) to 50, mon.minusDays(1) to 30, mon.minusWeeks(9) to 999)
        val weeks = InsightsCalc.weeklyXp(xp, mon.plusDays(2))
        assertEquals(8, weeks.size)
        assertEquals(mon to 150, weeks.last())
        assertEquals(mon.minusWeeks(1) to 30, weeks[6])
        assertTrue(weeks.none { it.second == 999 })
    }

    @Test fun habitRatesJudgeWeeklyHabitsFairly() {
        val daily = Habit("d", "Teeth", "🪥", Tier.LIGHT, 0)
        val weekly = Habit("w", "Gym", "🏋️", Tier.HEAVY, 1, perWeek = 3)
        val today = mon.plusDays(27)
        val dailyDone = (0L until 14L).map { today.minusDays(it) }.toSet()
        val weeklyDone = (0L until 4L).flatMap { w -> listOf(0L, 2L, 4L).map { mon.plusWeeks(w).plusDays(it) } }.toSet()
        val rates = InsightsCalc.habitRates(listOf(daily, weekly), mapOf("d" to dailyDone, "w" to weeklyDone), today)
        assertEquals(50, rates[0].percent)
        assertEquals(100, rates[1].percent)
    }

    @Test fun exerciseInsightsTrackLevelsAndBests() {
        val ex = Program.exercises.getValue("db_curl")
        fun entry(day: Long, level: Int, sets: List<Int>) =
            ReplayEntry(mon.plusDays(day), day, SessionKind.BONUS, listOf(ExerciseResult(ex.id, level, sets, Effort.GOOD, false)))
        val entries = listOf(entry(0, 1, listOf(12, 12, 12)), entry(3, 2, listOf(13, 12, 12)), entry(6, 2, listOf(14, 15, 13)))
        val insight = InsightsCalc.exerciseInsights(entries, emptyMap()).single()
        assertEquals(3, insight.sessions)
        // L1 (8–12) maxed at 12s → level 2. L2 (12–15) never had every set at 15 → holds.
        assertEquals(2, insight.currentLevel)
        assertEquals(listOf(2), insight.changes.map { it.level })
        assertEquals(mon, insight.changes.single().date)
        assertEquals(2, insight.best!!.level)
        assertEquals(15, insight.best!!.value)
    }

    @Test fun replayStillMatchesTimeline() {
        val ex = Program.exercises.getValue("push_up")
        val e = ReplayEntry(mon, 0, SessionKind.MAIN, listOf(ExerciseResult(ex.id, 2, listOf(12, 12, 12), Effort.GOOD, false)))
        assertEquals(3, LevelReplay.replay(listOf(e), mapOf(ex.id to 2))[ex.id])
        assertEquals(1, LevelReplay.timeline(listOf(e), mapOf(ex.id to 2)).size)
    }

    @Test fun serviceBuildsInsightsFromEverything() = runBlocking {
        val repo = FakeGameRepo()
        val workout = FakeRepo()
        val game = GameService(repo, workout) { mon }
        game.saveHabit(null, "Teeth", "🪥", Tier.LIGHT)
        game.checkHabit(repo.habits.keys.single())
        game.saveCheckIn(4, "good")
        WorkoutService(workout) { mon }.setWalk(true)
        val i = game.insights()
        assertEquals(3, i.dayScores[mon])
        assertEquals(1, i.habitRates.single().done)
        assertEquals(listOf(mon to 4), i.moods)
        assertTrue(i.weeklyXp.last().second >= 10 + 20 + 10)
    }
}
