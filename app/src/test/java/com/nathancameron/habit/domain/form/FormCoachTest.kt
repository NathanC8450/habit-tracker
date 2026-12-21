package com.nathancameron.habit.domain.form

import org.junit.Assert.assertEquals
import org.junit.Test

class FormCoachTest {
    private val coach = FormCoach(FormSpecs.forExercise("goblet_box_squat")!!)
    private val fast = Fault("fast_lowering", "Slow the lowering: about 3 seconds down")

    @Test fun cleanRepsJustCount() {
        assertEquals("1", coach.speechFor(RepResult(1, true, 100, emptyList(), 3000)))
    }

    @Test fun aCueIsSpokenOnceThenOnlyTheCountUntilItChanges() {
        assertEquals("1. Slow the lowering: about 3 seconds down.", coach.speechFor(RepResult(1, true, 85, listOf(fast), 500)))
        assertEquals("2", coach.speechFor(RepResult(2, true, 85, listOf(fast), 500)))
        assertEquals("3", coach.speechFor(RepResult(3, true, 100, emptyList(), 3000)))
        assertEquals("4. Slow the lowering: about 3 seconds down.", coach.speechFor(RepResult(4, true, 85, listOf(fast), 500)))
    }

    @Test fun halfRepsSayHowToFixThem() {
        assertEquals("Half rep. Sit back until you touch the chair.", coach.speechFor(RepResult(1, false, 0, emptyList(), 500)))
    }
}
