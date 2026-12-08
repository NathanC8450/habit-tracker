package com.nathancameron.habit.domain

/** Minutes-after-midnight helpers shared by every time picker in the app. */
object TimeOfDay {
    const val MINUTES_PER_DAY = 24 * 60

    fun of(hour: Int, minute: Int): Int = Math.floorMod(hour * 60 + minute, MINUTES_PER_DAY)
    fun hour(minuteOfDay: Int): Int = Math.floorMod(minuteOfDay, MINUTES_PER_DAY) / 60
    fun minute(minuteOfDay: Int): Int = Math.floorMod(minuteOfDay, MINUTES_PER_DAY) % 60

    /** 12-hour clock parts: hour 1–12, minute, and whether it's PM. Midnight is 12 AM, noon is 12 PM. */
    fun to12h(minuteOfDay: Int): Triple<Int, Int, Boolean> {
        val h = hour(minuteOfDay)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return Triple(h12, minute(minuteOfDay), h >= 12)
    }

    fun from12h(hour12: Int, minute: Int, pm: Boolean): Int {
        val h = (hour12 % 12) + if (pm) 12 else 0
        return of(h, minute)
    }

    fun format(minuteOfDay: Int, use24h: Boolean): String =
        if (use24h) "%02d:%02d".format(hour(minuteOfDay), minute(minuteOfDay))
        else to12h(minuteOfDay).let { (h, m, pm) -> "%d:%02d %s".format(h, m, if (pm) "pm" else "am") }
}
