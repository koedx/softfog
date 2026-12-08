package app.softfog.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class LeftoverSessionsTest {
    private val t0 = 1_765_000_000_000L
    private fun s(id: Int, committed: Boolean) = SessionSummary(id, committed)

    @Test fun `never committed sessions are leftovers unless this process owns them`() {
        assertEquals(listOf(1), LeftoverSessions.toAbandon(listOf(s(1, false), s(2, false)), null, t0, own = setOf(2)))
    }

    @Test fun `the recorded commit is kept for an hour`() {
        val last = CommittedSession(7, t0)
        assertEquals(emptyList<Int>(), LeftoverSessions.toAbandon(listOf(s(7, true)), last, t0 + LeftoverSessions.MAX_AGE_MS - 1))
        assertEquals(listOf(7), LeftoverSessions.toAbandon(listOf(s(7, true)), last, t0 + LeftoverSessions.MAX_AGE_MS))
        assertEquals(listOf(7), LeftoverSessions.toAbandon(listOf(s(7, true)), last, t0 - 1)) // clock went back
    }

    @Test fun `committed sessions that aren't the recorded one are leftovers`() {
        assertEquals(listOf(3), LeftoverSessions.toAbandon(listOf(s(3, true), s(7, true)), CommittedSession(7, t0), t0 + 1))
        assertEquals(listOf(3), LeftoverSessions.toAbandon(listOf(s(3, true)), null, t0))
    }
}
