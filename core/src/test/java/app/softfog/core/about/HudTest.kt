package app.softfog.core.about

import app.softfog.core.AppVersion
import app.softfog.core.update.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudTest {
    private val ci = AppVersion("0.0.11", "2026-12-08", run = 44, commit = "9113a95")
    private val local = AppVersion("0.0.11", "2026-12-08", run = 0)

    @Test fun `stable hides the build, other channels and local builds show it`() {
        assertFalse(hudShowsBuild(ci, UpdateChannel.Stable))
        assertTrue(hudShowsBuild(ci, UpdateChannel.Dev))
        assertTrue(hudShowsBuild(local, UpdateChannel.Stable))
    }

    @Test fun `header text`() {
        assertEquals("v0.0.11 · 2026-12-08", ci.hud(false))
        assertEquals("v0.0.11 · run44 · 2026-12-08", ci.hud(true))
        assertEquals("v0.0.11 · local build · 2026-12-08", local.hud(true))
    }
}
