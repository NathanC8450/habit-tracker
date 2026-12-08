package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Experience
import com.nathancameron.habit.domain.game.Gender
import com.nathancameron.habit.domain.game.Goal
import com.nathancameron.habit.domain.game.HeightUnit
import com.nathancameron.habit.domain.game.Units
import com.nathancameron.habit.domain.game.WeightUnit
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
        val p = Profile("Nathan; =x", 180, 82.5, gender = Gender.MALE, goal = Goal.FAT_LOSS, pushups = PushupBand.TEN_TWENTY, experience = Experience.REGULAR, joints = setOf(Joint.KNEES, Joint.BACK), heightUnit = HeightUnit.CM, weightUnit = WeightUnit.LB)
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

    @Test fun oldProfilesWithWholeKgStillDecode() {
        val p = Onboarding.decode("name=N;height=180;weight=82;gender=MALE")
        assertEquals(82.0, p.weightKg!!, 0.0)
        assertEquals(HeightUnit.FT_IN, p.heightUnit)
    }

    @Test fun heightConversionsRoundTrip() {
        assertEquals(180, Units.cmFromFtIn(5, 11))
        assertEquals(5 to 11, Units.ftInFromCm(180))
        assertEquals(6 to 0, Units.ftInFromCm(183)) // 72.05 in carries into a whole foot
        (140..210).forEach { cm -> val (f, i) = Units.ftInFromCm(cm); assertTrue(i in 0..11); assertTrue(kotlin.math.abs(Units.cmFromFtIn(f, i) - cm) <= 2) }
        (4..6).forEach { f -> (0..11).forEach { i -> assertEquals(f to i, Units.ftInFromCm(Units.cmFromFtIn(f, i))) } }
    }

    @Test fun weightConversionsRoundTrip() {
        assertEquals(78.0, Units.kgFromStLb(12, 4.0), 0.05)
        (7..20).forEach { st -> (0..13).forEach { lb -> assertEquals(st to lb, Units.stLbFromKg(Units.kgFromStLb(st, lb.toDouble()))) } }
        (100..300).forEach { lb -> assertEquals(lb, Units.lbFromKg(Units.kgFromLb(lb.toDouble()))) }
        assertEquals("12 st 4 lb", Units.formatWeight(78.0, WeightUnit.ST_LB))
        assertEquals("5′ 11″", Units.formatHeight(180, HeightUnit.FT_IN))
    }

    @Test fun unitDefaultsByCountry() {
        assertEquals(HeightUnit.FT_IN to WeightUnit.ST_LB, Units.defaultsFor("ie"))
        assertEquals(HeightUnit.FT_IN to WeightUnit.LB, Units.defaultsFor("US"))
        assertEquals(HeightUnit.CM to WeightUnit.KG, Units.defaultsFor("FR"))
    }
}
