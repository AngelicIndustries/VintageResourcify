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
import com.cleanroommc.modularui.widget.Widget
import com.cleanroommc.modularui.widget.WidgetTree
import industries.angelic.vintageresourcify.VintageResourcify
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.ScaledResolution
import java.net.URL

/**
 * Block-level markdown image. Async-fetches the URL through [NetworkUtil] on
 * the first call to [draw], uploads a widget-owned texture,
 * and renders it scaled to the widget's width.
 *
 * Sized lazily: when the image arrives, we resize ourselves to a height that
 * preserves aspect ratio against the column width. Until then we hold a 32px
 * placeholder so the surrounding ListWidget reserves space.
 */
class MarkdownImage(
    private val url: URL,
    maxWidth: Int,
    private val linkUrl: String? = null,
    private val requestedWidth: Int? = null,
    private val requestedHeight: Int? = null,
    private val alt: String = "",
    private val color: Int = 0xffffff,
) : Widget<MarkdownImage>(), Interactable {

    private val maxWidth = maxWidth.coerceAtLeast(1)
    private val image = RemoteImage(this, ImageSize.MARKDOWN)
    private var drawWidth = 0

    init {
        val fixedWidth = requestedWidth?.coerceIn(1, this.maxWidth)
        if (fixedWidth != null) {
            width(fixedWidth)
        } else {
            widthRel(1f)
        }
        if (linkUrl != null) {
            tooltip().addLine(linkUrl)
        }
    }

    override fun onMousePressed(mouseButton: Int): Interactable.Result {
        // Only ACCEPT so onMouseTapped fires on release - opening the
        // confirm dialog inside onMousePressed leaves MUI2's mouse state
        // half-pressed and ends up replaying the click on the next
        // released-anywhere event (which fires when the user dismisses the
        // confirm and then presses Escape, etc.).
        return if (linkUrl != null && mouseButton == 0) Interactable.Result.ACCEPT else Interactable.Result.IGNORE
    }

    override fun onMouseTapped(mouseButton: Int): Interactable.Result {
        if (mouseButton != 0 || linkUrl == null) return Interactable.Result.IGNORE
        val current = Minecraft.getMinecraft().currentScreen
        VintageResourcify.LOG.info(
            "MarkdownImage.onMouseTapped button={} url={} currentScreen={}",
            mouseButton, linkUrl, current?.javaClass?.simpleName,
        )
        UrlOpener.openLinkPrompted(linkUrl, current)
        return Interactable.Result.SUCCESS
    }

    override fun getDefaultHeight(): Int {
        if (image.failed) return 12
        if (image.width > 0) {
            val mc = Minecraft.getMinecraft()
            val scale = ScaledResolution(mc, mc.displayWidth, mc.displayHeight).scaleFactor.coerceAtLeast(1)
            val natural = (image.width + scale - 1) / scale
            drawWidth = (requestedWidth ?: natural).coerceIn(1, maxWidth)
        }
        // A broken height hint or a 1px wide spacer should never yield a
        // millions-of-pixels-high scroll region.
        val height = requestedHeight?.takeIf { it > 0 }
        val width = requestedWidth?.takeIf { it > 0 }
        return when {
            height != null && width != null -> (height.toLong() * minOf(width, maxWidth) / width).toInt()
            height != null -> height
            image.width > 0 -> (image.height.toLong() * drawWidth / image.width).coerceAtMost(4096).toInt()
            else -> 32
        }.coerceIn(8, 4096)
    }

    private fun resizeImage() {
        // Update the list's culling bounds as soon as the placeholder height
        // changes. Fixed-size badges need no full panel layout.
        if (defaultHeight != area.height && panel.isValid) {
            WidgetTree.resizeInternal(panel.resizer(), false)
        }
    }

    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        image.request(url, ::resizeImage)
        if (image.failed) {
            val font = Minecraft.getMinecraft().fontRenderer
            font.drawString(font.trimStringToWidth(alt, area.width), 0, 0, color)
            return
        }
        image.draw(0, 0, drawWidth, area.height)
    }

    override fun dispose() {
        image.clear()
        super.dispose()
    }
}
