package app.softfog.core.position

/**
 * Where a long list is scrolled to (spec 05-position.md): the item at the top, counted from 1, of
 * [count]. An item is what the reader would name, such as a release or a torrent; it doesn't change with
 * font size, rotation or what is opened, so it leads back to the same place.
 */
data class ListPosition(val number: Int, val count: Int, val fraction: Float) {
    val percent: Int get() = (fraction * 100 + 0.001f).toInt().coerceIn(0, 100)
    /** "19/87 · 20%" */
    val label: String get() = "$number/$count · $percent%"

    companion object {
        /** [index] from 0; [within] is how much of that item has gone past the top, 0 to 1. At the [end] it reads N/N · 100%. */
        fun of(index: Int, count: Int, within: Float = 0f, end: Boolean = false): ListPosition {
            if (count <= 0) return ListPosition(0, 0, 0f)
            if (end) return ListPosition(count, count, 1f)
            val i = index.coerceIn(0, count - 1)
            return ListPosition(i + 1, count, ((i + within.coerceIn(0f, 1f)) / count).coerceIn(0f, 1f))
        }

        /** A list gets the readout when it is taller than this many screens. */
        const val MIN_SCREENS = 3
    }
}

/** What the reader typed in the jump box: a place in the list ([index] from 0), and whether it had to be moved into range. */
data class JumpTarget(val index: Int, val clamped: Boolean = false) {
    companion object {
        private val NUMBER = Regex("^#?(\\d{1,9})(?:\\s*/\\s*\\d+)?$")
        private val PERCENT = Regex("^(\\d{1,9})(?:[.,]\\d+)?\\s*%$")

        /**
         * "0.7.24" or "v0.7.24" (one of [names]), "0.7" (the first name in that series), "19",
         * "19/87" or "21%". Null when it is none of these. Out of range goes to the nearest end.
         */
        fun parse(text: String, names: List<String>): JumpTarget? {
            val t = text.trim()
            if (t.isEmpty() || names.isEmpty()) return null
            val last = names.lastIndex
            PERCENT.matchEntire(t)?.let { m ->
                val p = m.groupValues[1].toInt()
                // The first item whose readout says at least this much.
                return JumpTarget(((p.coerceAtMost(100).toLong() * names.size + 99) / 100).toInt().coerceIn(0, last), p > 100)
            }
            NUMBER.matchEntire(t)?.let { m ->
                val n = m.groupValues[1].toInt()
                return JumpTarget((n - 1).coerceIn(0, last), n < 1 || n > names.size)
            }
            val name = t.removePrefix("v").removePrefix("V")
            if (name.isEmpty()) return null
            val exact = names.indexOfFirst { it.equals(name, ignoreCase = true) }
            if (exact >= 0) return JumpTarget(exact)
            val prefix = name.trimEnd('.') + "."
            return names.indexOfFirst { it.startsWith(prefix, ignoreCase = true) }.takeIf { it >= 0 }?.let { JumpTarget(it) }
        }
    }
}
