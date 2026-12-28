/*
 * This file is part of Resourcify
 * Copyright (C) 2024 DeDiamondPro
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License Version 3 as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package industries.angelic.vintageresourcify.util

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.drawable.Rectangle
import com.cleanroommc.modularui.widgets.TextWidget
import com.cleanroommc.modularui.widgets.layout.Flow
import industries.angelic.vintageresourcify.config.Config
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.ScaledResolution
import java.net.URL
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.CustomBlock
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * Parses CommonMark + HTML and emits a vertical stack of [TextWidget]s sized
 * to fit the given column width. Per-block color comes from a [MarkdownTheme]
 * (light vs dark via Config.instance.markdownTheme); inline run-styling
 * (bold/italic) still rides on Minecraft `§` codes which the FontRenderer
 * blends with the base color.
 */
object MarkdownRenderer {

    private val parser = Parser.builder().extensions(listOf(TablesExtension.create())).build()
    // GFM-style bare URL autolinking. CommonMark only links explicit
    // <url> / [text](url) forms, but Modrinth bodies routinely paste raw
    // URLs in paragraphs.
    private val BARE_URL = Regex("""\bhttps?://[^\s<>\[\]"']+""")
    private val htmlTag = Regex("""</?[a-zA-Z][\w-]*(?:\s[^>]*)?/?>""")
    private val htmlBreak = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    // Catches <img ... src="..." ... alt="..."> with attributes in any order
    // and optional self-close. Modrinth bodies frequently embed bare HTML img
    // tags (with no surrounding markdown image syntax), so converting them up
    // front before the generic htmlTag strip means commonmark can see them
    // as Image nodes.
    private val htmlImg = Regex(
        """<img\b([^>]*?)/?>""",
        RegexOption.IGNORE_CASE
    )
    private val htmlAnchor = Regex(
        """<a\b[^>]*?\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))[^>]*>([\s\S]*?)</a>""",
        RegexOption.IGNORE_CASE
    )
    // Match markdown links whose label is one or more raw HTML images:
    // [<img .../> <img .../>](https://example.com). Without this pass, the
    // later bare <img> promotion leaves the surrounding "[ ... ](url)" text
    // visible around a block image.
    private val markdownLinkedHtmlImages = Regex(
        """\[((?:\s*<img\b[^>]*?/?>\s*)+)]\(([^)\s]+)(?:\s+"[^"]*")?\)""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val attrSrc = Regex("""src\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
    private val attrAlt = Regex("""alt\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
    private val attrWidth = Regex("""width\s*=\s*(?:"(\d+)"|'(\d+)'|(\d+))""", RegexOption.IGNORE_CASE)
    private val attrHeight = Regex("""height\s*=\s*(?:"(\d+)"|'(\d+)'|(\d+))""", RegexOption.IGNORE_CASE)
    private val titleWidth = Regex("""(?:^|\s)width=(\d+)(?:\s|$)""")
    private val titleHeight = Regex("""(?:^|\s)height=(\d+)(?:\s|$)""")

    internal fun parse(markdown: String): Node {
        // Keep anchors and images inline so headings and table cells survive HTML conversion.
        val withLinkedImages = htmlAnchor.replace(markdown) { m ->
            val href = m.groupValues.subList(1, 4).firstOrNull { it.isNotEmpty() } ?: return@replace m.value
            val inner = m.groupValues[4].trim().replace(Regex("""\s*\n\s*"""), " ")
            "[$inner](" + escapeDestination(href) + ")"
        }
        // Markdown link around raw HTML image(s):
        // [<img src=A/> <img src=B/>](href) -> [![alt](A)](href) [![alt](B)](href)
        val withMarkdownLinkedImages = markdownLinkedHtmlImages.replace(withLinkedImages) { m ->
            val inner = m.groupValues[1]
            val href = m.groupValues[2]
            val images = htmlImg.findAll(inner).mapNotNull { img ->
                val attrs = img.groupValues[1]
                val src = attrValue(attrSrc, attrs) ?: return@mapNotNull null
                val alt = attrValue(attrAlt, attrs) ?: ""
                "[${markdownImage(alt, src, attrs)}](${escapeDestination(href)})"
            }.toList()
            images.joinToString(" ")
        }
        // Second: bare <img> outside an anchor -> plain markdown image.
        val withImages = htmlImg.replace(withMarkdownLinkedImages) { m ->
            val attrs = m.groupValues[1]
            val src = attrValue(attrSrc, attrs) ?: return@replace ""
            val alt = attrValue(attrAlt, attrs) ?: ""
            markdownImage(alt, src, attrs)
        }
        val cleaned = withImages.replace(htmlBreak, "\n\n").replace(htmlTag, "")
        return parser.parse(cleaned)
    }

    // Some READMEs center links with long strings of dashes. Only simplify
    // paragraphs made entirely of links and decorative padding.
    internal fun linkStrip(paragraph: Paragraph): List<Link>? {
        val children = generateSequence(paragraph.firstChild) { it.next }.toList()
        val links = children.filterIsInstance<Link>()
        if (links.isEmpty() || children.size == links.size) return null
        for (child in children) {
            if (child is Link) continue
            val padding = (child as? Text)?.literal?.trim() ?: return null
            if (padding.length < 6 || padding.any { it != '-' }) return null
        }
        return links
    }

    internal fun render(doc: Node, widthPx: Int): List<IWidget> {
        val theme = MarkdownThemes.named(Config.instance.markdownTheme)
        val out = mutableListOf<IWidget>()
        doc.accept(BlockEmitter(out, widthPx, theme))
        return out
    }

    private class BlockEmitter(
        private val out: MutableList<IWidget>,
        private val width: Int,
        private val theme: MarkdownTheme,
    ) : AbstractVisitor() {

        override fun visit(heading: Heading) {
            emitInline(heading, "\u00a7l")
            if (heading.level <= 2) {
                emitRule()
            }
            spacer()
        }

        override fun visit(paragraph: Paragraph) {
            linkStrip(paragraph)?.let { links ->
                val text = mutableListOf<MarkdownParagraph.Run>()
                for (link in links) {
                    if (text.isNotEmpty()) text += MarkdownParagraph.Run("  ·  ", "", null)
                    collectRuns(link, "§n", link.destination, text)
                }
                out += MarkdownParagraph(text, width, theme)
                spacer()
                return
            }
            // If the paragraph contains only image nodes (or links wrapping
            // image nodes), emit each as a block-level rendered image, with
            // the surrounding link's href attached so clicks open the URL.
            val imageEntries = mutableListOf<ImageEntry>()
            var hasNonImage = false
            var child = paragraph.firstChild
            while (child != null) {
                when (child) {
                    is Image -> imageEntries.add(ImageEntry(child, null))
                    is Link -> {
                        // Links containing only images are the [![alt](src)](href)
                        // shape, sometimes repeated for compact badge rows.
                        val innerImages = imageOnlyImages(child)
                        if (innerImages != null) {
                            innerImages.forEach { imageEntries.add(ImageEntry(it, child.destination)) }
                        } else {
                            hasNonImage = true
                        }
                    }
                    is Text -> if (child.literal.isNotBlank()) hasNonImage = true
                    is SoftLineBreak, is HardLineBreak -> {}
                    else -> hasNonImage = true
                }
                child = child.next
            }
            if (imageEntries.isNotEmpty() && !hasNonImage && imageEntries.none { it.isBadge() }) {
                emitImages(imageEntries)
            } else {
                emitInline(paragraph)
            }
            spacer()
        }

        private fun ImageEntry.isBadge(): Boolean =
            linkUrl != null && image.destination.substringBefore('?').contains("shields.io/")

        private fun runs(node: Node, styles: String = "") = mutableListOf<MarkdownParagraph.Run>().also {
            collectRuns(node, styles, null, it)
        }

        private fun emitInline(node: Node, styles: String = "", prefix: String = "") {
            val text = runs(node, styles)
            if (prefix.isNotEmpty()) text.add(0, MarkdownParagraph.Run(prefix, "", null))
            if (text.isNotEmpty()) out += MarkdownParagraph(text, width, theme)
        }

        override fun visit(customBlock: CustomBlock) {
            if (customBlock is TableBlock) {
                out += MarkdownTable.render(customBlock, width, theme) { runs(it) }
                spacer()
            } else visitChildren(customBlock)
        }

        private fun emitImages(entries: List<ImageEntry>) {
            val rendered = mutableListOf<RenderedImage>()
            entries.forEach { entry ->
                val url = try { URL(entry.image.destination) } catch (_: Exception) { null }
                if (url == null) {
                    val alt = collectInline(entry.image)
                    if (alt.isNotEmpty()) emitLines("[$alt]", theme.muted)
                    return@forEach
                }
                val size = imageSizeHint(entry.image)
                val requestedWidth = size.width?.let(::imagePixelsToGuiUnits)
                val requestedHeight = size.height?.let(::imagePixelsToGuiUnits)
                val widget = MarkdownImage(
                    url, width, entry.linkUrl, requestedWidth, requestedHeight, collectInline(entry.image),
                    if (entry.linkUrl != null) theme.link else theme.muted,
                )
                rendered += RenderedImage(widget, requestedWidth?.coerceAtMost(width) ?: width, requestedWidth != null)
            }
            if (rendered.size > 1 && rendered.all { it.hasFixedWidth }) {
                emitImageRows(rendered)
            } else {
                rendered.forEach { out += it.widget }
            }
        }

        private fun emitImageRows(images: List<RenderedImage>) {
            val gap = 6
            val row = mutableListOf<RenderedImage>()
            var rowWidth = 0

            fun flushRow() {
                if (row.isEmpty()) return
                val flow = Flow.row()
                    .width(rowWidth.coerceAtLeast(1))
                    .coverChildrenHeight(8)
                    .childPadding(gap)
                row.forEach { flow.child(it.widget) }
                out += flow
                row.clear()
                rowWidth = 0
            }

            images.forEach { image ->
                val extraGap = if (row.isEmpty()) 0 else gap
                val candidateWidth = rowWidth + extraGap + image.layoutWidth
                if (row.isNotEmpty() && candidateWidth > width) {
                    flushRow()
                }
                if (row.isNotEmpty()) rowWidth += gap
                row += image
                rowWidth += image.layoutWidth
            }
            flushRow()
        }

        private fun appendTextWithAutolinks(
            literal: String,
            styles: String,
            linkUrl: String?,
            out: MutableList<MarkdownParagraph.Run>,
        ) {
            // If we're already inside an explicit Link, don't carve out
            // sub-links - the surrounding URL wins.
            if (linkUrl != null) {
                out += MarkdownParagraph.Run(literal, styles, linkUrl)
                return
            }
            var cursor = 0
            for (m in BARE_URL.findAll(literal)) {
                if (m.range.first > cursor) {
                    out += MarkdownParagraph.Run(literal.substring(cursor, m.range.first), styles, null)
                }
                var url = m.value
                // Strip common sentence-final punctuation so "see foo.com." doesn't
                // resolve to "foo.com." (which 404s) - mirrors GFM behavior.
                while (url.isNotEmpty() && url.last() in ".,;:!?)") {
                    url = url.dropLast(1)
                }
                if (url.isNotEmpty()) {
                    out += MarkdownParagraph.Run(url, styles + "§n", url)
                }
                val tail = m.value.length - url.length
                cursor = m.range.last + 1 - tail
            }
            if (cursor < literal.length) {
                out += MarkdownParagraph.Run(literal.substring(cursor), styles, null)
            }
        }

        private fun collectRuns(
            node: Node,
            styles: String,
            linkUrl: String?,
            out: MutableList<MarkdownParagraph.Run>,
        ) {
            var child = node.firstChild
            while (child != null) {
                when (child) {
                    is Text -> appendTextWithAutolinks(child.literal, styles, linkUrl, out)
                    is StrongEmphasis -> collectRuns(child, styles + "§l", linkUrl, out)
                    is Emphasis -> collectRuns(child, styles + "§o", linkUrl, out)
                    is Code -> out += MarkdownParagraph.Run(child.literal, styles + "§o", linkUrl)
                    is Link -> {
                        val destination = child.destination
                        val images = imageOnlyImages(child)
                        if (images != null) {
                            images.forEach { image ->
                                val alt = collectInline(image).ifBlank { destination }
                                out += MarkdownParagraph.Run(alt, styles + "\u00a7n", destination)
                            }
                        } else {
                            collectRuns(child, styles + "§n", child.destination, out)
                        }
                    }
                    is Image -> {
                        val alt = collectInline(child)
                        if (alt.isNotEmpty()) out += MarkdownParagraph.Run(alt, styles, linkUrl)
                    }
                    is SoftLineBreak -> out += MarkdownParagraph.Run(" ", styles, linkUrl)
                    is HardLineBreak -> out += MarkdownParagraph.Run("\n", styles, linkUrl)
                    is HtmlInline -> { /* stripped earlier */ }
                    else -> collectRuns(child, styles, linkUrl, out)
                }
                child = child.next
            }
        }

        override fun visit(bulletList: BulletList) {
            visitChildren(bulletList)
            spacer()
        }

        override fun visit(orderedList: OrderedList) {
            visitChildren(orderedList)
            spacer()
        }

        override fun visit(listItem: ListItem) {
            var child = listItem.firstChild
            while (child != null) {
                if (child is Paragraph) emitInline(child, prefix = "- ") else child.accept(this)
                child = child.next
            }
        }

        override fun visit(blockQuote: BlockQuote) {
            var child = blockQuote.firstChild
            while (child != null) {
                if (child is Paragraph) emitInline(child, prefix = "> ") else child.accept(this)
                child = child.next
            }
            spacer()
        }

        override fun visit(fencedCodeBlock: FencedCodeBlock) {
            fencedCodeBlock.literal.lineSequence().forEach { emitLines(it, theme.code) }
            spacer()
        }

        override fun visit(indentedCodeBlock: IndentedCodeBlock) {
            indentedCodeBlock.literal.lineSequence().forEach { emitLines("    " + it, theme.code) }
            spacer()
        }

        override fun visit(thematicBreak: ThematicBreak) {
            emitRule()
            spacer()
        }

        override fun visit(htmlBlock: HtmlBlock) {
            // Tags already stripped at the top-level entry point.
        }

        private fun emitLines(text: String, color: Int) {
            val fr = Minecraft.getMinecraft().fontRenderer ?: run {
                out += widget(text, color)
                return
            }
            @Suppress("UNCHECKED_CAST")
            val wrapped = fr.listFormattedStringToWidth(text, width) as List<String>
            (if (wrapped.isEmpty()) listOf(text) else wrapped).forEach { line ->
                out += widget(line, color)
            }
        }

        private fun widget(line: String, color: Int): IWidget {
            // TextWidget.draw reads its own .color field and ignores the IKey's
            // color, so the color must be set on the widget rather than on the
            // wrapped IKey.
            return TextWidget(IKey.str(line))
                .widthRel(1f)
                .color(color)
                .alignment(com.cleanroommc.modularui.utils.Alignment.TopLeft)
        }

        private fun emitRule() {
            // Use the renderer's measured text budget, not widthRel(1f):
            // ListWidget/padding/scrollbar layout can make a relative child
            // wider than the column width used for wrapping.
            out += TextWidget(IKey.str(""))
                .width(width.coerceAtLeast(1))
                .height(1)
                .background(Rectangle().color(0xFF000000.toInt() or (theme.rule and 0xFFFFFF)))
        }

        private fun spacer() {
            out += TextWidget(IKey.str("")).widthRel(1f).height(4)
        }
    }

    private data class ImageEntry(val image: Image, val linkUrl: String?)
    private data class ImageSizeHint(val width: Int?, val height: Int?)
    private data class RenderedImage(val widget: MarkdownImage, val layoutWidth: Int, val hasFixedWidth: Boolean)

    /** Return Image children if [link] contains only images and whitespace. */
    private fun imageOnlyImages(link: Link): List<Image>? {
        val images = mutableListOf<Image>()
        var child = link.firstChild
        while (child != null) {
            when (child) {
                is Image -> images += child
                is Text -> if (child.literal.isNotBlank()) return null
                is SoftLineBreak, is HardLineBreak -> {}
                else -> return null
            }
            child = child.next
        }
        return images.ifEmpty { null }
    }

    private fun attrValue(regex: Regex, attrs: String): String? {
        val match = regex.find(attrs) ?: return null
        return match.groupValues.asSequence()
            .drop(1)
            .firstOrNull { it.isNotEmpty() }
    }

    private fun attrInt(regex: Regex, attrs: String): Int? {
        return attrValue(regex, attrs)?.toIntOrNull()?.takeIf { it > 0 }
    }

    private fun markdownImage(alt: String, src: String, attrs: String): String {
        val title = imageTitle(attrs)
        return buildString {
            append("![")
            append(escapeLabel(alt))
            append("](")
            append(escapeDestination(src))
            if (title != null) {
                append(" \"")
                append(escapeTitle(title))
                append("\"")
            }
            append(")")
        }
    }

    private fun imageTitle(attrs: String): String? {
        val parts = mutableListOf<String>()
        attrInt(attrWidth, attrs)?.let { parts += "width=$it" }
        attrInt(attrHeight, attrs)?.let { parts += "height=$it" }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun imageSizeHint(image: Image): ImageSizeHint {
        val title = image.title ?: return ImageSizeHint(null, null)
        val width = titleWidth.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
        val height = titleHeight.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
        return ImageSizeHint(width, height)
    }

    /** HTML image dimensions are display pixels, not Minecraft scaled-GUI units. */
    private fun imagePixelsToGuiUnits(pixels: Int): Int {
        val mc = Minecraft.getMinecraft()
        val scale = ScaledResolution(mc, mc.displayWidth, mc.displayHeight).scaleFactor.coerceAtLeast(1)
        return ((pixels + scale - 1) / scale).coerceAtLeast(1)
    }

    private fun escapeLabel(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("[", "\\[")
            .replace("]", "\\]")
    }

    private fun escapeDestination(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("<", "%3C")
            .replace(">", "%3E")
            .replace(" ", "%20")
            .replace("(", "%28")
            .replace(")", "%29")
    }

    private fun escapeTitle(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
    }

    private fun collectInline(node: Node): String = buildString {
        node.accept(object : AbstractVisitor() {
            override fun visit(text: Text) { append(text.literal) }
            override fun visit(code: Code) { append(code.literal) }
            override fun visit(softLineBreak: SoftLineBreak) { append(' ') }
            override fun visit(hardLineBreak: HardLineBreak) { append(' ') }
        })
    }
}
