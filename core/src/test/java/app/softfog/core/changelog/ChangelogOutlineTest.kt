package app.softfog.core.changelog

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogOutlineTest {
    private val log = Changelog.parse(
        """
        # Changelog

        ## [Unreleased]
        Soon.

        ## [0.2.1] - 2026-12-09

        Copy a magnet link
        or a hash

        ### Highlights
        - Short

        ### Added
        - One
          - Detail
        - Two

        ### Fixed
        - Three

        ## [0.2.0] - 2026-12-07
        ### Highlights
        - First
        - Second

        ## [0.1.0] - 2025-12-06
        - Only one
        """.trimIndent(),
    )

    @Test fun `the paragraph under the heading is the summary`() {
        val e = log.entries[1]
        assertEquals("Copy a magnet link or a hash", e.summary)
        assertEquals(listOf("Short"), e.notes.highlights)
        assertTrue(e.notes.rest.startsWith("### Added"))
        assertEquals(3, e.changes)
        assertTrue(e.hasNotes)
    }

    @Test fun `older sections without a summary show their first change`() {
        assertNull(log.entries[2].summary)
        assertEquals("First", log.entries[2].summaryLine)
        assertEquals(2, log.entries[2].changes)
        assertEquals("Only one", log.entries[3].summaryLine)
        assertFalse("nothing more to show", log.entries[3].hasNotes)
        assertFalse(log.entries[0].hasNotes)
    }

    @Test fun `series share major and minor and date from their first release`() {
        val s = ChangelogOutline.series(log.entries)
        assertEquals(listOf("Unreleased", "0.2", "0.1"), s.map { it.name })
        assertEquals(listOf(null, "2026-12-07", "2025-12-06"), s.map { it.since })
    }

    @Test fun `an open release adds one row per block`() {
        val closed = ChangelogOutline.rows(log.entries, emptySet())
        assertEquals("only 0.2 has more than one release", 1 + 4, closed.size)
        val open = ChangelogOutline.rows(log.entries, setOf("0.2.1"))
        val notes = open.filterIsInstance<ChangelogRow.Note>()
        assertEquals(7, notes.size) // the highlight, two headings, three changes, one detail
        assertTrue(notes.all { it.index == 1 })
        assertEquals(open.size, open.map { it.key }.toSet().size)
    }

    @Test fun `dates are short, with another year's year`() {
        val today = LocalDate.of(2026, 12, 30)
        assertEquals("7 Dec", ChangelogOutline.date("2026-12-07", today, Locale.UK))
        assertEquals("6 Dec 2025", ChangelogOutline.date("2025-12-06", today, Locale.UK))
        assertEquals("soon", ChangelogOutline.date("soon", today))
    }
}
