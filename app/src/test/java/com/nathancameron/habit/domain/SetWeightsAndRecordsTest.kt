package com.nathancameron.habit.domain

import com.nathancameron.habit.data.db.SetWeights
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseProgress
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SetWeightsAndRecordsTest {
    private val day = LocalDate.of(2026, 12, 29)

    private fun curl(level: Int, reps: List<Int>, kg: List<Double?> = emptyList()) =
        ExerciseResult("db_curl", level, reps, Effort.GOOD, jointPain = false, setWeights = kg)

    @Test fun setWeightsRoundTrip() {
        assertNull(SetWeights.encode(listOf(null, null)))
        assertEquals("8,8.5,", SetWeights.encode(listOf(8.0, 8.5, null)))
        assertEquals(listOf(8.0, 8.5, null), SetWeights.decode("8,8.5,", 3, null))
        // Logs from before per-set weights repeat their one weight on every set.
        assertEquals(listOf(6.0, 6.0), SetWeights.decode(null, 2, 6.0))
    }

    @Test fun topWeightIsTheHeaviestSet() {
        assertEquals(10.0, curl(1, listOf(8, 8, 6), listOf(8.0, 10.0, 9.0)).topWeightKg!!, 0.0)
        assertNull(curl(1, listOf(8)).topWeightKg)
    }

    @Test fun progressMarksRecordsButNotTheFirstDay() {
        val points = ExerciseProgress.points(
            listOf(
                day.plusDays(4) to curl(1, listOf(10, 10), listOf(8.0, 8.0)), // same best, same weight
                day to curl(1, listOf(8, 8), listOf(8.0, 8.0)),
                day.plusDays(2) to curl(1, listOf(10, 9), listOf(8.0, 8.0)), // more reps
                day.plusDays(6) to curl(1, listOf(8, 8), listOf(10.0, 10.0)), // heavier
                day.plusDays(7) to curl(2, listOf(0), emptyList()).copy(status = ExerciseStatus.SKIPPED, setValues = emptyList()),
            ),
        )
        assertEquals(listOf(day, day.plusDays(2), day.plusDays(4), day.plusDays(6)), points.map { it.date })
        assertEquals(listOf(false, true, false, true), points.map { it.record })
    }

    @Test fun recordsAreReportedAfterAWorkoutAndLastTimeIsPlanned() = runBlocking {
        val repo = FakeRepo()
        val service = WorkoutService(repo) { day.plusDays(3) }
        service.logSession(Program.extra, listOf(curl(1, listOf(8, 8, 8), listOf(8.0, 8.0, 8.0))), day)

        val planned = service.planExercise(Program.extra, "db_curl")
        assertEquals(listOf(8, 8, 8), planned.last?.values)
        assertEquals(listOf(8.0, 8.0, 8.0), planned.last?.weights)

        val outcome = service.logSession(Program.extra, listOf(curl(1, listOf(8, 8, 8), listOf(8.0, 10.0, 10.0))), day.plusDays(2))
        assertEquals(1, outcome.records.size)
        assertTrue(outcome.records.single().contains("10 kg"))

        val again = service.logSession(Program.extra, listOf(curl(1, listOf(8, 8, 8), listOf(8.0, 8.0, 8.0))), day.plusDays(3))
        assertTrue(again.records.isEmpty())
    }

    @Test fun historyCanRewriteRemoveAndAddExercises() = runBlocking {
        val repo = FakeRepo()
        val service = WorkoutService(repo) { day }
        service.logSession(Program.extra, listOf(curl(1, listOf(8, 8))), day)
        val log = repo.exercises.single()

        service.replaceExercise(log.id, log.toResult().copy(status = ExerciseStatus.MISSED, setValues = listOf(6, 5), setWeights = listOf(7.5, 7.5)))
        val edited = repo.exercises.single()
        assertEquals(ExerciseStatus.MISSED, edited.status)
        assertEquals(7.5, edited.weightKg!!, 0.0)

        val session = repo.sessions.single()
        service.addExerciseToSession(session.id, SessionKind.EXTRA, "push_up")
        assertEquals(2, repo.exercises.size)

        service.removeExercise(edited.id)
        assertFalse(repo.exercises.any { it.id == edited.id })
        assertEquals("push_up", repo.exercises.single().exerciseId)
    }
}
