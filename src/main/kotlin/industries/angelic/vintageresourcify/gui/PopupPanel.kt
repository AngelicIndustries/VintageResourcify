package industries.angelic.vintageresourcify.gui

import com.cleanroommc.modularui.api.IPanelHandler
import com.cleanroommc.modularui.api.UpOrDown
import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.widget.scroll.ScrollArea
import com.cleanroommc.modularui.widgets.ButtonWidget
import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.util.localize
import net.minecraft.client.Minecraft
import org.lwjgl.input.Keyboard

/** MUI owns focus, hit testing, clipping and the single dim layer behind each dialog. */
internal class PopupPanel(
    parent: ModularPanel,
    name: String,
    private val canDismiss: () -> Boolean = { true },
) : ModularPanel(name) {
    private val handler = IPanelHandler.simple(parent, { _, _ -> this }, true)
    var wheelAction: ((Int) -> Unit)? = null
    var scrollArea: ScrollArea? = null
    var rowHeight = 9

    // PanelManager also asks this outside the dialog. Stop the hover search here
    // so tooltips from the dimmed page cannot draw over a modal.
    override fun isAnyHovered() = true

    override fun disablePanelsBelow() = true
    override fun isDraggable() = false
    override fun shouldAnimate() = false
    override fun closeOnOutOfBoundsClick() = canDismiss()

    fun show() {
        if (isOpen) return
        handler.openPanel()
        context.removeFocus()
    }

    fun dismiss() {
        if (canDismiss()) closeIfOpen()
    }

    override fun onMouseScroll(direction: UpOrDown, amount: Int): Boolean {
        val step = -direction.modifier
        val area = scrollArea
        if (area != null) area.scrollY?.scrollBy(area, step * rowHeight * 3)
        else wheelAction?.invoke(step)
        return true
    }

    override fun onKeyPressed(typedChar: Char, keyCode: Int): Boolean {
        val area = scrollArea
        val scroll = area?.scrollY
        if (area != null && scroll != null) {
            when (keyCode) {
                Keyboard.KEY_UP -> scroll.scrollBy(area, -rowHeight)
                Keyboard.KEY_DOWN -> scroll.scrollBy(area, rowHeight)
                Keyboard.KEY_PRIOR -> scroll.scrollBy(area, -scroll.getVisibleSize(area))
                Keyboard.KEY_NEXT -> scroll.scrollBy(area, scroll.getVisibleSize(area))
                Keyboard.KEY_HOME -> scroll.scrollTo(area, 0)
                Keyboard.KEY_END -> scroll.scrollTo(area, scroll.scrollSize)
            }
        } else when (keyCode) {
            Keyboard.KEY_LEFT -> wheelAction?.invoke(-1)
            Keyboard.KEY_RIGHT -> wheelAction?.invoke(1)
        }
        return true
    }
}

internal class ChoiceButton : ButtonWidget<ChoiceButton>()

internal const val VERSION_SELECTOR_WIDTH = 82
internal const val SELECTOR_HEIGHT = 18
internal const val OPTION_HEIGHT = 16

/** Always leave room for the dropdown indicator, even with long provider labels. */
internal fun selectorText(text: String, width: Int): String {
    val font = Minecraft.getMinecraft().fontRenderer
    val suffix = "  v"
    val available = width - 8 - font.getStringWidth(suffix)
    val visible = if (font.getStringWidth(text) <= available) text
        else font.trimStringToWidth(text, (available - font.getStringWidth("...")).coerceAtLeast(0)) + "..."
    return visible + suffix
}

/** One anchored menu per screen, reused when asynchronous filters are rebuilt. */
internal class ChoiceMenu(parent: ModularPanel, private val style: ResourcifyStyle.Palette) {
    private val popup = PopupPanel(parent, "resourcify-choices")
    private val list = SodiumList().sodiumTransparent().left(2).right(2).top(2).bottom(2)

    private val row = OPTION_HEIGHT

    init {
        popup.scrollArea = list.scrollArea
        popup.rowHeight = row
        popup.background(ResourcifyStyle.rect(style.popup)).child(list)
    }

    fun dismiss() = popup.dismiss()

    fun versionSelector(versions: Map<String, String>, selected: () -> String?, choose: (String?) -> Unit): ChoiceButton {
        val options = versionOptions(versions.keys, Platform.getMcVersion())
        fun label(id: String?): String = if (id == null) localize("resourcify.project.any_version")
            else versions[id]?.takeIf { it.isNotBlank() } ?: id
        val button = ChoiceButton().widthRel(1f).height(SELECTOR_HEIGHT).sodiumButton(style)
        button.overlay(IKey.dynamic {
            selectorText(label(selected()), button.area.w())
        }).onMousePressed { mouse ->
            if (mouse == 0) show(button, options, selected(), ::label, choose)
            mouse == 0
        }
        button.tooltip().addLine(localize("resourcify.browse.minecraft_version"))
        button.tooltip().addLine(IKey.dynamic { label(selected()) })
        return button
    }

    fun <T> show(anchor: IWidget, options: List<T>, selected: T, label: (T) -> String, choose: (T) -> Unit) {
        if (options.isEmpty() || popup.isOpen) return
        val area = anchor.area
        val screen = anchor.screen.screenArea
        val below = screen.h() - area.y() - area.h() - 6
        val above = area.y() - 6
        val up = below < minOf(6, options.size) * row + 4 && above > below
        val rows = ((if (up) above else below) - 4).div(row).coerceIn(1, minOf(options.size, 12))
        val height = rows * row + 4
        // Keep compact selectors in the header. Expand the menu inward for
        // long snapshot names so that their distinguishing suffix stays visible.
        val font = Minecraft.getMinecraft().fontRenderer
        val labels = options.map(label)
        val padding = 12 + if (rows < options.size) ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH else 0
        val desired = labels.maxOf { font.getStringWidth(it) } + padding
        val width = maxOf(area.w(), minOf(desired, 164, screen.w() - 8))
        val x = if (area.x() + area.w() / 2 > screen.w() / 2) area.x() + area.w() - width else area.x()
        val y = if (up) area.y() - height - 2 else area.y() + area.h() + 2
        popup.pos(x.coerceIn(0, screen.w() - width), y).size(width, height)
        list.removeAll()
        val textWidth = width - padding
        for ((index, option) in options.withIndex()) {
            val text = labels[index]
            val short = if (font.getStringWidth(text) <= textWidth) text else
                font.trimStringToWidth(text, textWidth - font.getStringWidth("...")) + "..."
            val button = ChoiceButton().widthRel(1f).height(row)
                .sodiumSelectorItem(style) { option == selected }
                .overlay(IKey.str(short))
                .onMousePressed { mouse ->
                    if (mouse == 0) {
                        popup.dismiss()
                        choose(option)
                    }
                    mouse == 0
                }
            if (short != text) button.tooltip().addLine(text)
            list.child(button)
        }
        popup.show()
        list.scrollArea.scrollY?.scrollTo(list.scrollArea, (options.indexOf(selected) - rows / 2).coerceAtLeast(0) * row)
    }
}
