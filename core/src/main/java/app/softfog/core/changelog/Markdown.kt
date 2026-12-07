package app.softfog.core.changelog

/**
 * The small part of Markdown that changelogs and release notes use (spec 04-changelog.md):
 * headings, bullets (nested by indentation), paragraphs, and inline bold, code and links. Anything
 * else is shown as plain text. Kept here so the library needs no Markdown dependency.
 */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    /** [depth] 0 for a top-level bullet, 1 and up for nested ones. */
    data class Bullet(val depth: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

/** One run of inline text: plain, bold, code or a link to [url]. */
data class MdSpan(val text: String, val bold: Boolean = false, val code: Boolean = false, val url: String? = null)

object Markdown {
    private val HEADING = Regex("^(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val BULLET = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val LINK_DEF = Regex("^\\s{0,3}\\[[^\\]]+]:\\s*\\S+.*$")
    private val COMMENT = Regex("<!--.*?-->")

    fun blocks(markdown: String): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        val para = StringBuilder()
        var bullet: MdBlock.Bullet? = null
        fun flush() {
            bullet?.let { out += it }; bullet = null
            if (para.isNotBlank()) out += MdBlock.Paragraph(para.toString().trim())
            para.clear()
        }
        for (raw in markdown.replace("\r\n", "\n").replace(COMMENT, "").lines()) {
            val line = raw.replace("\t", "    ")
            if (line.isBlank()) { flush(); continue }
            if (LINK_DEF.matches(line)) continue
            val heading = HEADING.matchEntire(line)
            if (heading != null) {
                flush(); out += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2]); continue
            }
            val item = BULLET.matchEntire(line)
            if (item != null) {
                flush()
                bullet = MdBlock.Bullet((item.groupValues[1].length / 2).coerceAtMost(3), item.groupValues[2].trim())
                continue
            }
            val b = bullet
            // An indented line under a bullet continues it; anything else is a paragraph.
            if (b != null && line.startsWith(" ")) bullet = b.copy(text = b.text + " " + line.trim())
            else {
                if (b != null) { out += b; bullet = null }
                if (para.isNotEmpty()) para.append(' ')
                para.append(line.trim())
            }
        }
        flush()
        return out
    }

    /** Inline spans: `**bold**`, `__bold__`, `` `code` ``, `[text](url)`, bare https links; `\` escapes. */
    fun spans(text: String): List<MdSpan> {
        val out = mutableListOf<MdSpan>()
        val plain = StringBuilder()
        var bold = false
        fun emit(span: MdSpan) {
            if (plain.isNotEmpty()) { out += MdSpan(plain.toString(), bold = bold); plain.clear() }
            out += span
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length && text[i + 1] in "\\`*_[]()#+-.!" -> { plain.append(text[i + 1]); i += 2 }
                c == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end < 0) { plain.append(c); i++ } else { emit(MdSpan(text.substring(i + 1, end), bold = bold, code = true)); i = end + 1 }
                }
                (c == '*' || c == '_') && text.startsWith("$c$c", i) -> {
                    if (plain.isNotEmpty()) { out += MdSpan(plain.toString(), bold = bold); plain.clear() }
                    bold = !bold; i += 2
                }
                c == '[' -> {
                    val close = text.indexOf("](", i + 1)
                    val end = if (close > 0) text.indexOf(')', close + 2) else -1
                    val url = if (end > 0) text.substring(close + 2, end).trim() else ""
                    if (end > 0 && isSafeUrl(url)) {
                        emit(MdSpan(text.substring(i + 1, close), bold = bold, url = url)); i = end + 1
                    } else { plain.append(c); i++ }
                }
                text.startsWith("https://", i) && (i == 0 || text[i - 1].isWhitespace() || text[i - 1] == '(') -> {
                    var end = i
                    while (end < text.length && !text[end].isWhitespace() && text[end] != ')') end++
                    while (end > i && text[end - 1] in ".,;:!?") end--
                    emit(MdSpan(text.substring(i, end), bold = bold, url = text.substring(i, end))); i = end
                }
                else -> { plain.append(c); i++ }
            }
        }
        if (plain.isNotEmpty()) out += MdSpan(plain.toString(), bold = bold)
        return out
    }

    /** Only web links open; anything else (intent:, file:, javascript:) stays plain text. */
    fun isSafeUrl(url: String) = url.startsWith("https://") || url.startsWith("http://")

    /** The text without Markdown marks, for one-line summaries. */
    fun plain(text: String) = spans(text).joinToString("") { it.text }
}
