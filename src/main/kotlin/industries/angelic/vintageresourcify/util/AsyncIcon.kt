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

import com.cleanroommc.modularui.screen.viewport.ModularGuiContext
import com.cleanroommc.modularui.theme.WidgetThemeEntry
import com.cleanroommc.modularui.widget.Widget
import java.net.URL

/**
 * Fixed-size square icon for project thumbnails in the browse list and
 * project header. Async-fetches the URL and binds a texture on the
 * first draw; until ready, draws nothing (the surrounding row reserves its
 * space via the explicit .size() on this widget).
 */
class AsyncIcon(private val url: URL?, private val sizePx: Int) : Widget<AsyncIcon>() {

    private val image = RemoteImage(this, ImageSize.ICON)

    init {
        size(sizePx, sizePx)
    }

    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        image.request(url ?: return)
        image.draw(0, 0, sizePx, sizePx)
    }

    override fun canHover(): Boolean = false

    override fun dispose() {
        image.clear()
        super.dispose()
    }
}
