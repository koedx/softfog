package app.softfog.core.position

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListPositionTest {
    @Test fun `the readout`() {
        assertEquals("1/87 · 0%", ListPosition.of(0, 87).label)
        assertEquals("19/87 · 20%", ListPosition.of(18, 87).label)
        assertEquals("87/87 · 98%", ListPosition.of(86, 87).label)
        assertEquals("87/87 · 100%", ListPosition.of(80, 87, end = true).label)
        assertEquals("0/0 · 0%", ListPosition.of(0, 0).label)
        assertEquals("2/4 · 37%", ListPosition.of(1, 4, within = 0.5f).label)
    }

    private val names = listOf("Unreleased", "0.7.24", "0.7.2", "0.6.17", "0.6.1")

    @Test fun `jump by version or series`() {
        assertEquals(JumpTarget(1), JumpTarget.parse(" v0.7.24 ", names))
        assertEquals(JumpTarget(2), JumpTarget.parse("0.7.2", names))
        assertEquals(JumpTarget(3), JumpTarget.parse("0.6", names))
        assertEquals(JumpTarget(0), JumpTarget.parse("unreleased", names))
        assertNull(JumpTarget.parse("0.9", names))
        assertNull(JumpTarget.parse("v", names))
        assertNull(JumpTarget.parse("", names))
    }

    @Test fun `jump by number, moved into range`() {
        assertEquals(JumpTarget(2), JumpTarget.parse("3", names))
        assertEquals(JumpTarget(2), JumpTarget.parse("3/5", names))
        assertEquals(JumpTarget(4, clamped = true), JumpTarget.parse("99", names))
        assertEquals(JumpTarget(0, clamped = true), JumpTarget.parse("0", names))
    }

    @Test fun `a percentage lands on the first item that reads at least that`() {
        val many = List(87) { "n$it" }
        for (p in 0..98) {
            val i = JumpTarget.parse("$p%", many)!!.index
            assert(ListPosition.of(i, 87).percent >= p) { "$p% went to ${ListPosition.of(i, 87).label}" }
            if (i > 0) assert(ListPosition.of(i - 1, 87).percent < p) { "$p% went past ${ListPosition.of(i - 1, 87).label}" }
        }
        assertEquals(JumpTarget(86), JumpTarget.parse("100%", many))
        assertEquals(JumpTarget(86, clamped = true), JumpTarget.parse("150 %", many))
    }
}
