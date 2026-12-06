package app.softfog.core.about

import org.junit.Assert.assertEquals
import org.junit.Test

class TapUnlockTest {
    @Test fun `seven quick taps unlock, with a countdown from the fourth`() {
        val t = TapUnlock()
        val r = (1..7).map { t.tap(it * 500L, unlocked = false) }
        assertEquals(List(3) { TapUnlock.Result.Nothing }, r.take(3))
        assertEquals(listOf(TapUnlock.Result.Countdown(3), TapUnlock.Result.Countdown(2), TapUnlock.Result.Countdown(1)), r.subList(3, 6))
        assertEquals(TapUnlock.Result.Unlocked, r[6])
    }

    @Test fun `a pause starts over`() {
        val t = TapUnlock()
        repeat(5) { t.tap(it * 500L, false) }
        assertEquals(TapUnlock.Result.Nothing, t.tap(10_000, false))   // more than 3 s later: tap 1 again
        val r = (1..6).map { t.tap(10_000 + it * 500L, false) }
        assertEquals(TapUnlock.Result.Unlocked, r.last())
    }

    @Test fun `already unlocked says so`() {
        assertEquals(TapUnlock.Result.AlreadyUnlocked, TapUnlock().tap(0, unlocked = true))
    }
}
