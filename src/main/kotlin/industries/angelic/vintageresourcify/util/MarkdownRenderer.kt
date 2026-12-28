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
import org.commonmark.node.Document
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

    private const val MAX_CHARS = 128 * 1024
    private const val MAX_DEPTH = 64
    private const val MAX_NODES = 16_384
    private val parser = Parser.builder().maxOpenBlockParsers(MAX_DEPTH).extensions(listOf(TablesExtension.create())).build()
    // GFM-style bare URL autolinking. CommonMark only links explicit
    // <url> / [text](url) forms, but Modrinth bodies routinely paste raw
    // URLs in paragraphs.
    private val BARE_URL = Regex("""\bhttps?://[^\s<>\[\]"']+""")
    private val titleWidth = Regex("""(?:^|\s)width=(\d+)(?:\s|$)""")
    private val titleHeight = Regex("""(?:^|\s)height=(\d+)(?:\s|$)""")

    internal fun parse(markdown: String): Node {
        val source = if (markdown.length > MAX_CHARS) markdown.take(MAX_CHARS) + "…" else markdown
        val cleaned = MarkdownHtml.convert(source)
        // GFM pads each short row to the header width. Check the potential
        // expansion before CommonMark allocates a large rectangular table.
        var widest = 0
        var rows = 0
        var headerLength = 0
        var delimiters = 0
        for (line in cleaned.lineSequence()) {
            // CommonMark recursively merges inline text before we see the AST.
            if (line.isBlank()) delimiters = 0
            delimiters += line.count { it == '*' || it == '_' || it == '[' }
            if (delimiters > 4096) return plainPreview(source)
            val pipes = line.count { it == '|' }
            if (pipes == 0) {
                widest = 0
                rows = 0
                continue
            }
            // Stacked tables repeat the header labels in every row.
            if (rows == 0) headerLength = line.length
            widest = maxOf(widest, pipes + 1)
            rows++
            if (widest * rows > MAX_NODES || headerLength.toLong() * rows > MAX_CHARS) return plainPreview(source)
        }

        val doc = try {
            parser.parse(cleaned)
        } catch (_: StackOverflowError) {
            // The available JVM stack varies across launchers.
            return plainPreview(source)
        }
        // Block limits don't cover inline emphasis/images. Walk iteratively
        // before using recursive visitors or creating one widget per node.
        var depth = 0
        var count = 0
        var images = 0
        var node = doc
        while (true) {
            count++
            if (node is Image) images++
            if (count > MAX_NODES || depth > MAX_DEPTH || images > 256) {
                return plainPreview(source)
            }
            if (node.firstChild != null) {
                node = node.firstChild
                depth++
            } else {
                while (node.next == null) {
                    node = node.parent ?: return doc
                    depth--
                }
                node = node.next
            }
        }
    }

    private fun plainPreview(source: String): Node = Document().apply {
        appendChild(FencedCodeBlock().apply {
            literal = if (source.length > 8192) source.take(8192) + "…" else source
        })
    }

    internal fun bareUrl(text: String): String {
        var unpaired = text.count { it == ')' } - text.count { it == '(' }
        var end = text.length
        while (end > 0) {
            when (text[end - 1]) {
                ')' -> if (unpaired-- <= 0) break
                in ".,;:!?" -> Unit
                else -> break
            }
            end--
        }
        return text.substring(0, end)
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
            if (padding.length < 3 || padding.any { it != '-' }) return null
        }
        return links
    }

    internal fun render(doc: Node, widthPx: Int): List<IWidget> {
        val theme = MarkdownThemes.named(Config.instance.markdownTheme)
        val out = mutableListOf<IWidget>()
        doc.accept(BlockEmitter(out, widthPx.coerceAtLeast(1), theme))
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
                val url = bareUrl(m.value)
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
                    is HtmlInline -> if (child.literal == "<br>") out += MarkdownParagraph.Run("\n", styles, linkUrl)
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
            var number = orderedList.markerStartNumber ?: 1
            var item = orderedList.firstChild
            while (item != null) {
                emitItem(item, "${number++}. ")
                item = item.next
            }
            spacer()
        }

        override fun visit(listItem: ListItem) = emitItem(listItem, "- ")

        private fun emitItem(listItem: Node, marker: String) {
            var child = listItem.firstChild
            while (child != null) {
                if (child is Paragraph) emitInline(child, prefix = if (child === listItem.firstChild) marker else "")
                else child.accept(this)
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
            emitLines(fencedCodeBlock.literal, theme.code)
            spacer()
        }

        override fun visit(indentedCodeBlock: IndentedCodeBlock) {
            emitLines(indentedCodeBlock.literal, theme.code)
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
            // FontRenderer.listFormattedStringToWidth recurses once per line.
            // Use the same iterative wrapping as prose, even for unbroken code.
            val lines = mutableListOf<MarkdownParagraph.Run>()
            for (line in text.removeSuffix("\n").lineSequence()) {
                if (lines.isNotEmpty()) lines += MarkdownParagraph.Run("\n", "", null)
                lines += MarkdownParagraph.Run(line, "", null)
            }
            out += MarkdownParagraph(lines, width, theme.copy(text = color), preserveIndent = true)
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
        return 1 + (pixels - 1) / scale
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
