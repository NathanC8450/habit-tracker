package com.nathancameron.habit.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeOfDayTest {
    @Test fun twelveHourRoundTripsEveryMinute() {
        (0 until TimeOfDay.MINUTES_PER_DAY).forEach { m ->
            val (h, min, pm) = TimeOfDay.to12h(m)
            assertEquals(m, TimeOfDay.from12h(h, min, pm))
        }
    }

    @Test fun midnightAndNoonAreTwelve() {
        assertEquals(Triple(12, 0, false), TimeOfDay.to12h(0))
        assertEquals(Triple(12, 0, true), TimeOfDay.to12h(12 * 60))
        assertEquals(Triple(7, 30, true), TimeOfDay.to12h(19 * 60 + 30))
    }

    @Test fun formatsAndWraps() {
        assertEquals("19:30", TimeOfDay.format(19 * 60 + 30, true))
        assertEquals("7:30 pm", TimeOfDay.format(19 * 60 + 30, false))
        assertEquals("12:05 am", TimeOfDay.format(5, false))
        assertEquals(23 * 60 + 45, TimeOfDay.of(0, -15))
    }
}
