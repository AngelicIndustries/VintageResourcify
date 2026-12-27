package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.angellib.util.drop.DropListener
import industries.angelic.angellib.util.drop.GuiTransitionScheduler
import industries.angelic.angellib.util.drop.WindowDropTarget
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import java.io.File
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.gui.GuiScreenResourcePacks
import net.minecraft.client.resources.I18n

object PackDropHandler : DropListener {

    fun register() {
        GuiTransitionScheduler.register()
        WindowDropTarget.register()
        WindowDropTarget.addListener(this)
    }

    override fun onDragBegin() {
        if (PackScreensAddition.hasOpenPopup()) return
        val context = currentPackContext() ?: return
        PackDropOverlay.show(context.type, context.folder, context.screen)
    }

    override fun onDragPositionMainThread(sdlX: Float, sdlY: Float) {
        PackDropOverlay.updateDropPosition(sdlX, sdlY)
    }

    override fun onDragFile(filePath: String, sdlX: Float, sdlY: Float) {
        if (!PackDropOverlay.isOpen()) return
        PackDropOverlay.updateDropPosition(sdlX, sdlY)
        PackDropOverlay.setDroppedFile(filePath)
        VintageResourcify.LOG.info("[PackDropHandler] DROP_FILE x={} y={} file={}", sdlX, sdlY, filePath)
    }

    override fun onDragComplete(result: WindowDropTarget.DropResult) {
        if (PackDropOverlay.isOpen()) PackDropOverlay.complete()
    }

    private fun currentPackContext(): DropContext? {
        val mc = Minecraft.getMinecraft()
        val screen = mc.currentScreen ?: return null
        return when {
            screen is GuiScreenResourcePacks -> DropContext(
                screen,
                ProjectType.RESOURCE_PACK,
                mc.resourcePackRepository.dirResourcepacks,
            )
            ShaderGuiHelper.isShaderPackScreen(screen) -> DropContext(
                screen,
                ProjectType.IRIS_SHADER,
                ShaderGuiHelper.getShaderpacksFolder(screen),
            )
            else -> null
        }
    }

    private data class DropContext(
        val screen: GuiScreen,
        val type: ProjectType,
        val folder: File,
    )
}

// Draw over the host. Switching GuiScreens would discard unsaved choices on initGui.
internal object PackDropOverlay {

    private const val PANEL_WIDTH = 260
    private const val PANEL_HEIGHT = 96
    private const val PANEL_MARGIN = 10
    private const val PANEL_PADDING = 10
    private const val ZONE_HEIGHT = 44
    private const val OVERLAY_SCRIM = 0x66000000

    private var overlayOpen = false
    private val pendingFiles = mutableListOf<File>()
    private var sdlX = 0f
    private var sdlY = 0f

    private var activeType: ProjectType? = null
    private var activeFolder: File? = null
    private var parentScreen: GuiScreen? = null

    fun isOpen(): Boolean {
        if (overlayOpen && Minecraft.getMinecraft().currentScreen !== parentScreen) dismiss()
        return overlayOpen
    }

    fun show(type: ProjectType, folder: File, parent: GuiScreen) {
        if (overlayOpen) return
        pendingFiles.clear()
        activeType = type
        activeFolder = folder
        parentScreen = parent
        overlayOpen = true
    }

    fun dismiss() {
        overlayOpen = false
        pendingFiles.clear()
        activeType = null
        activeFolder = null
        parentScreen = null
    }

    fun updateDropPosition(x: Float, y: Float) {
        sdlX = x
        sdlY = y
    }

    fun setDroppedFile(path: String) {
        pendingFiles.add(File(path))
    }

    fun complete() {
        val screen = parentScreen ?: return
        val accepted = isDropInside(screen)
        val files = pendingFiles.toList()
        val type = activeType
        val folder = activeFolder

        dismiss()

        if (files.isEmpty() || type == null || folder == null) return
        if (!accepted) {
            VintageResourcify.LOG.info("[PackDropOverlay] Dropped outside zone, ignoring")
            return
        }

        GuiTransitionScheduler.nextTick {
            PackScreensAddition.importPackFiles(type, folder, files)
        }
    }

    private fun isShader(type: ProjectType): Boolean {
        return type == ProjectType.IRIS_SHADER || type == ProjectType.OPTIFINE_SHADER
    }

    private fun title(type: ProjectType): String {
        return if (isShader(type)) {
            I18n.format("resourcify.drop.shader.title")
        } else {
            I18n.format("resourcify.drop.resource.title")
        }
    }

    private fun panelBounds(width: Int, height: Int): Bounds {
        val panelW = PANEL_WIDTH.coerceAtMost((width - PANEL_MARGIN * 2).coerceAtLeast(120))
        val panelH = PANEL_HEIGHT.coerceAtMost((height - PANEL_MARGIN * 2).coerceAtLeast(72))
        return Bounds((width - panelW) / 2, (height - panelH) / 2, panelW, panelH)
    }

    private fun zoneBounds(width: Int, height: Int): Bounds {
        val panel = panelBounds(width, height)
        val zoneW = (panel.width - PANEL_PADDING * 2).coerceAtLeast(60)
        val zoneH = ZONE_HEIGHT.coerceAtMost((panel.height - 42).coerceAtLeast(24))
        return Bounds(panel.x + PANEL_PADDING, panel.y + panel.height - PANEL_PADDING - zoneH, zoneW, zoneH)
    }

    private fun isInside(bounds: Bounds, guiX: Float, guiY: Float): Boolean {
        return guiX >= bounds.x && guiX < bounds.x + bounds.width && guiY >= bounds.y && guiY < bounds.y + bounds.height
    }

    private data class Bounds(val x: Int, val y: Int, val width: Int, val height: Int)

    private fun isDropInside(screen: GuiScreen): Boolean {
        val gui = WindowDropTarget.sdlToGuiCoords(sdlX, sdlY)
        return isInside(zoneBounds(screen.width, screen.height), gui[0], gui[1])
    }

    fun draw(screen: GuiScreen) {
        val type = activeType ?: return
        val width = screen.width
        val height = screen.height
        val font = Minecraft.getMinecraft().fontRenderer
        val hovered = isDropInside(screen)
        val style = ResourcifyStyle.palette("default")
        Gui.drawRect(0, 0, width, height, OVERLAY_SCRIM)
        val panel = panelBounds(width, height)
        Gui.drawRect(panel.x, panel.y, panel.x + panel.width, panel.y + panel.height, style.panel)
        font.drawString(title(type), panel.x + PANEL_PADDING, panel.y + 8, style.textPrimary, false)
        val bounds = zoneBounds(width, height)
        Gui.drawRect(
            bounds.x,
            bounds.y,
            bounds.x + bounds.width,
            bounds.y + bounds.height,
            if (hovered) style.buttonHover else style.panelInset,
        )
        if (hovered) {
            Gui.drawRect(bounds.x, bounds.y + bounds.height - 1, bounds.x + bounds.width, bounds.y + bounds.height, style.accent)
        }
        screen.drawCenteredString(
            font,
            I18n.format("resourcify.drop.subtitle"),
            width / 2,
            bounds.y + (bounds.height - font.FONT_HEIGHT) / 2,
            if (hovered) style.textPrimary else style.textSecondary,
        )
    }
}
