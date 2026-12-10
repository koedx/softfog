package app.softfog.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConfigTest {
    private fun cfg(repo: String = "koedx/amvc", apks: List<ApkVariant> = listOf(ApkVariant("amvc-*.apk"))) =
        SoftFogConfig("amvc", 0, AppVersion("0.0.9", "2026-12-06", 52, "0123456789abcdef"), repo, apks, AppLicense("MIT", "SoftFog Studios"))

    @Test fun `derived values`() {
        val c = cfg()
        assertEquals("https://github.com/koedx/amvc", c.sourceUrl)
        assertEquals("v0.0.9 (52) · 2026-12-06", c.version.hud)
        assertEquals("v0.0.9 (local) · 2026-12-06", AppVersion("0.0.9", "2026-12-06", 0).hud)
        assertEquals("0123456", c.version.shortCommit)
    }

    @Test fun `bad config is refused early`() {
        assertThrows(IllegalArgumentException::class.java) { cfg(repo = "amvc") }
        assertThrows(IllegalArgumentException::class.java) { cfg(apks = emptyList()) }
    }
}
