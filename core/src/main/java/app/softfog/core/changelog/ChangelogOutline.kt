package app.softfog.core.changelog

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Releases that share major.minor, "0.7", with the date of the first of them ([since]); newest
 * first. Unreleased, and names that aren't versions, are a series of their own.
 */
data class ReleaseSeries(val name: String, val since: String?, val entries: List<ChangelogEntry>)

/** The changelog as the Full changelog screen shows it (spec 04-changelog.md). */
object ChangelogOutline {
    private val VERSION = Regex("^(\\d+\\.\\d+)\\.\\d+.*$")

    fun seriesOf(name: String): String = VERSION.matchEntire(name)?.groupValues?.get(1) ?: name

    /** Consecutive releases of the same series, in the file's order. */
    fun series(entries: List<ChangelogEntry>): List<ReleaseSeries> {
        val groups = mutableListOf<MutableList<ChangelogEntry>>()
        for (e in entries) {
            val last = groups.lastOrNull()
            if (last != null && seriesOf(last.first().name) == seriesOf(e.name)) last += e else groups += mutableListOf(e)
        }
        return groups.map { g -> ReleaseSeries(seriesOf(g.first().name), g.mapNotNull { it.date }.minOrNull(), g) }
    }

    /**
     * The list's rows: a header per series of more than one release, a header per release, and under an [open] release its
     * notes, one row per block so a long release is drawn piece by piece.
     */
    fun rows(entries: List<ChangelogEntry>, open: Set<String>): List<ChangelogRow> = buildList {
        var index = 0
        for (s in series(entries)) {
            if (s.entries.size > 1) add(ChangelogRow.Series(s, index))
            for (e in s.entries) {
                add(ChangelogRow.Release(e, index))
                if (e.name in open) e.blocks().forEachIndexed { i, b -> add(ChangelogRow.Note(e, index, i, b)) }
                index++
            }
        }
    }

    /** "30 Dec" in the reader's language, with the year when it isn't [today]'s; the text as it is when it's no date. */
    fun date(date: String, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): String {
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        return d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMM" else "d MMM yyyy", locale))
    }
}

/** One row of the changelog; [index] is the release's place, from 0 (a series header has its first release's). */
sealed interface ChangelogRow {
    val index: Int
    val key: String

    data class Series(val series: ReleaseSeries, override val index: Int) : ChangelogRow {
        override val key get() = "series $index ${series.name}"
    }
    data class Release(val entry: ChangelogEntry, override val index: Int) : ChangelogRow {
        override val key get() = "release $index"
    }
    data class Note(val entry: ChangelogEntry, override val index: Int, val part: Int, val block: MdBlock) : ChangelogRow {
        override val key get() = "note $index $part"
    }
}
