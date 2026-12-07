package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.TodayKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackfillAndHistoryTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private val repo = FakeRepo()
    private var date = mon.plusDays(3) // Thursday
    private val service = WorkoutService(repo) { date }

    private val squat = Program.exercises.getValue("goblet_box_squat")

    private fun squatTop(level: Int, effort: Effort = Effort.GOOD, pain: Boolean = false) =
        ExerciseResult(squat.id, level, List(squat.sets) { squat.level(level).max }, effort, pain)

    private fun squatMid(level: Int) = ExerciseResult(squat.id, level, listOf(9, 9, 9), Effort.GOOD, false)

    private val mainA get() = Program.sessionA
    private val keeper get() = Program.keepers.first()

    // ---- backfill ----

    @Test fun backfillUsesOnlyHistoryBeforeThatDate() = runBlocking {
        service.logSession(keeper, emptyList(), mon.minusDays(2))   // Saturday before
        service.logSession(keeper, emptyList(), date)               // today (Thu)
        // Backfill Wednesday: last training before it was 4 days earlier → comeback ×2,
        // and today's session must not count as "before".
        val outcome = service.logSession(keeper, emptyList(), date.minusDays(1))
        assertEquals(2.0, outcome.multiplier, 1e-9)
        assertEquals(60, outcome.xp)
    }

    @Test fun backfilledYesterdayStillMakesTodayDone() = runBlocking {
        service.logSession(keeper, emptyList(), date.minusDays(1))
        assertTrue(service.tonight().plan.kind != TodayKind.DONE)
        service.logSession(keeper, emptyList(), date)
        assertEquals(TodayKind.DONE, service.tonight().plan.kind)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotLogTheFuture(): Unit = runBlocking {
        service.logSession(keeper, emptyList(), date.plusDays(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotBackfillBeyondWindow(): Unit = runBlocking {
        service.logSession(keeper, emptyList(), date.minusDays(Program.BACKFILL_DAYS + 1))
    }

    @Test fun loggableDatesRunTodayBackwards() {
        val dates = service.loggableDates()
        assertEquals(date, dates.first())
        assertEquals(date.minusDays(Program.BACKFILL_DAYS), dates.last())
    }

    @Test fun pastWalkCanBeTickedAndUnticked() = runBlocking {
        service.setWalk(true, date.minusDays(2))
        assertTrue(date.minusDays(2) in repo.walks)
        service.setWalk(false, date.minusDays(2))
        assertTrue(repo.walks.isEmpty())
    }

    @Test fun backfilledLevelUpSlotsInBeforeLaterHold() = runBlocking {
        service.logSession(mainA, listOf(squatMid(1)), date)                 // today: hold at L1
        service.logSession(mainA, listOf(squatTop(1)), date.minusDays(2))    // earlier: maxed L1
        assertEquals(2, repo.levels[squat.id])
    }

    // ---- replay ----

    @Test fun replayOrdersByDateThenCreation() {
        val entries = listOf(
            ReplayEntry(mon.plusDays(2), 1, SessionKind.MAIN, listOf(squatTop(2, pain = true))), // later: pain → L1
            ReplayEntry(mon, 2, SessionKind.MAIN, listOf(squatTop(1))),                          // earlier: → L2
        )
        assertEquals(1, LevelReplay.replay(entries)[squat.id])
    }

    @Test fun replayIgnoresPainFreeKeepersAndHolds() {
        val entries = listOf(
            ReplayEntry(mon, 1, SessionKind.MAIN, listOf(squatTop(1))),
            ReplayEntry(mon.plusDays(1), 2, SessionKind.KEEPER, listOf(squatTop(2))),
            ReplayEntry(mon.plusDays(2), 3, SessionKind.MAIN, listOf(squatMid(2))),
        )
        assertEquals(2, LevelReplay.replay(entries)[squat.id])
    }

    @Test fun replayWithNoHistoryIsEmpty() {
        assertTrue(LevelReplay.replay(emptyList()).isEmpty())
    }

    // ---- edit & delete ----

    @Test fun deletingTheLevelUpSessionRestoresTheOldLevel() = runBlocking {
        service.logSession(mainA, listOf(squatTop(1)), date.minusDays(3))
        assertEquals(2, repo.levels[squat.id])
        service.deleteSession(repo.sessions.last().id)
        assertNull(repo.levels[squat.id])
        assertTrue(repo.activities().isEmpty())
    }

    @Test fun editingInJointPainStepsDownOnReplay() = runBlocking {
        service.logSession(mainA, listOf(squatTop(1)), date.minusDays(3))     // → L2
        service.logSession(mainA, listOf(squatMid(2)), date.minusDays(1))     // hold at L2
        assertEquals(2, repo.levels[squat.id])
        val log = repo.exercises.last()
        service.editExercise(log.id, log.setValues, log.effort, jointPain = true)
        assertEquals(1, repo.levels[squat.id])
    }

    @Test fun editingRepsToTopLevelsUp() = runBlocking {
        service.logSession(mainA, listOf(squatMid(1)), date)
        assertNull(repo.levels[squat.id])
        val log = repo.exercises.last()
        service.editExercise(log.id, listOf(12, 12, 12), Effort.GOOD, false)
        assertEquals(2, repo.levels[squat.id])
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeRepsRejected(): Unit = runBlocking {
        service.logSession(mainA, listOf(squatMid(1)), date)
        service.editExercise(repo.exercises.last().id, listOf(-1, 9, 9), Effort.GOOD, false)
    }

    @Test fun deletedMainNoLongerDecidesNextTemplate() = runBlocking {
        service.logSession(mainA, emptyList(), date.minusDays(3))
        service.logSession(Program.sessionB, emptyList(), date.minusDays(1))
        service.deleteSession(repo.sessions.last().id)
        // Last surviving main is A, so the next main is B again.
        assertEquals("main_b", Program.nextMain(repo.lastMainTemplateId()).id)
    }

    // ---- misc ----

    @Test fun restDefaults() {
        assertEquals(90, Program.restSecondsFor(SessionKind.MAIN))
        assertEquals(45, Program.restSecondsFor(SessionKind.KEEPER))
    }

    @Test fun snapshotCarriesTonightAndStreaks() = runBlocking {
        service.logSession(keeper, emptyList(), date.minusDays(2))
        service.logSession(keeper, emptyList(), date.minusDays(1))
        val snap = service.snapshot()
        assertEquals(2, snap.dayStreak)
        assertTrue(snap.tonight.plan.kind != TodayKind.DONE)
    }
}
