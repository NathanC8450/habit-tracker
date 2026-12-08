package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.workout.ExerciseCatalog
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCatalogTest {
    private val all = ExerciseCatalog.entries(mapOf("push_up" to 2, "db_curl" to 99))

    @Test fun everyExerciseIsListedWithAGuideAndUsage() {
        assertEquals(Program.exercises.size, all.size)
        all.forEach { c ->
            assertTrue(c.exercise.id, c.guide != null)
            assertTrue(c.exercise.id, c.usedIn.isNotEmpty())
        }
    }

    @Test fun everyExerciseHasAnExplicitGroup() {
        // groupOf falls back to CORE; make sure no exercise relies on the fallback by accident.
        val core = all.filter { it.group == MuscleGroup.CORE }.map { it.exercise.id }.toSet()
        assertEquals(setOf("dead_bug", "side_plank", "bird_dog"), core)
    }

    @Test fun levelsComeFromYourProgressClampedToTheLadder() {
        assertEquals(2, all.single { it.exercise.id == "push_up" }.level)
        assertEquals(Program.exercises.getValue("db_curl").maxLevel, all.single { it.exercise.id == "db_curl" }.level)
        assertEquals(1, all.single { it.exercise.id == "rdl" }.level)
    }

    @Test fun searchMatchesNameTypeOrLevel() {
        assertEquals(setOf("overhead_tri_ext", "floor_tri_ext", "close_grip_push_up", "push_up", "ohp"),
            ExerciseCatalog.filter(all, "TRICEPS", null).map { it.exercise.id }.toSet())
        assertTrue(ExerciseCatalog.filter(all, "20 kg", null).any { it.exercise.id == "goblet_box_squat" })
        assertEquals(4, ExerciseCatalog.filter(all, "", MuscleGroup.ARMS).size)
        assertTrue(ExerciseCatalog.filter(all, "zzz", null).isEmpty())
    }

    @Test fun usedInAndTonightFollowTheTemplates() {
        val squat = all.single { it.exercise.id == "goblet_box_squat" }
        assertEquals(listOf("Main A", "Keeper 3"), squat.usedIn.map(ExerciseCatalog::shortName))
        val tonight = ExerciseCatalog.forTemplate(all, Program.sessionA)
        assertEquals(Program.sessionA.exerciseIds, tonight.map { it.exercise.id })
        assertTrue(ExerciseCatalog.forTemplate(all, null).isEmpty())
    }
}
