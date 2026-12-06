package app.softfog.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun bytes() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.5 KiB", formatBytes(1536))
        assertEquals("3.0 MiB", formatBytes(3L * 1024 * 1024))
    }

    @Test fun durations() {
        assertEquals("45s", formatDuration(45))
        assertEquals("12 min", formatDuration(720))
        assertEquals("2 h 5 min", formatDuration(7500))
        assertEquals(125L, roundedEta(123))
    }

    @Test fun `speed is smoothed and starts at zero`() {
        var t = 0L
        val m = SpeedMeter { t }
        assertEquals(0, m.sample(0))
        t = 1_000_000_000; assertEquals(1000, m.sample(1000))
    }
}
