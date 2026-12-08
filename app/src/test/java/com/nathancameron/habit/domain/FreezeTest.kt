package com.nathancameron.habit.domain

import com.nathancameron.habit.domain.game.Freezes
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.Streaks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FreezeTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private fun d(n: Long) = mon.plusDays(n)

    @Test fun frozenDaysBridgeButDoNotCount() {
        val active = setOf(d(0), d(1), d(3))
        assertEquals(1, Streaks.current(active, d(4)))
        assertEquals(3, Streaks.current(active, d(4), frozen = setOf(d(2))))
        assertEquals(3, Streaks.longest(active, setOf(d(2))))
        assertEquals(2, Streaks.longest(active))
    }

    @Test fun freezesCoverWholeGapOrNothing() {
        val active = setOf(d(0), d(1))
        assertEquals(listOf(d(2)), Freezes.daysToFreeze(active, emptySet(), d(3), tokens = 1))
        assertEquals(listOf(d(2), d(3)), Freezes.daysToFreeze(active, emptySet(), d(4), tokens = 2))
        assertTrue(Freezes.daysToFreeze(active, emptySet(), d(4), tokens = 1).isEmpty())
        assertTrue(Freezes.daysToFreeze(active, emptySet(), d(2), tokens = 2).isEmpty()) // nothing missed yet
        assertTrue(Freezes.daysToFreeze(emptySet(), emptySet(), d(2), tokens = 2).isEmpty()) // no streak to save
        assertTrue(Freezes.daysToFreeze(active, setOf(d(2)), d(3), tokens = 2).isEmpty()) // already frozen
    }

    @Test fun encodeRoundTrips() {
        val s = setOf(d(2), d(9))
        assertEquals(s, Freezes.decode(Freezes.encode(s)))
        assertEquals(emptySet<LocalDate>(), Freezes.decode(null))
    }

    @Test fun buyHoldAndSpend() = runBlocking {
        var date = mon
        val workoutRepo = FakeRepo()
        val repo = FakeGameRepo()
        val game = GameService(repo, workoutRepo) { date }
        assertTrue(game.buyFreeze() is FreezeResult.NotEnough)
        repo.ledger += LedgerEntry("x", mon, LedgerSource.CHEST, "bonus", 0, 500)
        assertEquals(FreezeResult.Bought(1), game.buyFreeze())
        assertEquals(FreezeResult.Bought(2), game.buyFreeze())
        assertEquals(FreezeResult.AtMax, game.buyFreeze())
        assertEquals(300, game.wallet().coins)

        game.saveCheckIn(3, "")              // active Monday
        date = mon.plusDays(1); game.saveCheckIn(3, "") // active Tuesday
        date = mon.plusDays(3)               // missed Wednesday, now Thursday
        assertEquals(listOf(mon.plusDays(2)), game.applyFreezes())
        assertEquals(1, game.freezeTokens())
        assertEquals(2, game.currentStreak())
        assertTrue(game.applyFreezes().isEmpty()) // idempotent
        assertTrue("freeze_used" in game.evaluateAchievements().map { it.id })
    }
}
