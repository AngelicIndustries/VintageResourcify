package industries.angelic.vintageresourcify.gui.pack

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.factory.ClientGUI
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.widgets.ButtonWidget
import com.cleanroommc.modularui.widgets.TextWidget
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.gui.PopupPanel
import industries.angelic.vintageresourcify.gui.ResourcifyScreen
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.gui.sodiumButton
import industries.angelic.vintageresourcify.gui.sodiumSurface
import industries.angelic.vintageresourcify.util.LocalIndex
import industries.angelic.vintageresourcify.util.PackHostCompat
import industries.angelic.vintageresourcify.util.ResourcifySounds
import industries.angelic.vintageresourcify.util.localize
import net.minecraft.client.Minecraft
import net.minecraft.client.audio.ISound
import net.minecraft.util.EnumChatFormatting
import net.minecraft.util.ResourceLocation
import java.io.File

/** A child dialog in Manage, or the same panel in its own screen for vanilla pack lists. */
internal class DeletePackPrompt(parent: ModularPanel? = null) {
    private class Action : ButtonWidget<Action>()
    private val popup = parent?.let { PopupPanel(it, "resourcify-delete") }
    private val panel = popup ?: object : ModularPanel("resourcify-delete") {
        override fun isDraggable() = false
        override fun shouldAnimate() = false
        override fun closeOnOutOfBoundsClick() = true
    }
    private var file: File? = null
    private var displayName = ""
    private var warningText = ""
    private var confirm: (() -> Unit)? = null
    private var warning: ISound? = null

    init {
        val style = ResourcifyStyle.palette
        val filename = TextWidget(IKey.dynamic {
            val name = displayName
            val font = Minecraft.getMinecraft().fontRenderer
            if (font.getStringWidth(name) <= 270) name
            else font.trimStringToWidth(name, 128) + "..." + font.trimStringToWidth(name, 128, true)
        }).left(10).right(10).top(27).height(12).color(style.textPrimary)
        filename.tooltip().addLine(IKey.dynamic { file?.absolutePath.orEmpty() })
        panel.size(294, 102).sodiumSurface(style.panelRaised)
            .onCloseAction {
                stopWarning()
                file = null
                confirm = null
            }
            .child(TextWidget(IKey.str(localize("resourcify.pack.delete_title")).style(EnumChatFormatting.BOLD))
                .left(10).right(10).top(9).height(12).color(style.textPrimary))
            .child(filename)
            .child(TextWidget(IKey.dynamic { warningText })
                .left(10).right(10).top(43).height(22).color(style.textSecondary))
            .child(Action().left(10).bottom(10).size(78, 18).sodiumButton(style)
                .overlay(IKey.str(localize("gui.cancel")))
                .onMousePressed { mouse ->
                    if (mouse == 0) panel.closeIfOpen()
                    mouse == 0
                })
            .child(Action().right(10).bottom(10).size(78, 18).sodiumButton(style)
                .overlay(IKey.str(localize("resourcify.pack.delete")).style(EnumChatFormatting.BOLD))
                .playClickSound(false)
                .onMousePressed { mouse ->
                    if (mouse == 0) confirm?.invoke()
                    mouse == 0
                })
    }

    private fun stopWarning() {
        warning?.let { Minecraft.getMinecraft().soundHandler.stopSound(it) }
        warning = null
    }

    fun show(
        folder: File,
        target: File,
        shader: Boolean,
        entry: LocalIndex.Entry? = LocalIndex.forFolder(folder).lookupByFileName(target),
        onResult: (Boolean) -> Unit,
    ) {
        if (panel.isOpen) return
        val directory = target.isDirectory
        if (!PackOverlayRenderer.canDeletePack(folder, target) || (popup != null && directory)) {
            onResult(false)
            return
        }
        warningText = localize(if (directory) "resourcify.pack.delete_folder_warning" else "resourcify.pack.delete_warning")
        val modified = target.lastModified()
        val size = target.length()
        file = target
        displayName = if (shader) "${target.parentFile.name}/${target.name}" else PackHostCompat.stableName(target)
        confirm = {
            confirm = null
            stopWarning()
            // A standalone screen is replaced by the refreshed pack list after deletion.
            popup?.dismiss()
            if (target.isDirectory != directory || target.lastModified() != modified || target.length() != size ||
                LocalIndex.forFolder(folder).lookupByFileName(target) != entry) {
                onResult(false)
            } else {
                PackOverlayRenderer.deleteConfirmed(folder, target, shader, onResult)
            }
        }
        if (popup != null) popup.show()
        else ClientGUI.open(ResourcifyScreen { panel }.openParentOnClose(true))
        warning = ResourcifySounds.playTracked(ResourceLocation(VintageResourcify.MODID, "delete_warning"))
    }
}
