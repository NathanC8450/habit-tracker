package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Joint
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.Readiness
import com.nathancameron.habit.domain.game.ReadinessCheck
import com.nathancameron.habit.domain.workout.Adapt
import com.nathancameron.habit.domain.workout.Adapting
import com.nathancameron.habit.domain.workout.Advice
import com.nathancameron.habit.domain.workout.Dumbbells
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Lessons
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.OutsideWorkouts
import com.nathancameron.habit.domain.workout.PainScale
import com.nathancameron.habit.domain.workout.PainZone
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ProgressionEngine
import com.nathancameron.habit.domain.workout.Recovery
import com.nathancameron.habit.domain.workout.RecoveryNote
import com.nathancameron.habit.domain.workout.Restart
import com.nathancameron.habit.domain.workout.SetType
import com.nathancameron.habit.domain.workout.Supersets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SafetyAndPlanningTest {
    private val day = LocalDate.of(2026, 12, 29)
    private val pushUp = Program.exercises.getValue("push_up")

    private fun maxed(level: Int, pain: Int? = null, types: List<SetType> = emptyList(), values: List<Int>? = null) =
        ExerciseResult(
            "push_up", level, values ?: List(pushUp.sets) { pushUp.level(level).max }, Effort.GOOD,
            jointPain = (pain ?: 0) >= PainScale.RED_FROM, pain = pain, setTypes = types,
        )

    @Test fun painZonesFollowTheTrafficLight() {
        assertEquals(PainZone.GREEN, PainScale.zone(null))
        assertEquals(PainZone.GREEN, PainScale.zone(2))
        assertEquals(PainZone.AMBER, PainScale.zone(3))
        assertEquals(PainZone.AMBER, PainScale.zone(5))
        assertEquals(PainZone.RED, PainScale.zone(6))
    }

    @Test fun amberPainHoldsAndRedPainDrops() {
        assertTrue(ProgressionEngine.advise(pushUp, maxed(2)) is Advice.LevelUp)
        assertTrue(ProgressionEngine.advise(pushUp, maxed(2, pain = 4)) is Advice.Hold)
        val red = ProgressionEngine.advise(pushUp, maxed(2, pain = 7))
        assertTrue(red is Advice.LevelDown)
    }

    @Test fun warmUpAndDropSetsDontCountForLevels() {
        val top = pushUp.level(2).max
        // Warm-up first, then working sets at the top, then a weak drop set: still a level up.
        val types = listOf(SetType.WARM_UP) + List(pushUp.sets) { SetType.WORKING } + SetType.DROP
        val values = listOf(3) + List(pushUp.sets) { top } + 2
        assertTrue(ProgressionEngine.advise(pushUp, maxed(2, types = types, values = values)) is Advice.LevelUp)
        assertEquals(List(pushUp.sets) { top }, maxed(2, types = types, values = values).workingValues)
        assertEquals("W,N,D", SetType.encode(listOf(SetType.WARM_UP, SetType.WORKING, SetType.DROP)))
        assertNull(SetType.encode(listOf(SetType.WORKING, SetType.WORKING)))
        assertEquals(listOf(SetType.WARM_UP, SetType.WORKING), SetType.decode("W,N"))
    }

    @Test fun readinessNeedsEveryAnswerToClear() {
        val n = ReadinessCheck.QUESTIONS.size
        assertEquals(Readiness.UNANSWERED, ReadinessCheck.outcome(List(n) { null }))
        assertEquals(Readiness.CLEAR, ReadinessCheck.outcome(List(n) { false }))
        assertEquals(Readiness.CHECK_FIRST, ReadinessCheck.outcome(listOf(true) + List(n - 1) { null }))
    }

    @Test fun profileKeepsLimitationsKitAndReadiness() {
        val p = Profile(name = "N", joints = setOf(Joint.KNEES), readiness = Readiness.CLEAR, dumbbellsKg = listOf(10.0, 6.0, 8.0))
        val back = Onboarding.decode(Onboarding.encode(p))
        assertEquals(setOf(Joint.KNEES), back.joints)
        assertEquals(Readiness.CLEAR, back.readiness)
        assertEquals(listOf(6.0, 8.0, 10.0), back.dumbbellsKg)
        assertEquals(listOf(Joint.KNEES), Onboarding.jointsFor("split_squat", setOf(Joint.KNEES, Joint.BACK)))
    }

    @Test fun weightsSnapToOwnedDumbbells() {
        val owned = listOf(4.0, 6.0, 8.0, 10.0)
        assertEquals(6.0, Dumbbells.snap(7.0, owned)!!, 0.0) // tie goes lighter
        assertEquals(10.0, Dumbbells.snap(12.0, owned)!!, 0.0)
        assertEquals(7.0, Dumbbells.snap(7.0, emptyList())!!, 0.0)
        assertEquals(8.0, Dumbbells.step(6.0, owned, up = true), 0.0)
        assertEquals(4.0, Dumbbells.step(4.0, owned, up = false), 0.0)
        assertEquals(6.5, Dumbbells.step(6.0, emptyList(), up = true), 0.0)
    }

    @Test fun gentleRestartAfterAWeekOff() = runBlocking {
        val repo = FakeRepo()
        val service = WorkoutService(repo) { day }
        service.logSession(Program.sessionA, emptyList(), day.minusDays(9))
        val planned = service.planSession(Program.sessionB.id)
        assertEquals(9, planned.restartAfterDays)
        planned.exercises.forEach { p ->
            val full = Program.setsFor(Program.sessionB, p.exercise)
            assertEquals(Restart.sets(full), p.sets)
            assertTrue(p.targets.all { it == p.exercise.level(p.level).min })
            assertTrue(p.why.startsWith("Gentle restart"))
        }
        assertEquals(null, Restart.daysOff(emptyList(), day))
    }

    @Test fun plansCarryJointCautionsAndSnappedWeights() = runBlocking {
        val repo = FakeRepo()
        val profile = Profile(joints = setOf(Joint.KNEES), dumbbellsKg = listOf(5.0, 9.0))
        val service = WorkoutService(repo, profile = { profile }) { day }
        val squat = service.planExercise(Program.sessionA, "split_squat")
        assertEquals(listOf(Joint.KNEES), squat.cautions)
        squat.weightKg?.let { assertTrue(it == 5.0 || it == 9.0) }
        assertTrue(squat.why.contains("First time at level"))
    }

    @Test fun adaptingShrinksWithoutChangingLevels() {
        val (sets, targets) = Adapting.apply(Adapt.SHORT_ON_TIME, pushUp, 2, 3, listOf(8, 8, 8))
        assertEquals(2, sets); assertEquals(listOf(8, 8), targets)
        val (tSets, tTargets) = Adapting.apply(Adapt.TIRED, pushUp, 2, 3, listOf(9, 9, 9))
        assertEquals(2, tSets); assertTrue(tTargets.all { it == pushUp.level(2).min })
    }

    @Test fun supersetsPairDifferentGroups() {
        assertTrue(Supersets.canPair("db_curl", "goblet_box_squat"))
        assertTrue(!Supersets.canPair("db_curl", "hammer_curl"))
    }

    @Test fun outsideWorkoutsFeedRecovery() {
        val run = OutsideWorkouts.load(OutsideWorkouts.Kind.RUN, day.minusDays(1), 60)
        assertEquals(5, run.single().sets)
        val note = Recovery.noteFor(MuscleGroup.LEGS, run, day)
        assertTrue(note is RecoveryNote.Resting)
        assertTrue(Recovery.describe(note!!, day).contains("Running, 60 min"))
        assertTrue(OutsideWorkouts.load(OutsideWorkouts.Kind.RUN, day, 5).isEmpty())
    }

    @Test fun lessonsAreUniqueAndFilled() {
        assertEquals(Lessons.ALL.size, Lessons.ALL.map { it.id }.toSet().size)
        assertTrue(Lessons.ALL.all { it.paragraphs.isNotEmpty() && it.source.isNotBlank() })
    }
}
