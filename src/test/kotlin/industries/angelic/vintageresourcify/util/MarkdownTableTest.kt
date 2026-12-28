package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.util.MarkdownParagraph.Run
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.Paragraph
import org.commonmark.node.Text
import org.junit.Assert.*
import org.junit.Test

class MarkdownTableTest {
    @Test fun badgesAndHtmlLinksSurviveInHeadingsAndTables() {
        val doc = MarkdownRenderer.parse("""
            # Pack <br> [![Release](https://img.shields.io/example)](https://example.com/latest)

            | Mod | Version |
            | --- | --- |
            | <a href='https://example.com'><img alt="Demo" src="https://example.com/img"></a> | 1.7 |
        """.trimIndent())
        val release = doc.firstChild.next.firstChild as Link
        assertEquals("https://example.com/latest", release.destination)
        assertEquals("Release", (release.firstChild.firstChild as Text).literal)
        val table = doc.lastChild as TableBlock
        val mod = table.lastChild.firstChild.firstChild.firstChild as Link
        assertEquals("https://example.com", mod.destination)
        assertTrue(mod.firstChild is Image)
    }

    @Test fun decorativeDashesAreRemovedOnlyOnLinkStrips() {
        fun strip(source: String) = MarkdownRenderer.linkStrip(MarkdownRenderer.parse(source).firstChild as Paragraph)
        val links = strip("-------- [**One Style**](https://one) -------------- [Two](https://two) --------")
        assertEquals(listOf("https://one", "https://two"), links?.map { it.destination })
        assertEquals(2, strip("----- [One](https://one) ---- [Two](https://two) -----")?.size)
        assertNull(strip("Use [One](https://one) -------- or [Two](https://two)"))
        assertNull(strip("[One](https://one) - [Two](https://two)"))
        assertNull(strip("`--------` [One](https://one)"))
    }

    private fun cell(text: String) = listOf(Run(text, "", null))

    @Test fun onlyPureCheckmarkMatricesAreCondensed() {
        val mod = listOf(Run("Example", "", "https://example.com"))
        val header = listOf(cell("Mod"), cell("1.20"), cell("1.19"), cell("1.18"))
        val row = listOf(mod, cell("\u2705"), cell("\u274c"), cell("\u2714\ufe0f"))
        val rows = listOf(header, row, listOf(mod, cell("\u2717"), cell("\u2717"), cell("\u2717")))
        val compact = MarkdownTable.compact(rows, "Supported", "None")
        assertEquals(mod, compact[1][0])
        assertEquals("1.20, 1.18", compact[1][1].joinToString("") { it.text })
        assertEquals("None", compact[2][1].single().text)
        val mixed = listOf(header, row, row.dropLast(1) + listOf(cell("Partial")))
        assertSame(mixed, MarkdownTable.compact(mixed, "Supported", "None"))
    }
}
