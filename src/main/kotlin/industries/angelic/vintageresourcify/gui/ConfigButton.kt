package industries.angelic.vintageresourcify.gui

import com.cleanroommc.modularui.api.IMuiScreen
import com.cleanroommc.modularui.api.drawable.IDrawable
import com.cleanroommc.modularui.screen.viewport.GuiContext
import com.cleanroommc.modularui.theme.WidgetTheme
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.gui.config.ResourcifyConfigGui
import industries.angelic.vintageresourcify.util.ClientGuiTasks
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.util.ResourceLocation
import org.lwjgl.opengl.GL11

// Waystones-X's config button at the close button's size, just left of it.
const val CONFIG_BUTTON_SIZE = CLOSE_BUTTON_SIZE
const val CONFIG_BUTTON_TOP = CLOSE_BUTTON_TOP
const val CONFIG_BUTTON_RIGHT = CLOSE_BUTTON_RIGHT + CLOSE_BUTTON_SIZE + 4

class ConfigButtonDrawable(private val hovered: Boolean) : IDrawable {
    override fun draw(context: GuiContext, x: Int, y: Int, width: Int, height: Int, widgetTheme: WidgetTheme) {
        applyColor(widgetTheme.color)
        GL11.glEnable(GL11.GL_TEXTURE_2D)
        GL11.glEnable(GL11.GL_BLEND)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
        Minecraft.getMinecraft().textureManager.bindTexture(CONFIG_TEXTURE)
        GL11.glColor4f(1f, 1f, 1f, 1f)
        Gui.func_146110_a(
            x + (width - ICON_SIZE) / 2,
            y + (height - ICON_SIZE) / 2,
            if (hovered) ICON_SIZE.toFloat() else 0f,
            0f,
            ICON_SIZE,
            ICON_SIZE,
            TEXTURE_WIDTH.toFloat(),
            ICON_SIZE.toFloat(),
        )
    }

    companion object {
        private const val ICON_SIZE = CONFIG_BUTTON_SIZE
        private const val TEXTURE_WIDTH = 32
        // 32x16 spritesheet: left half unhovered, right half hovered.
        private val CONFIG_TEXTURE = ResourceLocation(VintageResourcify.MODID, "config.png")
    }
}

/**
 * Opens the Forge config screen over the current Resourcify screen, which it returns to when closed.
 * [onClosed] runs once that screen is back.
 */
fun openConfigScreen(onClosed: () -> Unit = {}) {
    val mc = Minecraft.getMinecraft()
    val returnTo = mc.currentScreen ?: return
    // Opening the config makes MUI2 record it as this screen's parent. Put the old parent back once the
    // config closes, as UrlOpener does, so closing this screen doesn't lead back into the config.
    val originalParent = (returnTo as? IMuiScreen)?.screen?.context?.parentScreen
    // Defer out of MUI2's mouse dispatch, as for the other screen switches.
    ClientGuiTasks.runNextClientTick {
        if (mc.currentScreen !== returnTo) return@runNextClientTick
        mc.displayGuiScreen(object : ResourcifyConfigGui(returnTo) {
            override fun onGuiClosed() {
                super.onGuiClosed()
                ClientGuiTasks.runNextClientTick {
                    if (mc.currentScreen === returnTo) {
                        (returnTo as? IMuiScreen)?.screen?.context?.setParentScreen(originalParent)
                        onClosed()
                    }
                }
            }
        })
    }
}
