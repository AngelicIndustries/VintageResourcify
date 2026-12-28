package industries.angelic.vintageresourcify.util

import kotlin.random.Random
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Heading
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.OrderedList
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.junit.Assert.*
import org.junit.Test

class MarkdownStressTest {
    @Test fun htmlBlocksAndInlineBreaksKeepStructure() {
        val doc = MarkdownRenderer.parse("""
            <h2>Install</h2><p>Use <strong>OptiFine</strong> first.</p><ol><li>Download</li><li>Enable</li></ol>

            | Mod | Info |
            | --- | --- |
            | <a href="https://example.com">Open this page</a> | One<br/>Two |
        """.trimIndent())
        assertEquals(2, (doc.firstChild as Heading).level)
        assertTrue(doc.firstChild.next.firstChild.next is StrongEmphasis)
        val list = doc.firstChild.next.next as OrderedList
        assertEquals("Enable", (list.lastChild.firstChild.firstChild as Text).literal)
        val row = (doc.lastChild as TableBlock).lastChild.firstChild
        assertEquals("https://example.com", (row.firstChild.firstChild as Link).destination)
        assertTrue(row.lastChild.firstChild.next is HtmlInline)
        assertEquals("Two", (row.lastChild.lastChild as Text).literal)
    }

    @Test fun htmlTablesKeepLinksAndCellBoundariesWithoutDroppingIrregularRows() {
        val header = "<table><thead><tr><th>Name</th><th>Notes</th></tr></thead>"
        val row = """<tr><td><a href="https://example.org">Pack</a></td><td>A | B<br/>C</td></tr>"""
        val table = MarkdownRenderer.parse(header + row + "</table>").firstChild as TableBlock
        val cells = table.lastChild.firstChild
        assertEquals("https://example.org", (cells.firstChild.firstChild as Link).destination)
        assertEquals("A | B", (cells.lastChild.firstChild as Text).literal)
        assertEquals("C", (cells.lastChild.lastChild as Text).literal)
        val uneven = MarkdownHtml.convert(header + row + "<tr><td>Keep this too</td></tr></table>")
        assertTrue("Keep this too" in uneven)
        assertFalse("| --- " in uneven)
    }

    @Test fun literalTagsInCodeAreNotRewritten() {
        val tag = """<img src="example.png"><br>"""
        val doc = MarkdownRenderer.parse("`$tag`\n\n~~~html\n$tag\n~~~")
        assertEquals(tag, (doc.firstChild.firstChild as Code).literal)
        assertEquals("$tag\n", (doc.lastChild as FencedCodeBlock).literal)
    }

    @Test fun linkedImageGroupsKeepTheDestinationAndDimensions() {
        val doc = MarkdownRenderer.parse(
            """[<img alt="A" width=120 data-src='old' src='https://example.com/a'> <img src=b/>](https://example.com/Foo_(bar))"""
        )
        val link = doc.firstChild.firstChild as Link
        assertEquals("https://example.com/Foo_(bar)", link.destination)
        assertEquals("https://example.com/a", (link.firstChild as Image).destination)
        assertEquals("width=120", (link.firstChild as Image).title)
        assertEquals("b", (link.lastChild as Image).destination)
    }

    @Test fun autolinksKeepBalancedParentheses() {
        val url = "https://example.com/Foo_(bar)"
        assertEquals(url, MarkdownRenderer.bareUrl("$url)."))
        assertEquals(url, MarkdownRenderer.bareUrl(url + "!".repeat(60_000)))
    }

    @Test fun repeatedMarkupCannotOverflowOrExpandIntoHugeTables() {
        val inputs = listOf(
            "[" + "<img src='a'> ".repeat(2_000) + "](https://example.com)",
            ">".repeat(15_000) + " quote",
            "*".repeat(64_000) + "nested" + "*".repeat(64_000),
            "*".repeat(400) + "nested" + "*".repeat(400),
            "|A|" + "X".repeat(8_000) + "|\n|-|-|\n" + "|b|c|\n".repeat(100),
            "|a".repeat(200) + "|\n" + "|-".repeat(200) + "|\n" + "|b|\n".repeat(200),
        )
        for (input in inputs) {
            val preview = MarkdownRenderer.parse(input).firstChild as FencedCodeBlock
            assertTrue(preview.literal.startsWith(input.take(10)))
            assertTrue(preview.literal.length <= 8193)
        }
        val anchors = "<a href='test'>".repeat(3_000) + "Still here"
        assertEquals("Still here", (MarkdownRenderer.parse(anchors).firstChild.firstChild as Text).literal)
    }

    @Test fun longTokensMakeProgressWithoutRepeatedlyMeasuringTheTail() {
        val word = "a😅".repeat(10_000)
        for (width in listOf(0, 1, 5, 13, 213)) {
            var measured = 0
            val result = StringBuilder()
            wrapWord(word, width, { measured += it.length; it.length }) {
                assertFalse(it.last().isHighSurrogate())
                assertTrue(it.length in 1..maxOf(width, 2))
                result.append(it)
            }
            assertEquals(word, result.toString())
            assertTrue(measured < word.length * 15)
        }
    }

    @Test fun mixedMarkdownFuzz() {
        val parts = listOf(
            "[", "]", "(", ")", "**", "_", "~", "~~", "|", "\\|", "\n", "\r\n", "\n\n", "\u0000", "😅",
            "<a href='test'>", "</a>", "<img src='x'/>", "<br/>", "<!--", "-->", "<b>", "</b>", "    ",
            "~~~\n", "`", "```", "!", "<", ">", "## ", "<table>", "<tr>", "<td>", "</td>", "</table>", "text", "1. ", "----", "https://example.com",
        )
        val random = Random(542106)
        repeat(1_000) {
            val input = buildString { repeat(random.nextInt(8, 160)) { append(parts.random(random)) } }
            MarkdownRenderer.parse(input)
        }
    }
}
