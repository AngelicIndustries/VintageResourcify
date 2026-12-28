package industries.angelic.vintageresourcify.gui

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.widgets.TextWidget
import net.minecraft.client.Minecraft
import net.minecraft.util.EnumChatFormatting

/** Fit the text after layout, when the list scrollbar and widget padding are known. */
internal class SingleLineText(text: String, bold: Boolean = false) : TextWidget<SingleLineText>(IKey.str(text)) {
    private val prefix = if (bold) EnumChatFormatting.BOLD.toString() else ""
    private val line = prefix + text.replace('\n', ' ').replace('\r', ' ')
    private var displayed = line

    override fun postResize() {
        super.postResize()
        val font = Minecraft.getMinecraft().fontRenderer
        val width = (area.paddedWidth() / scale).toInt()
        val ellipsis = font.getStringWidth(prefix + "...")
        displayed = when {
            font.getStringWidth(line) <= width -> line
            width < ellipsis -> ""
            else -> font.trimStringToWidth(line, width - ellipsis).trimEnd() + "..."
        }
    }

    override fun checkString(): String = displayed
}
