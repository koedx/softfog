package app.softfog.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rate limiter, carried over from tbdm with its tests. */
class CheckLimitsTest {
    private val t0 = 1_000_000_000_000L
    private fun min(n: Int) = n * 60_000L

    @Test fun `silent checks keep a gap of 15 minutes`() {
        val s = CheckLimits.recordRequest(t0, LimitState(), silent = true)
        assertTrue(CheckLimits.silent(t0 + min(1), s, UpdateSchedule.OnOpen) is Gate.Wait)
        assertTrue(CheckLimits.silent(t0 + min(14), s, UpdateSchedule.OnOpen) is Gate.Wait)
        assertEquals(Gate.Go, CheckLimits.silent(t0 + min(15), s, UpdateSchedule.OnOpen))
    }

    @Test fun `ten silent checks an hour at most`() {
        var s = LimitState()
        // Ten checks spread across the hour, ignoring the gap by seeding the history directly.
        s = s.copy(silentAts = (0 until 10).map { t0 + min(it * 4) }, lastSilentAt = t0 + min(36))
        val at = t0 + min(52)             // the 15 minute gap is over, but all 10 checks are inside the hour
        val g = CheckLimits.silent(at, s, UpdateSchedule.OnOpen) as Gate.Wait
        assertEquals(t0 + min(60), g.untilMs)
        assertEquals(Gate.Go, CheckLimits.silent(t0 + min(61), s, UpdateSchedule.OnOpen))
    }

    @Test fun `silent checks stop when GitHub has few requests left, manual ones do not`() {
        val s = LimitState(remaining = 14, resetAtSec = (t0 + min(30)) / 1000)
        assertTrue(CheckLimits.silent(t0, s, UpdateSchedule.OnOpen) is Gate.Wait)
        assertEquals(Gate.Go, CheckLimits.manual(t0, s))
        assertEquals(Gate.Go, CheckLimits.silent(t0 + min(31), s, UpdateSchedule.OnOpen))
        val none = s.copy(remaining = 0)
        assertEquals(Gate.Wait(t0 + min(30), "GitHub's limit of requests is used up for now"), CheckLimits.manual(t0, none))
        assertEquals(Gate.Go, CheckLimits.manual(t0 + min(31), none))
    }

    @Test fun `daily weekly and never schedules`() {
        val done = LimitState(lastCheckAt = t0)
        assertTrue(CheckLimits.silent(t0 + min(60), done, UpdateSchedule.Daily) is Gate.Wait)
        assertEquals(Gate.Go, CheckLimits.silent(t0 + 24 * min(60), done, UpdateSchedule.Daily))
        assertTrue(CheckLimits.silent(t0 + 24 * min(60), done, UpdateSchedule.Weekly) is Gate.Wait)
        assertEquals(Gate.Go, CheckLimits.silent(t0 + 7 * 24 * min(60), done, UpdateSchedule.Weekly))
        assertTrue(CheckLimits.silent(t0 + 99 * 24 * min(60), done, UpdateSchedule.Never) is Gate.Wait)
    }

    @Test fun `a clock set back does not block checks`() {
        val s = LimitState(lastSilentAt = t0 + 10 * 24 * min(60), lastCheckAt = t0 + 10 * 24 * min(60))
        assertEquals(Gate.Go, CheckLimits.silent(t0, s, UpdateSchedule.OnOpen))
    }

    @Test fun `manual checks are not counted as silent ones`() {
        val s = CheckLimits.recordRequest(t0, LimitState(), silent = false)
        assertEquals(LimitState(), s)
    }
}
