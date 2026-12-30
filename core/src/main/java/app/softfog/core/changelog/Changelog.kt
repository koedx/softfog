package app.softfog.core.changelog

/**
 * Notes split into the executive summary and the rest (spec 04-changelog.md). [highlights] are the
 * items under a heading named "Highlights" (any level); [rest] is everything else, as Markdown.
 */
data class ReleaseNotes(val highlights: List<String>, val rest: String) {
    val isEmpty: Boolean get() = highlights.isEmpty() && rest.isBlank()

    companion object {
        /** Release notes end here; the release page's footer below (licences, install hints) isn't shown in the app. */
        const val END_MARKER = "<!-- softfog-notes-end -->"
        private val HIGHLIGHTS = Regex("^(#{1,6})\\s+highlights\\s*#*\\s*$", RegexOption.IGNORE_CASE)
        private val HEADING = Regex("^(#{1,6})\\s+")
        private val ITEM = Regex("^\\s*[-*+]\\s+(.*)$")

        fun parse(markdown: String?): ReleaseNotes {
            if (markdown.isNullOrBlank()) return ReleaseNotes(emptyList(), "")
            val lines = markdown.replace("\r\n", "\n").substringBefore(END_MARKER).lines()
            val start = lines.indexOfFirst { HIGHLIGHTS.matches(it.trim()) }
            if (start < 0) return ReleaseNotes(emptyList(), lines.joinToString("\n").trim())
            val level = HIGHLIGHTS.matchEntire(lines[start].trim())!!.groupValues[1].length
            var end = start + 1
            while (end < lines.size) {
                val h = HEADING.find(lines[end])
                if (h != null && h.groupValues[1].length <= level) break
                end++
            }
            val section = lines.subList(start + 1, end)
            val items = mutableListOf<String>()
            val text = StringBuilder()
            for (line in section) {
                val m = ITEM.matchEntire(line)
                when {
                    m != null -> items += m.groupValues[1].trim()
                    line.isBlank() -> if (text.isNotEmpty()) { items += text.toString(); text.clear() }
                    // A continuation of the previous item, or a paragraph used as the summary.
                    line.startsWith(" ") && items.isNotEmpty() && text.isEmpty() -> items[items.lastIndex] = items.last() + " " + line.trim()
                    else -> { if (text.isNotEmpty()) text.append(' '); text.append(line.trim()) }
                }
            }
            if (text.isNotEmpty()) items += text.toString()
            val rest = (lines.subList(0, start) + lines.subList(end, lines.size)).joinToString("\n").trim()
            return ReleaseNotes(items, rest)
        }
    }
}

/**
 * One version's section of a changelog: "Unreleased", or a version with its date. [summary] is the
 * paragraph right under its heading, the release in one line.
 */
data class ChangelogEntry(val name: String, val date: String?, val notes: ReleaseNotes, val summary: String? = null) {
    val unreleased: Boolean get() = name.equals("Unreleased", ignoreCase = true)
    /** "0.0.9 · 2026-12-06", "Unreleased". */
    val title: String get() = if (date != null) "$name · $date" else name
    /** The release in one line: its [summary], else its first highlight, else the first line of its notes. */
    val summaryLine: String? by lazy {
        summary ?: notes.highlights.firstOrNull() ?: Markdown.blocks(notes.rest).firstNotNullOfOrNull {
            when (it) { is MdBlock.Bullet -> it.text; is MdBlock.Paragraph -> it.text; is MdBlock.Heading -> null }
        }
    }
    /** How many changes it lists; the highlights only count when they are all there is. */
    val changes: Int by lazy { Markdown.blocks(notes.rest).count { it is MdBlock.Bullet && it.depth == 0 }.takeIf { it > 0 } ?: notes.highlights.size }
    /** The full notes: the highlights, then the rest. */
    fun blocks(): List<MdBlock> = notes.highlights.map { MdBlock.Bullet(0, it) } + Markdown.blocks(notes.rest)
    /** Whether the full notes say more than [summaryLine]. */
    val hasNotes: Boolean by lazy {
        val b = blocks()
        b.size > 1 || b.singleOrNull().let { it != null && summary != null }
    }
}

/**
 * A changelog in the Keep a Changelog layout (keepachangelog.com): one `## [version] - date`
 * section per version, newest first, `## [Unreleased]` on top, an optional `### Highlights` list
 * first in each section. A paragraph right under a version's heading is its summary. Text before the
 * first section is the file's introduction and is skipped.
 */
data class Changelog(val entries: List<ChangelogEntry>) {
    /**
     * The section for an installed [version]: its own, else Unreleased when that has content (a dev
     * build made before its version's section was written), else null.
     */
    fun forVersion(version: String): ChangelogEntry? =
        entries.firstOrNull { it.name == version } ?: entries.firstOrNull { it.unreleased && !it.notes.isEmpty }

    companion object {
        private val SECTION = Regex("^##\\s+(.*?)\\s*$")
        private val LINK_DEF = Regex("^\\s{0,3}\\[[^\\]]+]:\\s*\\S+.*$")
        private val NOT_TEXT = Regex("^\\s*(#{1,6}\\s|[-*+]\\s|<!--)")
        private val TITLE = Regex("^\\[?([^\\]]+?)]?(?:\\s+[-–—]\\s+(\\d{4}-\\d{2}-\\d{2}))?$")

        fun parse(markdown: String): Changelog {
            val entries = mutableListOf<ChangelogEntry>()
            var title: String? = null
            val body = StringBuilder()
            fun flush() {
                val t = title ?: return
                val m = TITLE.matchEntire(t)
                val name = m?.groupValues?.get(1)?.trim() ?: t
                val date = m?.groupValues?.get(2)?.takeIf { it.isNotEmpty() }
                val (summary, notes) = splitSummary(body.toString())
                entries += ChangelogEntry(name, date, ReleaseNotes.parse(notes), summary)
                body.clear()
            }
            for (line in markdown.replace("\r\n", "\n").lines()) {
                val m = SECTION.matchEntire(line)
                if (m != null) { flush(); title = m.groupValues[1] }
                // Keep a Changelog's link definitions at the end belong to no section.
                else if (title != null && !LINK_DEF.matches(line)) body.append(line).append('\n')
            }
            flush()
            return Changelog(entries)
        }

        /** The paragraph a section starts with (null when it starts with a heading or a list), and what follows it. */
        private fun splitSummary(body: String): Pair<String?, String> {
            val lines = body.trim().lines()
            val first = lines.first()
            if (first.isBlank() || NOT_TEXT.containsMatchIn(first)) return null to body
            val end = lines.indexOfFirst { it.isBlank() || NOT_TEXT.containsMatchIn(it) }.let { if (it < 0) lines.size else it }
            return lines.subList(0, end).joinToString(" ") { it.trim() } to lines.subList(end, lines.size).joinToString("\n").trim()
        }
    }
}
