package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseGuides
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.TodayKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GuideAndBonusTest {

    @Test fun everyExerciseHasACompleteGuide() {
        Program.exercises.keys.forEach { id ->
            val g = ExerciseGuides.forExercise(id)
            requireNotNull(g) { "no guide for $id" }
            assertTrue(id, g.type.isNotBlank() && g.steps.size >= 3 && g.dos.isNotEmpty() && g.donts.isNotEmpty())
            assertTrue(id, g.restSeconds in 30..180)
            assertTrue(id, g.youtubeUrl.startsWith("https://www.youtube.com/results?search_query=") && " " !in g.youtubeUrl)
            assertTrue(id, g.wikiHowUrl.startsWith("https://www.google.com/search?q=site%3Awikihow.com") && " " !in g.wikiHowUrl)
        }
        assertEquals(Program.exercises.keys, ExerciseGuides.all.keys)
    }

    @Test fun keeperRestStaysBrisk() {
        assertEquals(45, Program.restSecondsFor(SessionKind.KEEPER, "goblet_box_squat"))
        assertEquals(90, Program.restSecondsFor(SessionKind.MAIN, "goblet_box_squat"))
        assertEquals(60, Program.restSecondsFor(SessionKind.BONUS, "db_curl"))
    }

    @Test fun armDayIsABonusWithArmExercises() {
        val arms = Program.allTemplates.getValue("bonus_arms")
        assertEquals(SessionKind.BONUS, arms.kind)
        assertEquals(5, arms.exerciseIds.size)
        assertTrue(arms.description!!.isNotBlank())
    }

    private val mon = LocalDate.of(2026, 12, 7)

    @Test fun bonusPaysProgressesAndDoesNotReplaceTonight() = runBlocking {
        val repo = FakeRepo()
        val service = WorkoutService(repo) { mon }
        val arms = Program.allTemplates.getValue("bonus_arms")
        val planned = service.planSession(arms.id)
        assertTrue(planned.exercises.all { it.sets == it.exercise.sets })
        val results = planned.exercises.map {
            ExerciseResult(it.exercise.id, it.level, List(it.sets) { _ -> it.exercise.level(it.level).max }, Effort.GOOD, false)
        }
        val outcome = service.logSession(arms, results)
        assertEquals(ActivityType.BONUS.baseXp, outcome.xp)
        assertEquals(2, service.recomputeLevels()["db_curl"])
        // Monday with nothing planned is a keeper night; an arm day doesn't tick it off.
        assertEquals(TodayKind.KEEPER, service.tonight().plan.kind)
    }
}
