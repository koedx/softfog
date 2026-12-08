package app.softfog.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionWaitTest {
    private val t0 = 1_765_000_000_000L
    private val wait = PermissionWait("dev-abc1234-run43", t0)
    private val rel = UpdateRelease("dev-abc1234-run43", false, 43, "0.0.11", "amvc.apk", 1, "a".repeat(64), "https://x/a")

    @Test fun `fresh for an hour, not from the future`() {
        assertTrue(wait.fresh(t0))
        assertTrue(wait.fresh(t0 + PermissionWait.MAX_AGE_MS - 1))
        assertFalse(wait.fresh(t0 + PermissionWait.MAX_AGE_MS))
        assertFalse(wait.fresh(t0 - 1))
    }

    @Test fun `continues only the same release, once installs are allowed`() {
        assertEquals(rel, wait.continueWith(t0 + 60_000, permitted = true, offered = rel))
        assertNull(wait.continueWith(t0 + 60_000, permitted = false, offered = rel))
        assertNull(wait.continueWith(t0 + 60_000, permitted = true, offered = null))
        assertNull(wait.continueWith(t0 + 60_000, permitted = true, offered = rel.copy(tag = "dev-def5678-run44")))
        assertNull(wait.continueWith(t0 + PermissionWait.MAX_AGE_MS, permitted = true, offered = rel))
    }
}
