package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Experience
import com.nathancameron.habit.domain.game.Gender
import com.nathancameron.habit.domain.game.Goal
import com.nathancameron.habit.domain.game.Joint
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.PushupBand
import com.nathancameron.habit.domain.workout.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {

    @Test fun profileRoundTrips() {
        val p = Profile("Nathan; =x", 180, 82, Gender.MALE, Goal.FAT_LOSS, PushupBand.TEN_TWENTY, Experience.REGULAR, setOf(Joint.KNEES, Joint.BACK))
        val back = Onboarding.decode(Onboarding.encode(p))
        assertEquals(p.copy(name = "Nathan   x"), back)
        assertEquals(Profile(), Onboarding.decode(""))
    }

    @Test fun startingLevelsCoverEveryExerciseWithinRange() {
        val levels = Onboarding.startingLevels(Profile(pushups = PushupBand.TWENTY_PLUS, experience = Experience.REGULAR))
        assertEquals(Program.exercises.keys, levels.keys)
        levels.forEach { (id, l) -> assertTrue(id, l in 1..Program.exercises.getValue(id).maxLevel) }
        assertEquals(4, levels["push_up"])
    }

    @Test fun flaggedJointsStayOnSupportedVersions() {
        val levels = Onboarding.startingLevels(Profile(experience = Experience.REGULAR, joints = setOf(Joint.BACK, Joint.SHOULDERS)))
        assertEquals(1, levels["rdl"])
        assertEquals(1, levels["ohp"])
        assertEquals(1, levels["push_up"])
        assertEquals(2, levels["goblet_box_squat"])
    }

    @Test fun levelsRoundTrip() {
        val m = mapOf("push_up" to 2, "rdl" to 1)
        assertEquals(m, Onboarding.decodeLevels(Onboarding.encodeLevels(m)))
        assertEquals(emptyMap<String, Int>(), Onboarding.decodeLevels(null))
    }

    @Test fun everyGoalSuggestsSomethingWithoutOverwhelming() {
        Goal.values().forEach { g ->
            val s = Onboarding.suggestedFor(g)
            assertTrue(g.name, s.size in 2..5)
        }
    }
}
