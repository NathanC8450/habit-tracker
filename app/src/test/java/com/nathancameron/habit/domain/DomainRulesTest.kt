package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Activity
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.Gamification
import com.nathancameron.habit.domain.workout.Advice
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ProgressionEngine
import com.nathancameron.habit.domain.workout.TodayKind
import com.nathancameron.habit.domain.workout.WeekRules
import com.nathancameron.habit.domain.workout.WeekState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DomainRulesTest {

    // 2026-12-07 is a Monday.
    private val mon = LocalDate.of(2026, 12, 7)
    private fun day(offset: Long) = mon.plusDays(offset)

    // ---- Program ----

    @Test fun everyTemplateReferencesRealExercises() {
        Program.allTemplates.values.forEach { t ->
            t.exerciseIds.forEach { id -> assertTrue("$id in ${t.id}", Program.exercises.containsKey(id)) }
        }
    }

    @Test fun levelsAreNumberedInOrderWithValidRanges() {
        Program.exercises.values.forEach { e ->
            e.levels.forEachIndexed { i, l ->
                assertEquals(e.id, i + 1, l.number)
                assertTrue(e.id, l.min in 1..l.max)
            }
        }
    }

    @Test fun mainsAlternateStartingWithA() {
        assertEquals("main_a", Program.nextMain(null).id)
        assertEquals("main_b", Program.nextMain("main_a").id)
        assertEquals("main_a", Program.nextMain("main_b").id)
    }

    @Test fun keepersRotateDayToDay() {
        assertTrue(Program.keeperFor(day(0)).id != Program.keeperFor(day(1)).id)
    }

    // ---- Progression ----

    private val squat = Program.exercises.getValue("goblet_box_squat")

    @Test fun allSetsAtTopAndNotGrindingLevelsUp() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 2, listOf(12, 12, 12), Effort.GOOD, false))
        assertEquals(3, (a as Advice.LevelUp).toLevel)
    }

    @Test fun topButGrindingHolds() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 2, listOf(12, 12, 12), Effort.HARD, false))
        assertTrue(a is Advice.Hold)
    }

    @Test fun missingASetHolds() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 2, listOf(12, 12), Effort.EASY, false))
        assertTrue(a is Advice.Hold)
    }

    @Test fun jointPainAlwaysStepsDown() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 3, listOf(12, 12, 12), Effort.EASY, true))
        assertEquals(2, (a as Advice.LevelDown).toLevel)
    }

    @Test fun jointPainAtLevelOneHolds() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 1, listOf(8, 8, 8), Effort.GOOD, true))
        assertTrue(a is Advice.Hold)
    }

    @Test fun wellUnderRangeAndHardStepsDown() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, 4, listOf(4, 3, 3), Effort.HARD, false))
        assertEquals(3, (a as Advice.LevelDown).toLevel)
    }

    @Test fun topOfLadderHolds() {
        val a = ProgressionEngine.advise(squat, ExerciseResult(squat.id, squat.maxLevel, listOf(12, 12, 12), Effort.EASY, false))
        assertTrue(a is Advice.Hold)
    }

    @Test fun targetsAddOneRepClampedToRange() {
        assertEquals(listOf(8, 8, 8), ProgressionEngine.targetsFor(squat, 2, 3, null))
        assertEquals(listOf(11, 12, 9), ProgressionEngine.targetsFor(squat, 2, 3, listOf(10, 12, 8)))
    }

    @Test fun timedTargetsStepByFiveSeconds() {
        val plank = Program.exercises.getValue("side_plank")
        assertEquals(listOf(25, 40), ProgressionEngine.targetsFor(plank, 1, 2, listOf(20, 40)))
    }

    // ---- Week rules ----

    private fun state(
        today: LocalDate,
        planned: Set<DayOfWeek> = emptySet(),
        mains: List<LocalDate> = emptyList(),
        lastMain: LocalDate? = mains.maxOrNull(),
        trained: Boolean = false,
    ) = WeekState(today, planned, mains, lastMain, trained)

    @Test fun plannedEveningIsMain() {
        assertEquals(TodayKind.MAIN, WeekRules.todaysPlan(state(day(1), planned = setOf(DayOfWeek.TUESDAY))).kind)
    }

    @Test fun unplannedMondayIsKeeper() {
        assertEquals(TodayKind.KEEPER, WeekRules.todaysPlan(state(day(0))).kind)
    }

    @Test fun wednesdayDeadlineForcesMain() {
        assertEquals(TodayKind.MAIN, WeekRules.todaysPlan(state(day(2))).kind)
    }

    @Test fun dayAfterMainIsAlwaysKeeper() {
        val s = state(day(3), planned = setOf(DayOfWeek.THURSDAY), mains = listOf(day(2)))
        assertEquals(TodayKind.KEEPER, WeekRules.todaysPlan(s).kind)
    }

    @Test fun lastSundayMainCarriesRecoveryIntoMonday() {
        val s = state(day(0), planned = setOf(DayOfWeek.MONDAY), mains = emptyList(), lastMain = day(-1))
        assertEquals(TodayKind.KEEPER, WeekRules.todaysPlan(s).kind)
    }

    @Test fun weekendGetsSecondMain() {
        assertEquals(TodayKind.MAIN, WeekRules.todaysPlan(state(day(5), mains = listOf(day(2)))).kind)
    }

    @Test fun twoMainsDoneMeansKeepers() {
        val s = state(day(6), planned = setOf(DayOfWeek.SUNDAY), mains = listOf(day(1), day(3)))
        assertEquals(TodayKind.KEEPER, WeekRules.todaysPlan(s).kind)
    }

    @Test fun trainedTodayIsDone() {
        assertEquals(TodayKind.DONE, WeekRules.todaysPlan(state(day(2), trained = true)).kind)
    }

    // ---- Gamification ----

    private fun keeper(d: LocalDate) = Activity(d, ActivityType.KEEPER)
    private fun main(d: LocalDate) = Activity(d, ActivityType.MAIN_SESSION)

    @Test fun dayStreakIgnoresWalksAndDoesNotBreakBeforeEvening() {
        val h = listOf(keeper(day(0)), main(day(1)), keeper(day(2)), Activity(day(3), ActivityType.DOG_WALK))
        assertEquals(3, Gamification.dayStreak(h, day(3)))
        assertEquals(0, Gamification.dayStreak(h, day(5)))
    }

    @Test fun weekStreakCountsWeeksWithAMain() {
        val h = listOf(main(day(-14)), main(day(-7)), keeper(day(0)))
        assertEquals(2, Gamification.weekStreak(h, day(1)))  // this week not qualified yet: doesn't break
        assertEquals(3, Gamification.weekStreak(h + main(day(1)), day(1)))
    }

    @Test fun comebackAfterThreeDaysIsDoubleXp() {
        val h = listOf(keeper(day(0)))
        assertEquals(200, Gamification.xpFor(ActivityType.MAIN_SESSION, h, day(3)))
    }

    @Test fun streakBonusGrowsAndCaps() {
        assertEquals(1.0, Gamification.multiplier(emptyList(), day(0)), 1e-9)
        val two = listOf(keeper(day(0)), keeper(day(1)))
        assertEquals(1.1, Gamification.multiplier(two, day(2)), 1e-9)
        val long = (0L until 20L).map { keeper(day(it)) }
        assertEquals(1.5, Gamification.multiplier(long, day(20)), 1e-9)
    }

    @Test fun walksAreFlatXp() {
        assertEquals(10, Gamification.xpFor(ActivityType.DOG_WALK, emptyList(), day(0)))
    }

    @Test fun levelCurve() {
        assertEquals(1, Gamification.levelProgress(0).level)
        assertEquals(2, Gamification.levelProgress(150).level)
        assertEquals(3, Gamification.levelProgress(350).level)
        assertEquals(50, Gamification.levelProgress(400).xpIntoLevel)
    }
}
