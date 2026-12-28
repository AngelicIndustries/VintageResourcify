package industries.angelic.vintageresourcify.util

import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.drawable.Rectangle
import com.cleanroommc.modularui.widget.ParentWidget
import industries.angelic.vintageresourcify.util.MarkdownParagraph.Run
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.Node

private typealias TableCells = List<List<Run>>

internal object MarkdownTable {
    private class Row : ParentWidget<Row>()
    private fun Node.children() = generateSequence(firstChild) { it.next }

    private fun mark(cell: List<Run>): Boolean? {
        val text = cell.singleOrNull()?.takeIf { it.linkUrl == null }?.text ?: return null
        return when (text.trim().removeSuffix("\uFE0F")) {
            "\u2705", "\u2713", "\u2714" -> true
            "\u274C", "\u2717", "\u2718" -> false
            else -> null
        }
    }

    // Vanilla fonts lack emoji. Only collapse a matrix if every value is a check or cross.
    internal fun compact(rows: List<TableCells>, supported: String, none: String): List<TableCells> {
        val headers = rows.firstOrNull() ?: return rows
        if (rows.size < 2 || headers.size < 2 || headers.drop(1).any { it.isEmpty() }) return rows
        val result = mutableListOf(listOf(headers.first(), listOf(Run(supported, "", null))))
        for (row in rows.drop(1)) {
            if (row.size != headers.size) return rows
            val labels = mutableListOf<Run>()
            for (i in 1 until headers.size) {
                if (mark(row[i]) ?: return rows) {
                    if (labels.isNotEmpty()) labels += Run(", ", "", null)
                    labels += headers[i]
                }
            }
            result += listOf(row.first(), labels.ifEmpty { listOf(Run(none, "", null)) })
        }
        return result
    }

    fun render(table: TableBlock, width: Int, theme: MarkdownTheme, runs: (Node) -> List<Run>): List<IWidget> {
        val raw = table.children().flatMap { it.children() }.map { row ->
            row.children().map(runs).toList()
        }.toList()
        if (raw.isEmpty() || raw.first().isEmpty()) return emptyList()
        val rows = compact(raw, localize("resourcify.table.supported"), localize("resourcify.table.none"))
        val headers = rows.first().map { cell -> cell.map { it.copy(styles = it.styles + "\u00a7l") } }
        val stacked = width / headers.size < 52
        val columns = if (stacked) 1 else headers.size
        // Give names more room in compact compatibility tables.
        val boundaries = if (rows !== raw && !stacked) intArrayOf(0, width * 55 / 100, width)
            else IntArray(columns + 1) { it * width / columns }
        val result = mutableListOf<IWidget>()
        rows.forEachIndexed { index, cells ->
            if (stacked && index == 0 && rows.size > 1) return@forEachIndexed
            val row = Row().width(width)
            val fill = if (index == 0) 0x55000000 else 0x20000000
            if (index % 2 == 0) row.background(Rectangle().color(fill or theme.rule))
            var bottom = 3
            cells.forEachIndexed { i, cell ->
                val content = when {
                    index == 0 -> headers[i]
                    stacked -> headers[i] + Run("  ", "", null) + cell
                    else -> cell
                }
                val col = if (stacked) 0 else i
                val x = boundaries[col] + 3
                val y = if (stacked) bottom else 3
                val w = (boundaries[col + 1] - x - 3).coerceAtLeast(1)
                val paragraph = MarkdownParagraph(content, w, theme).width(w).left(x).top(y)
                row.child(paragraph)
                bottom = maxOf(bottom, y + paragraph.defaultHeight)
            }
            result.add(row.height(bottom + 3))
        }
        return result
    }
}
