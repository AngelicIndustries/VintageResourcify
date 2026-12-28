package industries.angelic.vintageresourcify.gui

import com.cleanroommc.modularui.api.drawable.IDrawable
import com.cleanroommc.modularui.api.layout.IViewport
import com.cleanroommc.modularui.api.layout.IViewportStack
import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.utils.HoveredWidgetList
import com.cleanroommc.modularui.drawable.Rectangle
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.screen.ModularScreen
import com.cleanroommc.modularui.screen.RichTooltipEvent
import com.cleanroommc.modularui.screen.viewport.GuiContext
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext
import com.cleanroommc.modularui.theme.WidgetTheme
import com.cleanroommc.modularui.utils.Alignment
import com.cleanroommc.modularui.widget.scroll.VerticalScrollData
import com.cleanroommc.modularui.widget.Widget
import com.cleanroommc.modularui.widgets.ButtonWidget
import com.cleanroommc.modularui.widgets.ListWidget
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import industries.angelic.angellib.gui.sodiumgui.SodiumGuiTheme
import industries.angelic.vintageresourcify.VintageResourcify
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import org.lwjgl.input.Keyboard
import java.util.function.Function

/** Shared colors and control states for the native pack screens and ModularUI. */
object ResourcifyStyle {
    const val SODIUM_SCROLLBAR_WIDTH = 7
    const val SODIUM_SCROLLBAR_TRACK = 0xFF101010.toInt()
    const val SODIUM_SCROLLBAR_THUMB = 0xFFACACAC.toInt()

    class Palette {
        val accent get() = SodiumGuiTheme.getDefault().accentColor
        val textPrimary = 0xFFFFFFFF.toInt()
        val textSecondary = 0xFFD0D0D0.toInt()
        val textSecondaryHover = 0xFFFFFFFF.toInt()
        val screenScrim = 0x90090909.toInt()
        val panel = 0xE5111111.toInt()
        val panelRaised = 0xFF181818.toInt()
        val panelInset = 0xFF0C0C0C.toInt()
        val lightPaper = 0xFFFAFBFC.toInt()
        val popup = 0xFF868686.toInt()
        val field = 0xFF151515.toInt()
        val buttonEdge = 0xFF888888.toInt()
        val buttonIdle = 0xFF3D3D3D.toInt()
        val buttonHover = 0xFF585858.toInt()
        val buttonDisabled = 0xFF272727.toInt()
        val rowIdle = 0xFC202020.toInt()
        val rowHover = 0xFF363636.toInt()
        val rowSelected = 0xFF333333.toInt()
        val rowDisabled = 0xFF161616.toInt()
        val overlayScrim = 0x80090909.toInt()
        val overlayScrimStrong = 0xDA090909.toInt()
        val progressBackground = 0xFF0E0E0E.toInt()
        val progressTrack = 0xFF404040.toInt()
        val progressFill get() = accent
    }

    val palette = Palette()

    fun rect(color: Int): IDrawable = Rectangle().color(color)

    fun drawControl(palette: Palette, x: Int, y: Int, w: Int, h: Int, hover: Boolean,
                    selected: Boolean = false, enabled: Boolean = true, idle: Int = palette.buttonIdle) {
        val fill = when {
            !enabled -> palette.buttonDisabled
            hover -> palette.buttonHover
            selected -> palette.rowSelected
            else -> idle
        }
        Gui.drawRect(x, y, x + w, y + h, fill)
        val outlined = hover || idle == palette.buttonIdle
        if (enabled && outlined) {
            val edge = if (hover) palette.accent else palette.buttonEdge
            Gui.drawRect(x, y, x + w, y + 1, edge)
            Gui.drawRect(x, y + 1, x + 1, y + h, edge)
            Gui.drawRect(x + w - 1, y + 1, x + w, y + h, edge)
            Gui.drawRect(x, y + h - 1, x + w, y + h, edge)
        }
        if (enabled && selected) Gui.drawRect(x, y + h - 2, x + w, y + h, palette.accent)
    }

    fun control(palette: Palette, hover: Boolean, selected: () -> Boolean = { false },
                idle: Int = palette.buttonIdle): IDrawable = object : IDrawable {
        override fun draw(context: GuiContext, x: Int, y: Int, width: Int, height: Int, widgetTheme: WidgetTheme) {
            drawControl(palette, x, y, width, height, hover, selected(), idle = idle)
        }
    }

    fun dynamicRect(color: () -> Int): IDrawable = object : IDrawable {
        override fun draw(context: GuiContext, x: Int, y: Int, width: Int, height: Int, widgetTheme: WidgetTheme) {
            Gui.drawRect(x, y, x + width, y + height, color())
        }
    }
}

object ResourcifyTooltipStyle {
    private const val TOOLTIP_BACKGROUND = -0x1000000

    @SubscribeEvent
    fun onTooltipColor(event: RichTooltipEvent.Color) {
        if (ModularScreen.getCurrent() !is ResourcifyScreen) return
        event.background = TOOLTIP_BACKGROUND
        event.borderStart = TOOLTIP_BACKGROUND
        event.borderEnd = TOOLTIP_BACKGROUND
    }
}

open class ResourcifyScreen(
    mainPanelCreator: Function<ModularGuiContext, ModularPanel>,
) : ModularScreen(VintageResourcify.MODID, mainPanelCreator) {
    override fun onUpdate() {
        super.onUpdate()
        if (Minecraft.getMinecraft().theWorld == null) {
            VanillaPanoramaBackdrop.update()
        }
    }

    internal var resizeContent: ((Int, Int) -> Unit)? = null

    override fun onResize(width: Int, height: Int) {
        resizeContent?.invoke(width, height)
        super.onResize(width, height)
    }

    internal var forward: (() -> Unit)? = null

    override fun onMousePressed(mouseButton: Int): Boolean = when (mouseButton) {
        3 -> onKeyPressed('\u0000', Keyboard.KEY_ESCAPE)
        4 -> {
            if (panelManager.isMainPanel(panelManager.topMostPanel)) forward?.invoke()
            true
        }
        else -> super.onMousePressed(mouseButton)
    }

    override fun onKeyPressed(typedChar: Char, keyCode: Int): Boolean {
        if (keyCode != Keyboard.KEY_ESCAPE) {
            return super.onKeyPressed(typedChar, keyCode)
        }

        val popup = panelManager.topMostPanel as? PopupPanel
        if (popup != null) {
            popup.dismiss()
            return true
        }
        if (getContext().isFocused) {
            getContext().removeFocus()
            return true
        }
        if (super.onKeyPressed(typedChar, keyCode)) {
            return true
        }

        closeLikeEscape("escape:$name")
        return true
    }

    override fun drawScreen() {
        if (Minecraft.getMinecraft().theWorld == null) {
            VanillaPanoramaBackdrop.draw(getContext().partialTicks)
        } else {
            getScreenWrapper().getGuiScreen().drawDefaultBackground()
        }
        super.drawScreen()
    }
}

fun <W : Widget<W>> W.sodiumTransparent(): W {
    return disableThemeBackground(true)
        .disableHoverThemeBackground(true)
}

fun <W : Widget<W>> W.sodiumSurface(color: Int): W {
    return background(ResourcifyStyle.rect(color))
        .disableHoverThemeBackground(true)
}

internal class SodiumList : ListWidget<IWidget, SodiumList>() {
    init {
        scrollDirection(
            VerticalScrollData(false, ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH)
                .apply { texture(ResourcifyStyle.rect(ResourcifyStyle.SODIUM_SCROLLBAR_THUMB)) }
        )
        crossAxisAlignment(Alignment.CrossAxis.START)
        scrollArea.scrollBarBackgroundColor = ResourcifyStyle.SODIUM_SCROLLBAR_TRACK
        showScrollShadows(false)
    }

    override fun getWidgetsAt(stack: IViewportStack, widgets: HoveredWidgetList, x: Int, y: Int) {
        if (widgets.peek() !== this || !hasChildren()) return
        // ModularUI 2.4.x passes screen coordinates to the scrollbar's local hit test.
        // This incorrectly masks a strip of children at screen x = list width - 7.
        val localX = stack.unTransformX(x.toFloat(), y.toFloat())
        val localY = stack.unTransformY(x.toFloat(), y.toFloat()) - scrollY
        if (scrollArea.scrollY?.isInsideScrollbarArea(scrollArea, localX, localY) != true) {
            IViewport.getChildrenAt(this, stack, widgets, x, y)
        }
    }

    private var relativeScroll: Double? = null
    private var pendingScroll: Int? = null

    fun scrollAfterResize(position: Int) {
        pendingScroll = position
        if (isValid) scheduleResize()
    }

    fun rememberScroll() {
        val data = scrollArea.scrollY ?: return
        val range = data.scrollSize - data.getFullVisibleSize(scrollArea)
        if (range > 0) relativeScroll = data.scroll.toDouble() / range
    }

    override fun postResize() {
        super.postResize()
        pendingScroll?.let {
            pendingScroll = null
            scrollArea.scrollY?.scrollTo(scrollArea, it)
        }
        val fraction = relativeScroll ?: return
        relativeScroll = null
        val data = scrollArea.scrollY ?: return
        val range = data.scrollSize - data.getFullVisibleSize(scrollArea)
        if (range > 0) data.scrollTo(scrollArea, Math.round(range * fraction).toInt())
    }
}

fun <W : ButtonWidget<W>> W.sodiumButton(palette: ResourcifyStyle.Palette, selected: () -> Boolean = { false }): W {
    return background(ResourcifyStyle.control(palette, false, selected))
        .hoverBackground(ResourcifyStyle.control(palette, true, selected))
}

fun <W : ButtonWidget<W>> W.sodiumTab(palette: ResourcifyStyle.Palette, selected: () -> Boolean): W {
    return background(ResourcifyStyle.control(palette, false, selected, palette.panelInset))
        .hoverBackground(ResourcifyStyle.control(palette, true, selected))
}

fun <W : ButtonWidget<W>> W.sodiumIconButton(palette: ResourcifyStyle.Palette): W {
    return disableThemeBackground(true).hoverBackground(ResourcifyStyle.control(palette, true))
}

fun <W : ButtonWidget<W>> W.sodiumSelectorItem(palette: ResourcifyStyle.Palette, selected: () -> Boolean): W {
    return background(ResourcifyStyle.control(palette, false, selected, palette.panelRaised))
        .hoverBackground(ResourcifyStyle.control(palette, true, selected))
}

fun <W : TextFieldWidget> W.sodiumTextField(palette: ResourcifyStyle.Palette): W {
    background(ResourcifyStyle.control(palette, false, { isFocused }, palette.field))
    hoverBackground(ResourcifyStyle.control(palette, true))
    setTextColor(palette.textPrimary)
    hintColor(palette.textSecondary)
    setMarkedColor(palette.accent)
    return this
}
