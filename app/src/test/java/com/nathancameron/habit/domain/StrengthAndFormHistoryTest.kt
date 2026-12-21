package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.InsightsCalc
import com.nathancameron.habit.domain.game.StrengthScore
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.SessionKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StrengthAndFormHistoryTest {
    private val today = LocalDate.of(2026, 12, 21)

    @Test fun exerciseScoreCountsLevelsAndRepsWithin() {
        val curl = Program.exercises.getValue("db_curl") // 4 levels, L1 8–12
        assertEquals(0.0, StrengthScore.exerciseScore(curl, 1, null), 1e-9)
        assertEquals(12.5, StrengthScore.exerciseScore(curl, 1, listOf(10, 10, 10)), 1e-9) // halfway through L1 of 4
        assertEquals(100.0, StrengthScore.exerciseScore(curl, 4, listOf(15, 15, 15)), 1e-9)
        assertEquals(75.0, StrengthScore.exerciseScore(curl, 4, listOf(5)), 1e-9) // below range clamps to 0 within
    }

    @Test fun nothingLoggedIsZeroAndTopOfEveryLadderIs100() {
        assertEquals(0, StrengthScore.compute(emptyList(), emptyMap(), today).overall)
        val maxed = Program.exercises.values.associate { it.id to it.maxLevel }
        val entries = listOf(ReplayEntry(today, 0, SessionKind.MAIN, Program.exercises.values.map {
            ExerciseResult(it.id, it.maxLevel, List(it.sets) { _ -> it.level(it.maxLevel).max }, Effort.GOOD, false)
        }))
        val r = StrengthScore.compute(entries, maxed, today)
        assertEquals(100, r.overall)
        MuscleGroup.values().forEach { assertEquals(it.name, 100, r.byGroup[it]) }
    }

    @Test fun monthChangeComparesWithThirtyDaysAgo() {
        val curl = Program.exercises.getValue("db_curl")
        val old = ReplayEntry(today.minusDays(40), 0, SessionKind.BONUS, listOf(ExerciseResult(curl.id, 1, listOf(12, 12, 12), Effort.GOOD, false)))
        val recent = ReplayEntry(today.minusDays(2), 1, SessionKind.BONUS, listOf(ExerciseResult(curl.id, 2, listOf(15, 15, 15), Effort.GOOD, false)))
        val r = StrengthScore.compute(listOf(old, recent), emptyMap(), today)
        assertTrue(r.monthChange > 0)
        assertTrue(r.byGroup.getValue(MuscleGroup.ARMS) > r.byGroup.getValue(MuscleGroup.LEGS))
    }

    @Test fun formHistoryOnExerciseInsights() {
        val e = { day: Long, score: Int? -> ReplayEntry(today.plusDays(day), day, SessionKind.MAIN,
            listOf(ExerciseResult("push_up", 1, listOf(8, 8, 8), Effort.GOOD, false, formScore = score))) }
        val insight = InsightsCalc.exerciseInsights(listOf(e(0, 70), e(1, null), e(2, 90), e(3, 80)), emptyMap()).single()
        assertEquals(listOf(70, 90, 80), insight.formScores.map { it.second })
        assertEquals(80, insight.recentForm)
        assertEquals(90, insight.bestForm)
    }

    @Test fun formAchievementsUnlockFromLoggedScores() = runBlocking {
        val workout = FakeRepo()
        val game = GameService(FakeGameRepo(), workout) { today }
        val ws = WorkoutService(workout) { today }
        val t = Program.sessionA
        val planned = ws.planSession(t.id)
        ws.logSession(t, planned.exercises.map { ExerciseResult(it.exercise.id, it.level, it.targets, Effort.GOOD, false, formScore = 92) })
        val ids = game.evaluateAchievements().map { it.id }
        assertTrue("form_clean" in ids)
        assertTrue("form_master" !in ids)
        assertEquals(5, game.stats().form85)
        assertTrue(game.insights().strength!!.overall >= 0)
    }
}
