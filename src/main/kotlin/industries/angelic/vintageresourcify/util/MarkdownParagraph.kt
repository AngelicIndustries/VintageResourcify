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

import com.cleanroommc.modularui.api.widget.Interactable
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext
import com.cleanroommc.modularui.theme.WidgetThemeEntry
import com.cleanroommc.modularui.widget.ParentWidget
import com.cleanroommc.modularui.widget.Widget
import industries.angelic.vintageresourcify.VintageResourcify
import net.minecraft.client.Minecraft

/**
 * Paragraph with inline links. Plain text segments are drawn directly by this
 * parent. Each link gets its own child [LinkSpan] widget sized to the segment
 * rect, so hover/click/tooltip all use MUI2's normal widget machinery and
 * we don't need any manual coordinate math.
 */
class MarkdownParagraph(
    runs: List<Run>,
    private val maxWidth: Int,
    private val theme: MarkdownTheme,
    private val preserveIndent: Boolean = false,
) : ParentWidget<MarkdownParagraph>() {

    /** Inline run produced by [MarkdownRenderer]. [styles] is a leading run of `§x` codes. */
    data class Run(val text: String, val styles: String, val linkUrl: String?)

    private data class Segment(
        val text: String,
        val color: Int,
        val x: Int,
        val y: Int,
        val w: Int,
        val linkUrl: String?,
    )

    private val textSegments: List<Segment>
    private val totalHeight: Int

    init {
        widthRel(1f)
        val (segs, h) = layout(runs)
        totalHeight = h
        textSegments = segs.filter { it.linkUrl == null }
        // Include the spaces between words in a single line's hover/click target.
        var i = 0
        while (i < segs.size) {
            val first = segs[i++]
            val url = first.linkUrl ?: continue
            val start = i - 1
            while (i < segs.size && segs[i].y == first.y && segs[i].linkUrl == url) i++
            val last = segs[i - 1]
            child(LinkSpan(segs.subList(start, i), url).left(first.x).top(first.y)
                .size(last.x + last.w - first.x, lineHeight()))
        }
    }

    override fun getDefaultHeight(): Int = totalHeight

    private fun lineHeight(): Int = (Minecraft.getMinecraft().fontRenderer?.FONT_HEIGHT ?: 9) + 1

    private fun layout(runs: List<Run>): Pair<List<Segment>, Int> {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return emptyList<Segment>() to 12
        val lineHeight = fr.FONT_HEIGHT + 1
        val out = mutableListOf<Segment>()
        var x = 0
        var y = 0

        fun newline() {
            x = 0
            y += lineHeight
        }

        for (run in runs) {
            if (run.text == "\n") {
                newline()
                continue
            }
            val color = if (run.linkUrl == null) theme.text else theme.link
            val spaceWidth = fr.getStringWidth(renderText(run.styles, " "))
            var start = 0
            while (start < run.text.length) {
                if (run.text[start] == ' ') {
                    if (x > 0 || preserveIndent) x += spaceWidth
                    start++
                    continue
                }
                val end = run.text.indexOf(' ', start).let { if (it == -1) run.text.length else it }
                val word = run.text.substring(start, end)
                val rendered = renderText(run.styles, word)
                val w = fr.getStringWidth(rendered)
                if (x > 0 && x + w > maxWidth) newline()
                if (w <= maxWidth) {
                    out += Segment(rendered, color, x, y, w, run.linkUrl)
                    x += w
                } else {
                    wrapWord(word, maxWidth, { fr.getStringWidth(renderText(run.styles, it)) }) { chunk ->
                        if (x > 0) newline()
                        val text = renderText(run.styles, chunk)
                        val width = fr.getStringWidth(text)
                        out += Segment(text, color, x, y, width, run.linkUrl)
                        x += width
                    }
                }
                start = end
            }
        }
        return out to (y + lineHeight)
    }

    private fun renderText(styles: String, text: String): String = "§r$styles$text§r"

    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        // One fenced block may span thousands of lines. Skip off-screen text
        // before submitting any glyphs, including when deeply scrolled.
        val top = context.unTransformY(0f, 0f) - lineHeight()
        val bottom = context.unTransformY(0f, context.screenArea.height.toFloat())
        var lo = 0
        var hi = textSegments.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (textSegments[mid].y < top) lo = mid + 1 else hi = mid
        }
        for (i in lo until textSegments.size) {
            val s = textSegments[i]
            if (s.y > bottom) break
            fr.drawString(s.text, s.x, s.y, 0xFF shl 24 or (s.color and 0xFFFFFF), false)
        }
    }

    /** A single clickable link span. Draws its own text; hover/click/tooltip via MUI2. */
    private class LinkSpan(
        private val segments: List<Segment>,
        private val linkUrl: String,
    ) : Widget<LinkSpan>(), Interactable {

        init {
            tooltip().addLine(if (linkUrl.length > 180) linkUrl.take(179) + "…" else linkUrl)
        }

        override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
            val fr = Minecraft.getMinecraft().fontRenderer ?: return
            for (s in segments) {
                fr.drawString(s.text, s.x - segments.first().x, 0, 0xFF shl 24 or (s.color and 0xFFFFFF), false)
            }
        }

        override fun onMousePressed(mouseButton: Int): Interactable.Result =
            if (mouseButton == 0) Interactable.Result.ACCEPT else Interactable.Result.IGNORE

        override fun onMouseTapped(mouseButton: Int): Interactable.Result {
            if (mouseButton != 0) return Interactable.Result.IGNORE
            VintageResourcify.LOG.info("MarkdownParagraph link click: {}", linkUrl)
            UrlOpener.openLinkPrompted(linkUrl, Minecraft.getMinecraft().currentScreen)
            return Interactable.Result.SUCCESS
        }
    }
}

/** Probe from the current offset so a long URL never copies or measures its entire remaining tail per line. */
internal fun wrapWord(word: String, width: Int, measure: (String) -> Int, emit: (String) -> Unit) {
    var start = 0
    while (start < word.length) {
        var fit = start + 1
        var high = start + 2
        while (high <= word.length && measure(word.substring(start, high)) <= width) {
            fit = high
            high += high - start
        }
        high = minOf(high - 1, word.length)
        while (fit < high) {
            val mid = (fit + high + 1) / 2
            if (measure(word.substring(start, mid)) <= width) fit = mid else high = mid - 1
        }
        if (fit < word.length && word[fit].isLowSurrogate() && word[fit - 1].isHighSurrogate()) {
            fit += if (fit == start + 1) 1 else -1
        }
        emit(word.substring(start, fit))
        start = fit
    }
}
