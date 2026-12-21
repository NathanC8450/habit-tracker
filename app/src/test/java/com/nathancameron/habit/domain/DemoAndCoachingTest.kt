package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.workout.Body
import com.nathancameron.habit.domain.workout.Demo
import com.nathancameron.habit.domain.workout.DemoPart
import com.nathancameron.habit.domain.workout.DemoPose
import com.nathancameron.habit.domain.workout.Demos
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.Swaps
import com.nathancameron.habit.domain.workout.WarmUps
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.hypot

class DemoAndCoachingTest {

    private fun dist(a: Pair<Double, Double>, b: Pair<Double, Double>) = hypot(a.first - b.first, a.second - b.second)

    @Test fun everyExerciseHasADemo() {
        assertEquals(Program.exercises.keys, Demos.all.keys)
    }

    @Test fun limbsKeepTheirLengthThroughEveryFrame() {
        Demos.all.forEach { (id, demo) ->
            (0 until demo.cycleMs step 250).forEach { t ->
                val p = Body.positions(demo.poseAt(t.toLong()))
                assertEquals(id, Body.THIGH, dist(p.getValue(DemoPart.HIP), p.getValue(DemoPart.KNEE)), 1e-9)
                assertEquals(id, Body.SHIN, dist(p.getValue(DemoPart.KNEE), p.getValue(DemoPart.ANKLE)), 1e-9)
                assertEquals(id, Body.FOREARM, dist(p.getValue(DemoPart.ELBOW), p.getValue(DemoPart.WRIST)), 1e-9)
                assertEquals(id, Body.TORSO, dist(p.getValue(DemoPart.HIP), p.getValue(DemoPart.SHOULDER)), 1e-9)
            }
        }
    }

    @Test fun somethingAlwaysTouchesTheFloorAndNothingGoesThroughIt() {
        Demos.all.forEach { (id, demo) ->
            (0 until demo.cycleMs step 250).forEach { t ->
                val p = Body.positions(demo.poseAt(t.toLong()))
                val lowest = p.entries.maxOf { (k, v) -> v.second + if (k == DemoPart.HEAD) Body.HEAD_R else 0.0 }
                assertEquals(id, 0.0, lowest, 1e-9)
            }
        }
    }

    @Test fun standingFiguresStandUpright() {
        val p = Body.positions(DemoPose())
        assertTrue(p.getValue(DemoPart.HEAD).second < p.getValue(DemoPart.HIP).second)
        assertEquals(0.0, p.getValue(DemoPart.ANKLE).first, 1e-9) // front ankle anchored at x = 0
    }

    @Test fun animationHoldsMovesAndReturns() {
        val d = Demo(DemoPose(forearm = 0.0), DemoPose(forearm = 160.0), holdStartMs = 100, toEndMs = 1000, holdEndMs = 100, backMs = 1000, focus = DemoPart.ELBOW)
        assertEquals(0.0, d.poseAt(50).forearm, 1e-9)
        assertEquals(80.0, d.poseAt(600).forearm, 1e-9) // halfway, eased
        assertEquals(160.0, d.poseAt(1150).forearm, 1e-9)
        assertEquals(0.0, d.poseAt(d.cycleMs.toLong()).forearm, 1e-9) // loops
        assertTrue(d.poseAt(300).forearm < 32.0) // eased: slow start
    }

    @Test fun swapsAreRealDifferentExercisesAndAvoidDuplicates() {
        Program.exercises.keys.forEach { id ->
            val swaps = Swaps.forExercise(id)
            assertTrue(id, swaps.isNotEmpty())
            assertTrue(id, swaps.none { it.id == id })
        }
        val mainA = Program.sessionA.exerciseIds
        assertTrue(Swaps.forExercise("push_up", mainA).none { it.id in mainA })
    }

    @Test fun warmUpsMatchTheSession() {
        val arms = WarmUps.forTemplate(Program.allTemplates.getValue("bonus_arms")).map { it.name }
        assertTrue(arms.first() == "March on the spot")
        assertTrue(arms.any { it.startsWith("Wrist circles") })
        val a = WarmUps.forTemplate(Program.sessionA).map { it.name }
        assertTrue(a.any { it.startsWith("Bodyweight box squats") } && a.any { it.startsWith("Arm circles") } && a.any { it.startsWith("Band pull-aparts") })
        assertEquals(a.size, a.toSet().size)
        WarmUps.forTemplate(Program.sessionA).mapNotNull { it.demoExerciseId }.forEach { assertTrue(Demos.all.containsKey(it)) }
    }

    @Test fun swappingPlansAtYourLevel() = runBlocking {
        val repo = FakeRepo()
        repo.levels["band_row"] = 2
        val s = WorkoutService(repo) { LocalDate.of(2026, 12, 21) }
        val p = s.planExercise(Program.sessionB, "band_row")
        assertEquals(2, p.level)
        assertEquals(3, p.sets)
    }
}
