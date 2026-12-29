package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.workout.CustomExercises
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.LoadEntry
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.Recovery
import com.nathancameron.habit.domain.workout.RecoveryNote
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SessionLoggingTest {
    private val day = LocalDate.of(2026, 12, 29)
    private fun result(id: String, level: Int, reps: List<Int>, status: ExerciseStatus = ExerciseStatus.DONE, reason: SkipReason? = null) =
        ExerciseResult(id, level, reps, Effort.GOOD, jointPain = false, status = status, skipReason = reason)

    @Test fun skippedExercisesDontMoveLevelsUnlessItWasPain() {
        val top = Program.exercises.getValue("push_up").level(2).max
        val levelUp = ReplayEntry(day, 1, SessionKind.MAIN, listOf(result("push_up", 2, List(3) { top })))
        val skippedTired = ReplayEntry(day.plusDays(2), 2, SessionKind.MAIN, listOf(result("push_up", 3, emptyList(), ExerciseStatus.SKIPPED, SkipReason.TOO_TIRED)))
        assertEquals(3, LevelReplay.replay(listOf(levelUp, skippedTired))["push_up"])
        val skippedPain = ReplayEntry(day.plusDays(2), 2, SessionKind.MAIN, listOf(result("push_up", 3, emptyList(), ExerciseStatus.SKIPPED, SkipReason.JOINT_PAIN)))
        assertEquals(2, LevelReplay.replay(listOf(levelUp, skippedPain))["push_up"])
    }

    @Test fun extrasAndCustomExercisesNeverLevelUp() {
        val top = Program.exercises.getValue("db_curl").level(1).max
        val extra = ReplayEntry(day, 1, SessionKind.EXTRA, listOf(result("db_curl", 1, List(3) { top })))
        assertNull(LevelReplay.replay(listOf(extra))["db_curl"])
        val custom = ReplayEntry(day, 1, SessionKind.MAIN, listOf(result(CustomExercises.id("Pull-ups"), 1, listOf(5, 5))))
        assertTrue(LevelReplay.replay(listOf(custom)).isEmpty())
    }

    @Test fun customIdsAreStableSlugs() {
        assertEquals("custom:pull_ups_at_the_park", CustomExercises.id("  Pull-ups at the park! "))
        val e = CustomExercises.exercise("Pull-ups", com.nathancameron.habit.domain.workout.Measure.REPS, 3, 5, 8)
        assertEquals(1, e.maxLevel)
    }

    @Test fun levelNamesGiveTheirDumbbellWeight() {
        val rdl = Program.exercises.getValue("rdl")
        assertEquals(8.0, Program.levelWeightKg(rdl.level(1))!!, 0.0) // "2 × 8 kg RDL"
        assertEquals(20.0, Program.levelWeightKg(rdl.level(3))!!, 0.0)
        assertNull(Program.levelWeightKg(Program.exercises.getValue("push_up").level(1)))
    }

    @Test fun hardWorkYesterdayMeansRestToday() {
        val arms = listOf(LoadEntry(day.minusDays(1), MuscleGroup.ARMS, 9, SessionKind.BONUS))
        val note = Recovery.noteFor(MuscleGroup.ARMS, arms, day)
        assertTrue(note is RecoveryNote.Resting)
        assertEquals(day.plusDays(1), (note as RecoveryNote.Resting).readyOn)
        assertTrue(Recovery.describe(note, day).contains("tomorrow"))
        // Two days later it's fine again.
        assertNull(Recovery.noteFor(MuscleGroup.ARMS, arms, day.plusDays(1)))
    }

    @Test fun keeperSetsCountHalfAndLightDaysDontTrigger() {
        val keeper = listOf(LoadEntry(day.minusDays(1), MuscleGroup.LEGS, 6, SessionKind.KEEPER)) // 3 effective sets
        assertNull(Recovery.noteFor(MuscleGroup.LEGS, keeper, day))
    }

    @Test fun tooMuchInOneDayAndNoDaysOff() {
        val big = listOf(LoadEntry(day, MuscleGroup.ARMS, 12, SessionKind.BONUS))
        assertTrue(Recovery.noteFor(MuscleGroup.ARMS, big, day) is RecoveryNote.EnoughToday)
        val daily = (0L..3L).map { LoadEntry(day.minusDays(it), MuscleGroup.CORE, 2, SessionKind.KEEPER) }
        assertTrue(Recovery.noteFor(MuscleGroup.CORE, daily, day) is RecoveryNote.NoDayOff)
    }
}
