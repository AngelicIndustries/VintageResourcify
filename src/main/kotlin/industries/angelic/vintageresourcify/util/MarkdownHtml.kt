package industries.angelic.vintageresourcify.util

/** Translate the HTML subset used in project descriptions before CommonMark parses the result. */
internal object MarkdownHtml {
    // Match one tag at a time. A regex spanning a whole anchor or image group can
    // repeatedly scan the rest of the document or exhaust the JVM stack.
    private val tokens = Regex(
        """(?m)\\<|^ {0,3}(?:`{3,}+|~{3,}+)|^ {4}[^\n]*|`++|<!--|<(/?[a-zA-Z][\w-]*)(\s[^<>]*+)?/?>"""
    )
    private val attribute = Regex("""(?<!\S)([\w:-]++)\s*+=\s*+(?:"([^"]*+)"|'([^']*+)'|([^\s"'=<>`]+))""")

    fun convert(source: String): String {
        if ('<' !in source) return source
        val out = StringBuilder(source.length)
        var cursor = 0
        var anchorStart = 0
        var href: String? = null
        var ordered = false
        var table: HtmlTable? = null
        var tableLineEnd = -1
        var tableLine = false
        while (true) {
            val token = tokens.find(source, cursor) ?: break
            val pos = token.range.first
            out.append(source, cursor, pos)
            cursor = token.range.last + 1
            val raw = token.value
            if (raw == "<!--") {
                val end = source.indexOf("-->", cursor)
                if (end < 0) break
                cursor = end + 3
                continue
            }
            if (!raw.startsWith('<')) {
                // Code examples frequently contain literal tags, including sample img markup.
                val marker = raw.trimStart()
                if (marker.length >= 3 && marker.first() in "`~" && !raw.startsWith("    ") &&
                    (pos == 0 || source[pos - 1] == '\n')
                ) {
                    val end = Regex("(?m)^ {0,3}${marker.first()}{${marker.length},}+[ \\t]*$").find(source, cursor)
                    cursor = end?.range?.last?.plus(1) ?: source.length
                } else if (raw.startsWith('`')) {
                    val end = source.indexOf(raw, cursor)
                    if (end >= 0) cursor = end + raw.length
                }
                out.append(source, pos, cursor)
                continue
            }
            val tag = token.groupValues[1].lowercase()
            when (tag) {
                "img", "a" -> {
                    val attributes = token.groupValues[2]
                    val attrs = attribute.findAll(if (tag == "img") attributes.removeSuffix("/") else attributes).associate {
                        it.groupValues[1].lowercase() to it.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()
                    }
                    if (tag == "a") {
                        anchorStart = out.length
                        href = attrs["href"]?.takeIf { it.isNotBlank() }
                    } else {
                        val src = attrs["src"] ?: continue
                        val alt = attrs["alt"].orEmpty().replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
                        val size = listOf("width", "height").mapNotNull { key ->
                            attrs[key]?.toIntOrNull()?.takeIf { it > 0 }?.let { "$key=$it" }
                        }
                        out.append("![").append(alt).append("](").append(destination(src))
                        if (size.isNotEmpty()) out.append(" \"").append(size.joinToString(" ")).append('"')
                        out.append(')')
                    }
                }
                "/a" -> {
                    if (href != null && out.length > anchorStart) {
                        out.insert(anchorStart, '[').append("](").append(destination(href)).append(')')
                    }
                    href = null
                }
                "br" -> {
                    // A physical newline would split a GFM table row. Keep the inline
                    // break in that case so the renderer can wrap the cell itself.
                    if (pos >= tableLineEnd) {
                        tableLineEnd = source.indexOf('\n', pos).let { if (it == -1) source.length else it }
                        tableLine = '|' in source.substring(source.lastIndexOf('\n', pos) + 1, tableLineEnd)
                    }
                    out.append(if (tableLine || table != null) "<br>" else "\n\n")
                }
                "p", "/p", "div", "/div", "details", "/details", "/summary", "/ol", "/ul",
                "/h1", "/h2", "/h3", "/h4", "/h5", "/h6" -> out.append("\n\n")
                "h1", "h2", "h3", "h4", "h5", "h6" -> out.append("\n\n").append("#".repeat(tag[1] - '0')).append(' ')
                "hr" -> out.append("\n\n---\n\n")
                "strong", "/strong", "b", "/b" -> out.append("**")
                "em", "/em", "i", "/i" -> out.append('*')
                "code", "/code" -> out.append('`')
                "ol", "ul" -> {
                    ordered = tag == "ol"
                    out.append("\n\n")
                }
                "li" -> out.append(if (ordered) "\n1. " else "\n- ")
                "table" -> table = if (table == null && href == null) HtmlTable(out.length) else null
                "tr" -> {
                    out.append("\n\n")
                    table?.startRow()
                }
                "td", "th" -> table?.startCell(out.length, tag == "th")
                "/td", "/th" -> {
                    table?.endCell(out)
                    out.append("  ")
                }
                "/table" -> {
                    if (href == null) table?.finish(out)
                    table = null
                    out.append("\n\n")
                }
            }
        }
        return out.append(source, cursor, source.length).toString()
    }

    // Keep the readable row-by-row output for layout tables, irregular grids
    // and broken tags. Only convert a rectangular table with an explicit header.
    private class HtmlTable(private val start: Int) {
        private val rows = mutableListOf<MutableList<String>>()
        private var cellStart = -1
        private var valid = true

        fun startRow() {
            if (cellStart >= 0) valid = false
            rows.add(mutableListOf())
        }

        fun startCell(position: Int, header: Boolean) {
            if (rows.isEmpty() || cellStart >= 0 || (rows.size == 1 && !header)) valid = false
            cellStart = position
        }

        fun endCell(out: StringBuilder) {
            if (cellStart < 0) valid = false
            if (!valid) return
            val cell = out.substring(cellStart).trim()
            if ("![" in cell || '\n' in cell) valid = false
            rows.last().add(cell.replace("|", "\\|"))
            cellStart = -1
        }

        fun finish(out: StringBuilder) {
            if (!valid || cellStart >= 0 || rows.size < 2) return
            val columns = rows.first().size
            if (columns == 0 || rows.any { it.size != columns }) return
            out.setLength(start)
            out.append("\n\n")
            rows.forEachIndexed { index, row ->
                out.append(row.joinToString(" | ", "| ", " |\n"))
                if (index == 0) out.append("| --- ".repeat(columns)).append("|\n")
            }
        }
    }

    private fun destination(value: String): String = value
        .replace("\\", "\\\\")
        .replace(" ", "%20")
        .replace("(", "%28")
        .replace(")", "%29")
}
