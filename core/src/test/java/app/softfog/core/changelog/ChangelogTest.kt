package app.softfog.core.changelog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {
    private val sample = javaClass.classLoader!!.getResource("changelog-sample.md")!!.readText()

    @Test fun `sections, dates and highlights`() {
        val log = Changelog.parse(sample)
        assertEquals(listOf("Unreleased", "0.2.0", "0.1.0"), log.entries.map { it.name })
        assertEquals(listOf(null, "2026-12-07", "2026-12-06"), log.entries.map { it.date })
        val v2 = log.entries[1]
        assertEquals(listOf("First highlight with a [link](https://example.com/a)", "Second highlight continued on the next line"), v2.notes.highlights)
        assertTrue(v2.notes.rest.startsWith("### Added"))
        assertTrue("link definitions stay out of the text", !log.entries[2].notes.rest.contains("compare"))
        assertEquals("0.2.0 · 2026-12-07", v2.title)
    }

    @Test fun `the installed version's section, else Unreleased`() {
        val log = Changelog.parse(sample)
        assertEquals("0.2.0", log.forVersion("0.2.0")!!.name)
        assertEquals("Unreleased", log.forVersion("0.3.0")!!.name)
        val noUnreleased = Changelog.parse(sample.replace(Regex("(?s)## \\[Unreleased].*?(?=## \\[0.2.0])"), ""))
        assertNull(noUnreleased.forVersion("0.3.0"))
    }

    @Test fun `release notes split at the highlights heading and end marker`() {
        val n = ReleaseNotes.parse("## Highlights\n- One\n- Two\n\n## Changes in this build\n- c (`abc`)\n\n${ReleaseNotes.END_MARKER}\nfooter")
        assertEquals(listOf("One", "Two"), n.highlights)
        assertEquals("## Changes in this build\n- c (`abc`)", n.rest)
        val para = ReleaseNotes.parse("### Highlights\nA faster updater.\n\n### Fixed\n- x")
        assertEquals(listOf("A faster updater."), para.highlights)
        assertEquals(ReleaseNotes(emptyList(), "just text"), ReleaseNotes.parse("just text"))
        assertTrue(ReleaseNotes.parse(null).isEmpty)
    }

    @Test fun `markdown blocks`() {
        val b = Markdown.blocks("# Title\n\nPara one\nwraps.\n\n- a\n  more\n  - nested\n* b\n\n[x]: https://x\n<!-- hidden -->\nend")
        assertEquals(
            listOf(
                MdBlock.Heading(1, "Title"), MdBlock.Paragraph("Para one wraps."),
                MdBlock.Bullet(0, "a more"), MdBlock.Bullet(1, "nested"), MdBlock.Bullet(0, "b"), MdBlock.Paragraph("end"),
            ),
            b,
        )
    }

    @Test fun `inline spans`() {
        assertEquals(
            listOf(
                MdSpan("Use "), MdSpan("bold", bold = true), MdSpan(" and "), MdSpan("code", code = true),
                MdSpan(" and "), MdSpan("a link", url = "https://x.org/p"), MdSpan(", see "), MdSpan("https://y.org", url = "https://y.org"), MdSpan("."),
            ),
            Markdown.spans("Use **bold** and `code` and [a link](https://x.org/p), see https://y.org."),
        )
        // Unsafe schemes stay plain text; escapes and unclosed marks are literal.
        assertEquals("[x](javascript:alert(1))", Markdown.plain("[x](javascript:alert(1))"))
        assertEquals(null, Markdown.spans("[x](intent://a)").firstOrNull { it.url != null })
        assertEquals("a*b `c", Markdown.plain("a\\*b `c"))
    }
}
