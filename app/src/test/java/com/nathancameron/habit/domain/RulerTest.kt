package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.HeightUnit
import com.nathancameron.habit.domain.game.WeightUnit
import com.nathancameron.habit.domain.input.Rulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulerTest {
    @Test fun heightRoundTripsInBothUnits() {
        assertEquals(180, Rulers.cmFromTicks(Rulers.heightTicks(180, HeightUnit.CM), HeightUnit.CM))
        val t = Rulers.heightTicks(180, HeightUnit.FT_IN)
        assertEquals(71, t) // 5 ft 11 in
        assertEquals("5 ft 11 in", Rulers.height(HeightUnit.FT_IN).format(t))
        assertEquals(180, Rulers.cmFromTicks(t, HeightUnit.FT_IN))
    }

    @Test fun weightTicksAreHalfKilosOrPounds() {
        assertEquals(165, Rulers.weightTicks(82.5, WeightUnit.KG))
        assertEquals("82.5 kg", Rulers.weight(WeightUnit.KG).format(165))
        assertEquals(82.5, Rulers.kgFromTicks(165, WeightUnit.KG), 0.0)
        val lb = Rulers.weightTicks(82.0, WeightUnit.ST_LB)
        assertEquals("12 st 13 lb", Rulers.weight(WeightUnit.ST_LB).format(lb))
        assertEquals(82.0, Rulers.kgFromTicks(lb, WeightUnit.ST_LB), 0.3)
    }

    @Test fun outOfRangeValuesClampToTheRuler() {
        assertEquals(230, Rulers.heightTicks(260, HeightUnit.CM))
        assertEquals(60, Rulers.weightTicks(10.0, WeightUnit.KG))
    }

    @Test fun typedValuesAcceptCommasAndTwoParts() {
        assertEquals(165, Rulers.parse(Rulers.weight(WeightUnit.KG), 2, " 82,5 "))
        assertEquals(71, Rulers.parse(Rulers.height(HeightUnit.FT_IN), 12, "5", "11"))
        assertEquals(60, Rulers.parse(Rulers.height(HeightUnit.FT_IN), 12, "5", ""))
        assertNull(Rulers.parse(Rulers.height(HeightUnit.FT_IN), 12, "5", "12"))
        assertNull(Rulers.parse(Rulers.weight(WeightUnit.KG), 2, "abc"))
        assertNull(Rulers.parse(Rulers.weight(WeightUnit.KG), 2, "900"))
    }
}
