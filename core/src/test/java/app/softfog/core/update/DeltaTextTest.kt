package app.softfog.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeltaTextTest {
    private val mib = 1024L * 1024

    @Test fun offerNamesFullSizeAndSaving() {
        assertEquals("full APK 10.0 MiB", DeltaText.offer(10 * mib, null))
        assertEquals("full APK 10.0 MiB · this update ≈ 1.5 MiB (85% less)", DeltaText.offer(10 * mib, 15 * mib / 10))
        assertEquals("full APK 10.0 MiB (whole file needed)", DeltaText.offer(10 * mib, 98 * mib / 10))
    }

    @Test fun copiedOnlyWhenSomethingIsCopied() {
        assertEquals("Full APK 10.0 MiB; 8.0 MiB copied from the installed version", DeltaText.copied(10 * mib, 2 * mib))
        assertNull(DeltaText.copied(10 * mib, 10 * mib))
        assertNull(DeltaText.copied(0, 0))
    }

    @Test fun updatedLine() {
        assertEquals("Downloaded 2.0 MiB instead of 10.0 MiB", DeltaText.updated(10 * mib, 2 * mib))
        assertNull(DeltaText.updated(10 * mib, 10 * mib))
        assertNull(DeltaText.updated(0, 0))
    }
}
