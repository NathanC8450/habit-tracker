package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.workout.Advice
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.TodayKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WorkoutServiceTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private val repo = FakeRepo()
    private var date = mon
    private val service = WorkoutService(repo) { date }

    private fun topResults(planned: PlannedSession, effort: Effort = Effort.GOOD) = planned.exercises.map { p ->
        ExerciseResult(p.exercise.id, p.level, List(p.sets) { p.exercise.level(p.level).max }, effort, false)
    }

    @Test fun firstMainSessionIsAAtLevelOneWithBottomOfRangeTargets() = runBlocking {
        repo.plans[mon] = setOf(DayOfWeek.MONDAY)
        val tonight = service.tonight()
        assertEquals(TodayKind.MAIN, tonight.plan.kind)
        assertEquals("main_a", tonight.template!!.id)
        val planned = service.planSession("main_a")
        planned.exercises.forEach { assertEquals(1, it.level); assertEquals(it.exercise.level(1).min, it.targets.first()) }
    }

    @Test fun maxingAMainSessionLevelsEverythingUpAndNextMainIsB() = runBlocking {
        val planned = service.planSession("main_a")
        val outcome = service.logSession(planned.template, topResults(planned))
        assertTrue(outcome.outcomes.all { it.advice is Advice.LevelUp })
        assertEquals(2, repo.levels["goblet_box_squat"])
        assertEquals(100, outcome.xp)
        date = mon.plusDays(2)
        repo.plans[mon] = setOf(DayOfWeek.WEDNESDAY)
        assertEquals("main_b", service.tonight().template!!.id)
    }

    @Test fun keepersNeverLevelUpButJointPainStillStepsDown() = runBlocking {
        repo.levels["glute_bridge"] = 3
        val keeper = Program.allTemplates.getValue("keeper_2")
        val planned = service.planSession(keeper.id)
        assertTrue(planned.exercises.all { it.sets <= 2 })
        val results = topResults(planned).map { if (it.exerciseId == "glute_bridge") it.copy(jointPain = true) else it }
        val outcome = service.logSession(keeper, results)
        assertEquals(2, repo.levels["glute_bridge"])
        assertNull(outcome.outcomes.first { it.exercise.id == "push_up" }.advice)
        assertNull(repo.levels["push_up"])
    }

    @Test fun nextTargetsBuildOnLastTime() = runBlocking {
        val planned = service.planSession("main_a")
        val results = planned.exercises.map { ExerciseResult(it.exercise.id, it.level, it.targets, Effort.GOOD, false) }
        service.logSession(planned.template, results)
        val again = service.planSession("main_a")
        val squat = again.exercises.first { it.exercise.id == "goblet_box_squat" }
        assertEquals(listOf(9, 9, 9), squat.targets)
    }

    @Test fun afterTrainingTodayIsDoneAndWalksDoNotCount() = runBlocking {
        service.setWalk(true)
        assertTrue(service.tonight().plan.kind != TodayKind.DONE)
        val keeper = Program.keeperFor(mon)
        service.logSession(keeper, topResults(service.planSession(keeper.id)))
        assertEquals(TodayKind.DONE, service.tonight().plan.kind)
    }

    @Test fun comebackSessionGetsDoubleXp() = runBlocking {
        val keeper = Program.keeperFor(mon)
        service.logSession(keeper, emptyList())
        date = mon.plusDays(4)
        val outcome = service.logSession(Program.keeperFor(date), emptyList())
        assertEquals(60, outcome.xp)
    }

    @Test fun sundayPlansNextWeek() {
        assertEquals(mon, service.planningWeekStart(mon.plusDays(3)))
        assertEquals(mon.plusWeeks(1), service.planningWeekStart(mon.plusDays(6)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotPlanThreeEvenings(): Unit = runBlocking {
        service.setWeekPlan(mon, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
    }
}
