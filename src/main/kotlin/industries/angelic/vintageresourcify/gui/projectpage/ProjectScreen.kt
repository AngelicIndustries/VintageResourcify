/*
 * This file is part of Resourcify
 * Copyright (C) 2023-2024 DeDiamondPro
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

package industries.angelic.vintageresourcify.gui.projectpage

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.api.drawable.IDrawable
import com.cleanroommc.modularui.api.widget.Interactable
import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.drawable.GuiDraw
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.screen.viewport.GuiContext
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext
import com.cleanroommc.modularui.theme.WidgetTheme
import com.cleanroommc.modularui.theme.WidgetThemeEntry
import com.cleanroommc.modularui.widgets.ButtonWidget
import com.cleanroommc.modularui.widgets.ListWidget
import com.cleanroommc.modularui.widgets.TextWidget
import com.cleanroommc.modularui.widget.ParentWidget
import com.cleanroommc.modularui.widget.Widget
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.config.Config
import industries.angelic.vintageresourcify.gui.CloseButtonDrawable
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_RIGHT
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_SIZE
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_TOP
import industries.angelic.vintageresourcify.gui.SingleLineText
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.gui.ResourcifyScreen
import industries.angelic.vintageresourcify.gui.closeLikeEscape
import industries.angelic.vintageresourcify.gui.sodiumButton
import industries.angelic.vintageresourcify.gui.sodiumIconButton
import industries.angelic.vintageresourcify.gui.sodiumScrollbars
import industries.angelic.vintageresourcify.gui.sodiumSelectorItem
import industries.angelic.vintageresourcify.gui.sodiumSurface
import industries.angelic.vintageresourcify.gui.sodiumTransparent
import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.services.DistributionPolicy
import industries.angelic.vintageresourcify.services.IGalleryImage
import industries.angelic.vintageresourcify.services.IProject
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.util.AsyncIcon
import industries.angelic.vintageresourcify.util.formatCompact
import industries.angelic.vintageresourcify.util.DownloadManager
import industries.angelic.vintageresourcify.util.DownloadResolver
import industries.angelic.vintageresourcify.util.DownloadResult
import industries.angelic.vintageresourcify.util.InstalledPackLookup
import industries.angelic.vintageresourcify.util.LocalIndex
import industries.angelic.angellib.util.FileUtil
import industries.angelic.vintageresourcify.gui.pack.PackScreensAddition
import industries.angelic.vintageresourcify.util.PackReplacement
import industries.angelic.vintageresourcify.util.PackFiles
import industries.angelic.vintageresourcify.util.Utils
import industries.angelic.vintageresourcify.util.PackCompatibility
import industries.angelic.vintageresourcify.util.MarkdownRenderer
import industries.angelic.vintageresourcify.util.ResourcifySounds
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import industries.angelic.vintageresourcify.util.UrlOpener
import industries.angelic.vintageresourcify.util.getImageAsync
import industries.angelic.vintageresourcify.util.localize
import industries.angelic.vintageresourcify.util.toURL
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.gui.GuiScreenResourcePacks
import net.minecraft.client.gui.ScaledResolution
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.util.ResourceLocation
import net.minecraft.util.EnumChatFormatting
import org.lwjgl.input.Keyboard
import org.lwjgl.opengl.GL11
import java.awt.image.BufferedImage
import java.io.File
import java.net.URL
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicInteger

private fun compareVersionDesc(a: String, b: String): Int {
    val aParts = a.split(".", "-").mapNotNull { it.toIntOrNull() }
    val bParts = b.split(".", "-").mapNotNull { it.toIntOrNull() }
    val len = maxOf(aParts.size, bParts.size)
    for (i in 0 until len) {
        val av = aParts.getOrNull(i) ?: 0
        val bv = bParts.getOrNull(i) ?: 0
        if (av != bv) return bv - av
    }
    return b.compareTo(a)
}

private class SimpleButton : ButtonWidget<SimpleButton>()
private class SimpleList : ListWidget<IWidget, SimpleList>() {
    init {
        sodiumScrollbars()
    }
}
private class Container : ParentWidget<Container>()

private class CenteredTextureDrawable(
    private val texture: ResourceLocation,
    private val textureSize: Int,
    private val iconSize: Int,
    private val xOffset: Float = 0f,
    private val yOffset: Float = 0f,
    private val darkened: Boolean = false,
) : IDrawable {
    override fun draw(context: GuiContext, x: Int, y: Int, width: Int, height: Int, widgetTheme: WidgetTheme) {
        applyColor(widgetTheme.color)
        val shade = if (darkened) 0.55f else 1f
        GL11.glEnable(GL11.GL_TEXTURE_2D)
        GL11.glEnable(GL11.GL_BLEND)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
        Minecraft.getMinecraft().textureManager.bindTexture(texture)
        try {
            GL11.glColor4f(shade, shade, shade, 1f)
            Gui.func_152125_a(
                (x + (width - iconSize) / 2 + xOffset).toInt(),
                (y + (height - iconSize) / 2 + yOffset).toInt(),
                0f,
                0f,
                textureSize,
                textureSize,
                iconSize,
                iconSize,
                textureSize.toFloat(),
                textureSize.toFloat(),
            )
        } finally {
            GL11.glColor4f(1f, 1f, 1f, 1f)
        }
    }
}

private class ResourcePackArrowDrawable(private val direction: Direction, private val hovered: Boolean) : IDrawable {
    enum class Direction(val u: Float) {
        RIGHT(0f),
        LEFT(32f),
    }

    override fun draw(context: GuiContext, x: Int, y: Int, width: Int, height: Int, widgetTheme: WidgetTheme) {
        applyColor(widgetTheme.color)
        GL11.glEnable(GL11.GL_TEXTURE_2D)
        GL11.glEnable(GL11.GL_BLEND)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
        Minecraft.getMinecraft().textureManager.bindTexture(TEXTURE)
        GL11.glColor4f(1f, 1f, 1f, 1f)
        Gui.func_146110_a(
            x + (width - GALLERY_ARROW_SIZE) / 2,
            y + (height - GALLERY_ARROW_SIZE) / 2,
            direction.u,
            if (hovered) 32f else 0f,
            GALLERY_ARROW_SIZE,
            GALLERY_ARROW_SIZE,
            256f,
            256f,
        )
    }

    companion object {
        private val TEXTURE = ResourceLocation("textures/gui/resource_packs.png")
    }
}

private class GalleryImageWidget(
    private val setStatus: (String?) -> Unit,
) : Widget<GalleryImageWidget>(), Interactable {
    private var requestedUrl: URL? = null
    private var loadingUrl: URL? = null
    private var failedUrl: URL? = null
    private var texture: ResourceLocation? = null
    private var imgW = 0
    private var imgH = 0

    fun show(url: URL?) {
        requestedUrl = url
        loadingUrl = null
        failedUrl = null
        texture = null
        imgW = 0
        imgH = 0
        if (url == null) {
            setStatus(localize("resourcify.gallery.invalid_image"))
            return
        }
        setStatus(localize("resourcify.gallery.loading_image"))
        ensureRequested()
    }

    override fun onMousePressed(mouseButton: Int): Interactable.Result {
        if (mouseButton != 0 && mouseButton != 1) return Interactable.Result.IGNORE
        val bounds = renderedImageBounds() ?: return Interactable.Result.IGNORE
        val mouseX = getContext().mouseX
        val mouseY = getContext().mouseY
        return if (mouseX >= bounds.x &&
            mouseX < bounds.x + bounds.width &&
            mouseY >= bounds.y &&
            mouseY < bounds.y + bounds.height
        ) {
            Interactable.Result.SUCCESS
        } else {
            Interactable.Result.IGNORE
        }
    }

    override fun canClickThrough(): Boolean = true

    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        ensureRequested()
        val rl = texture ?: return
        val w = imgW
        val h = imgH
        if (w <= 0 || h <= 0) return
        val bounds = renderedImageBounds() ?: return

        GL11.glEnable(GL11.GL_TEXTURE_2D)
        GL11.glEnable(GL11.GL_BLEND)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
        Minecraft.getMinecraft().textureManager.bindTexture(rl)
        GL11.glColor4f(1f, 1f, 1f, 1f)
        Gui.func_152125_a(
            bounds.x,
            bounds.y,
            0f,
            0f,
            w,
            h,
            bounds.width,
            bounds.height,
            w.toFloat(),
            h.toFloat(),
        )
    }

    private fun renderedImageBounds(): ImageBounds? {
        val w = imgW
        val h = imgH
        if (texture == null || w <= 0 || h <= 0) return null
        val areaW = getArea().width.coerceAtLeast(1)
        val areaH = getArea().height.coerceAtLeast(1)
        val scale = minOf(areaW.toFloat() / w, areaH.toFloat() / h)
        val drawW = (w * scale).toInt().coerceAtLeast(1)
        val drawH = (h * scale).toInt().coerceAtLeast(1)
        return ImageBounds((areaW - drawW) / 2, (areaH - drawH) / 2, drawW, drawH)
    }

    private fun ensureRequested() {
        val url = requestedUrl ?: return
        if (loadingUrl == url || failedUrl == url || texture != null) return
        loadingUrl = url
        try {
            url.getImageAsync().whenComplete { img, error ->
                Minecraft.getMinecraft().func_152344_a {
                    if (!isValid() || requestedUrl != url) return@func_152344_a
                    loadingUrl = null
                    if (error != null || img == null) {
                        VintageResourcify.LOG.warn("Failed to load gallery image {}", url, error)
                        failedUrl = url
                        setStatus(localize("resourcify.gallery.failed_image"))
                        return@func_152344_a
                    }
                    adoptImage(url, img)
                }
            }
        } catch (e: Exception) {
            loadingUrl = null
            failedUrl = url
            VintageResourcify.LOG.warn("Failed to request gallery image {}", url, e)
            setStatus(localize("resourcify.gallery.failed_image"))
        }
    }

    private fun adoptImage(url: URL, img: BufferedImage) {
        try {
            val dt = DynamicTexture(img)
            val name = "vresourcify_gallery_${idCounter.incrementAndGet()}"
            texture = Minecraft.getMinecraft().textureManager.getDynamicTextureLocation(name, dt)
            imgW = img.width
            imgH = img.height
            failedUrl = null
            setStatus(null)
        } catch (e: Exception) {
            VintageResourcify.LOG.warn("Failed to register gallery image texture {}", url, e)
            setStatus(localize("resourcify.gallery.failed_image"))
        }
    }

    companion object {
        private val idCounter = AtomicInteger()
    }

    private data class ImageBounds(val x: Int, val y: Int, val width: Int, val height: Int)
}

private class KeyCatcherWidget(private val onEscape: () -> Unit) : Widget<KeyCatcherWidget>(), Interactable {
    override fun onMousePressed(mouseButton: Int): Interactable.Result {
        return Interactable.Result.IGNORE
    }

    override fun onKeyPressed(typedChar: Char, keyCode: Int): Interactable.Result {
        if (keyCode != Keyboard.KEY_ESCAPE) return Interactable.Result.IGNORE
        onEscape()
        return Interactable.Result.SUCCESS
    }

    override fun canClickThrough(): Boolean = true
    override fun canHoverThrough(): Boolean = true
}

private class DownloadProgressBar(
    private val style: ResourcifyStyle.Palette,
    private val progress: () -> Float,
) : Widget<DownloadProgressBar>() {
    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        val width = getArea().width.toFloat()
        val height = getArea().height.toFloat()
        if (width <= 0f || height <= 0f) return
        GuiDraw.drawRect(0f, 0f, width, height, style.progressBackground)
        GuiDraw.drawRect(1f, 1f, width - 2f, height - 2f, style.progressTrack)
        val filled = ((width - 2f) * progress().coerceIn(0f, 1f)).coerceAtLeast(0f)
        if (filled > 0f) {
            GuiDraw.drawRect(1f, 1f, filled, height - 2f, style.progressFill)
        }
    }
}

private enum class DownloadPanelState {
    BROWSER,
    READY,
    DOWNLOADING,
    CANCELLED,
    FAILED,
    DONE,
}

private fun formatFileSize(bytes: Long?): String {
    if (bytes == null || bytes < 0) return localize("resourcify.common.unknown")
    val units = arrayOf("B", "KiB", "MiB", "GiB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) "${bytes} B" else String.format(Locale.ROOT, "%.1f %s", value, units[unit])
}

// Layout constants live here so the column edges line up across the header,
// summary, body. Values are in GUI-scaled pixels.
private const val GUTTER = 12
private const val COL_GAP = 12
private const val DESC_REL_WIDTH = 0.62f
private const val VER_REL_WIDTH = 1f - DESC_REL_WIDTH
private const val DESC_PAD = 8
private const val GALLERY_BUTTON_SIZE = 22
private const val GALLERY_BUTTON_GAP = 4
private const val GALLERY_BUTTON_RIGHT_NUDGE = 3
private const val HEADER_ACTION_BUTTON_COUNT = 2
private const val HEADER_ACTION_BUTTONS_WIDTH =
    GALLERY_BUTTON_SIZE * HEADER_ACTION_BUTTON_COUNT + GALLERY_BUTTON_GAP * (HEADER_ACTION_BUTTON_COUNT - 1)
private const val PAINTING_ICON_TEXTURE_SIZE = 16
private const val PAINTING_ICON_SIZE = 20
private const val GLOBE_ICON_TEXTURE_SIZE = 10
private const val GLOBE_ICON_SIZE = 16
private const val GALLERY_OVERLAY_MARGIN = 24
private const val GALLERY_ARROW_SIZE = 32
private const val GALLERY_ARROW_GAP = 8
private const val DOWNLOAD_PANEL_W = 360
private const val DOWNLOAD_PANEL_H = 286
private const val DOWNLOAD_PANEL_PAD = 12
private val PAINTING_TEXTURE = ResourceLocation("textures/items/painting.png")
private val GLOBE_TEXTURE = ResourceLocation(VintageResourcify.MODID, "globe.png")
private val DOWNLOAD_CHIME_SOUND = ResourceLocation(VintageResourcify.MODID, "download_chime")

private fun playDownloadChime() {
    ResourcifySounds.play(DOWNLOAD_CHIME_SOUND)
}

// See BrowseScreen's commit 8a9f9e5 for why all state lives in the lambda
// closure rather than in instance fields.
class ProjectScreen(
    project: IProject,
    type: ProjectType,
    packsFolder: File,
    sourceParent: GuiScreen?,
    platformId: String,
    initialMcVersion: String? = Platform.getMcVersion(),
) : ResourcifyScreen({ context ->
    var filterPopup: IWidget? = null
    var widenedFrom: String? = null
    var quickVersion: IVersion? = null
    val quickInstall = SimpleButton()
    VintageResourcify.LOG.info("ProjectScreen lambda entry: project={}", project.getId())
    val style = ResourcifyStyle.palette(Config.instance.markdownTheme)
    val descBackground = style.panel
    val rowBackground = style.rowIdle
    val accent = style.textPrimary

    val descriptionList = SimpleList()
        .sodiumTransparent()
        .child(TextWidget(IKey.str(localize("resourcify.project.loading_description"))).color(accent))
    val versionsList = SimpleList()
        .sodiumTransparent()
        .child(TextWidget(IKey.str(localize("resourcify.project.loading_versions"))).color(accent))
    val versionFilterHolder = Container()
        .sodiumTransparent()
    val selectedMcVersion = arrayOf<String?>(initialMcVersion)
    val allVersions = arrayOf<List<IVersion>>(emptyList())
    val installedProject = booleanArrayOf(false)
    val refreshVersionsHolder = arrayOf<(() -> Unit)?>(null)

    fun installedEntries(): List<LocalIndex.Entry> = InstalledPackLookup.projectEntries(
        type,
        packsFolder,
        platformId,
        project.getId(),
    )

    // Compute exact pixel column widths up front so both loadVersions and
    // loadDescription can reference them. Mixing widthRel for two siblings
    // against fixed left/right gutters means the columns overlap by 2*GUTTER
    // pixels, so we use absolute pixel widths derived from ScaledResolution.
    val mc0 = Minecraft.getMinecraft()
    val sr0 = ScaledResolution(mc0, mc0.displayWidth, mc0.displayHeight)
    val contentW = sr0.scaledWidth - 2 * GUTTER - COL_GAP
    val descColW = (contentW * DESC_REL_WIDTH).toInt()
    val verColW = contentW - descColW
    val verColLeft = GUTTER + descColW + COL_GAP
    val descListW = descColW - HEADER_ACTION_BUTTONS_WIDTH - GALLERY_BUTTON_GAP
    val descTextW = descListW - DESC_PAD * 2 - 8 // 8 = scrollbar inset
    val downloadPanelW = DOWNLOAD_PANEL_W.coerceAtMost(sr0.scaledWidth - 2 * GUTTER).coerceAtLeast(220)
    val downloadPanelH = DOWNLOAD_PANEL_H.coerceAtMost(sr0.scaledHeight - 2 * GUTTER).coerceAtLeast(180)
    val downloadPanelLeft = (sr0.scaledWidth - downloadPanelW) / 2
    val downloadPanelTop = (sr0.scaledHeight - downloadPanelH) / 2
    val downloadTextW = downloadPanelW - 2 * DOWNLOAD_PANEL_PAD - 8
    val isShader = type == ProjectType.IRIS_SHADER || type == ProjectType.OPTIFINE_SHADER
    val canManagePacks = !isShader || ShaderGuiHelper.isPresent()
    val manageScreenLabel = if (isShader) {
        localize("resourcify.download.go_to_shaders")
    } else {
        localize("resourcify.download.go_to_resource_packs")
    }

    lateinit var downloadOverlay: Container
    lateinit var downloadChangelogList: SimpleList
    val selectedDownloadVersion = arrayOf<IVersion?>(null)
    val downloadState = arrayOf(DownloadPanelState.READY)
    val downloadStatus = arrayOf(localize("resourcify.download.ready"))
    val downloadUrl = arrayOf<URL?>(null)
    val downloadedFile = arrayOf<File?>(null)
    val browserDownloadUrl = arrayOf<URL?>(null)
    var downloadRequestToken = 0
    var resolutionFuture: CompletableFuture<*>? = null
    val downloadButtonHolder = arrayOf<SimpleButton?>(null)
    val cancelButtonHolder = arrayOf<SimpleButton?>(null)
    val enableButtonHolder = arrayOf<SimpleButton?>(null)
    val manageButtonHolder = arrayOf<SimpleButton?>(null)
    val closeButtonHolder = arrayOf<SimpleButton?>(null)
    val progressBarHolder = arrayOf<IWidget?>(null)

    var copies = emptyList<InstalledPackLookup.Install>()
    var copyIndex = 0
    var replacing: InstalledPackLookup.Install? = null
    var undoTarget: InstalledPackLookup.Install? = null
    val extraAction = SimpleButton()
    val chooseCopy = SimpleButton()

    fun updateDownloadWidgets() {
        val state = downloadState[0]
        val choice = state == DownloadPanelState.READY && copies.isNotEmpty()
        chooseCopy.setEnabled(choice)
        extraAction.setEnabled(choice || state == DownloadPanelState.DONE && undoTarget != null ||
            state == DownloadPanelState.BROWSER && selectedDownloadVersion[0]?.getSha1()?.isNotBlank() == true)
        downloadButtonHolder[0]?.setEnabled(
            state == DownloadPanelState.READY ||
                state == DownloadPanelState.CANCELLED ||
                state == DownloadPanelState.FAILED || state == DownloadPanelState.BROWSER
        )
        cancelButtonHolder[0]?.setEnabled(state == DownloadPanelState.DOWNLOADING)
        enableButtonHolder[0]?.setEnabled(state == DownloadPanelState.DONE && canManagePacks && undoTarget == null)
        manageButtonHolder[0]?.setEnabled(state == DownloadPanelState.DONE && canManagePacks)
        closeButtonHolder[0]?.setEnabled(state != DownloadPanelState.DOWNLOADING)
        progressBarHolder[0]?.setEnabled(state == DownloadPanelState.DOWNLOADING || state == DownloadPanelState.DONE)
    }

    fun setDownloadState(state: DownloadPanelState, status: String) {
        downloadState[0] = state
        downloadStatus[0] = status
        updateDownloadWidgets()
    }

    fun currentDownloadProgress(): Float {
        if (downloadState[0] == DownloadPanelState.DONE) return 1f
        val url = downloadUrl[0] ?: return 0f
        return DownloadManager.getProgress(url) ?: 0f
    }

    fun trimPanelText(text: String, width: Int): String {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return text
        if (fr.getStringWidth(text) <= width) return text
        return fr.trimStringToWidth(text, width - fr.getStringWidth("...")) + "..."
    }

    fun closeDownloadPanel() {
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) return
        downloadOverlay.setEnabled(false)
    }

    fun compatibility(version: IVersion) = PackCompatibility.assess(type, version)

    fun completeDownload(version: IVersion, target: File, result: DownloadResult?, error: Throwable?, duplicate: Boolean = false, sha: String? = null) {
        if (selectedDownloadVersion[0] !== version) return
        when {
            error != null || result == DownloadResult.FAILED -> {
                VintageResourcify.LOG.warn("Download failed for {}", version.getFileName(), error)
                setDownloadState(DownloadPanelState.FAILED, localize((error as? PackFiles.Invalid)?.reason ?: "resourcify.download.failed"))
            }
            result == DownloadResult.CANCELLED ->
                setDownloadState(DownloadPanelState.CANCELLED, localize("resourcify.download.cancelled"))
            else -> {
                if (duplicate) {
                    downloadedFile[0] = target
                    setDownloadState(DownloadPanelState.DONE, localize("resourcify.pack.duplicate", target.name))
                    return
                }
                try {
                    LocalIndex.forFolder(packsFolder).recordVerified(
                        target,
                        platformId,
                        project.getId(),
                        version,
                        Platform.getMcVersion(),
                        previous = null,
                        sha = sha,
                        label = version.getVersionNumber() ?: version.getName(),
                    )
                } catch (e: Throwable) {
                    VintageResourcify.LOG.warn("Failed to record install index entry", e)
                }
                if (!isShader) {
                    try {
                        Platform.reloadResourcePack(target)
                        if (Platform.isResourcePackEnabled(target)) {
                            Platform.reloadResources()
                        }
                    } catch (e: Throwable) {
                        VintageResourcify.LOG.warn("Failed to refresh downloaded pack metadata for {}", target.name, e)
                    }
                }
                downloadedFile[0] = target
                setDownloadState(DownloadPanelState.DONE, localize("resourcify.download.saved", target.name))
                PackScreensAddition.installedFromBrowser(type, target)
                installedProject[0] = true
                refreshVersionsHolder[0]?.invoke()
                playDownloadChime()
            }
        }
    }

    // Called on a worker. The request token also covers picking a ZIP, validating it and preparing Undo.
    fun finishInstall(version: IVersion, target: File, token: Int, stage: File, result: DownloadResult?,
                      failure: Throwable?, replace: InstalledPackLookup.Install?, undo: Boolean = false) {
        var sha: String? = null
        var prepared: PackReplacement? = null
        val error = if (failure == null && result == DownloadResult.SUCCESS) runCatching {
            if (replace != null) {
                prepared = PackReplacement.prepare(replace.folder, replace.file, replace.entry, stage, type, version.takeUnless { undo })
            } else {
                PackFiles.validate(stage, type)
                sha = checkNotNull(Utils.getSha1(stage))
            }
        }.exceptionOrNull() else failure
        Minecraft.getMinecraft().func_152344_a publish@{
            val replacement = prepared
            try {
                if (token != downloadRequestToken || !downloadOverlay.isValid) {
                    replacement?.discard()
                    return@publish
                }
                if (error != null || result != DownloadResult.SUCCESS) {
                    if (undo) setDownloadState(DownloadPanelState.DONE, localize("resourcify.pack.activation_failed"))
                    else if (browserDownloadUrl[0] != null) setDownloadState(DownloadPanelState.BROWSER,
                        localize((error as? PackFiles.Invalid)?.reason ?: "resourcify.download.browser_required"))
                    else completeDownload(version, target, result, error)
                } else if (replacement != null && replace != null) {
                    Platform.applyReplacements(listOf(replacement), isShader)
                    PackScreensAddition.installedFromBrowser(type, replace.file)
                    downloadedFile[0] = replace.file
                    undoTarget = if (undo) null else LocalIndex.forFolder(replace.folder).lookupByFileName(replace.file)
                        ?.let { replace.copy(entry = it) }
                    setDownloadState(DownloadPanelState.DONE, if (undo) localize("resourcify.pack.restored")
                        else localize("resourcify.download.saved", replace.file.name))
                    refreshVersionsHolder[0]?.invoke()
                    playDownloadChime()
                } else {
                    val install = PackFiles.install(stage, target, sha)
                    completeDownload(version, install.file, result, null, install.duplicate, sha)
                }
            } catch (e: Exception) {
                replacement?.discard()
                VintageResourcify.LOG.warn("Could not publish pack", e)
                setDownloadState(if (undo) DownloadPanelState.DONE else DownloadPanelState.FAILED,
                    localize("resourcify.pack.activation_failed"))
            } finally {
                stage.delete()
            }
        }
    }

    fun localInstall(undo: Boolean) {
        val version = selectedDownloadVersion[0] ?: return
        val replace = if (undo) undoTarget ?: return else replacing
        val target = replace?.file ?: downloadedFile[0] ?: return
        val token = ++downloadRequestToken
        downloadUrl[0] = null
        setDownloadState(DownloadPanelState.DOWNLOADING, localize(if (undo) "resourcify.pack.undo" else "resourcify.download.pick"))
        CompletableFuture.runAsync {
            val stage = try { PackFiles.stage(target.parentFile) } catch (_: Exception) {
                Minecraft.getMinecraft().func_152344_a {
                    if (token == downloadRequestToken) setDownloadState(if (undo) DownloadPanelState.DONE else DownloadPanelState.BROWSER,
                        localize("resourcify.download.failed"))
                }
                return@runAsync
            }
            val error = runCatching {
                if (!undo) {
                    val picked = FileUtil.pickFile(localize("resourcify.download.pick"), FileUtil.getDefaultFileSelectionDirectory(), "zip")
                    val source = picked.file ?: throw PackFiles.Invalid(if (picked.status == FileUtil.FilePickerResult.Status.CANCELLED)
                        "resourcify.download.browser_required" else "resourcify.pack.file_picker_failed")
                    PackFiles.copyDownloadedZip(source, stage, version)
                }
            }.exceptionOrNull()
            finishInstall(version, target, token, stage, DownloadResult.SUCCESS, error, replace, undo)
        }
    }

    fun startDownload() {
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) return
        if (!DistributionPolicy.canDownloadFrom(platformId)) {
            val platformName = if (platformId.isBlank()) {
                localize("resourcify.download.this_platform")
            } else {
                DistributionPolicy.displayPlatform(platformId)
            }
            setDownloadState(
                DownloadPanelState.FAILED,
                localize("resourcify.download.unavailable", platformName),
            )
            return
        }
        val version = selectedDownloadVersion[0] ?: return
        if (version.getProjectId() != project.getId()) {
            setDownloadState(DownloadPanelState.FAILED, localize("resourcify.download.wrong_project"))
            return
        }
        if (downloadState[0] == DownloadPanelState.BROWSER) {
            browserDownloadUrl[0]?.let {
                UrlOpener.openLinkPrompted(it.toString(), Minecraft.getMinecraft().currentScreen)
            }
            return
        }
        if (InstalledPackLookup.isVersionInstalled(installedEntries(), platformId, version)) {
            downloadStatus[0] = localize("resourcify.version.installed")
            return
        }
        val target = try {
            DownloadResolver.targetFile(packsFolder, version)
        } catch (e: Exception) {
            VintageResourcify.LOG.warn("Invalid provider download filename", e)
            setDownloadState(DownloadPanelState.FAILED, localize("resourcify.download.failed"))
            return
        }
        val token = ++downloadRequestToken
        val replace = replacing
        downloadUrl[0] = null
        downloadedFile[0] = target
        setDownloadState(DownloadPanelState.DOWNLOADING, localize("resourcify.download.resolving"))
        resolutionFuture = DownloadResolver.resolve(platformId, version).whenComplete { resolved, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (token != downloadRequestToken) return@func_152344_a
                resolutionFuture = null
                if (error != null || resolved == null) {
                    completeDownload(version, target, DownloadResult.FAILED, error)
                } else if (resolved.isBrowser) {
                    browserDownloadUrl[0] = resolved.url
                    setDownloadState(DownloadPanelState.BROWSER, localize(if (version.getSha1().isBlank())
                        "resourcify.download.no_hash" else "resourcify.download.browser_required"))
                } else {
                    val stage = try {
                        PackFiles.stage(replace?.file?.parentFile ?: packsFolder)
                    } catch (e: Exception) {
                        completeDownload(version, target, DownloadResult.FAILED, e)
                        return@func_152344_a
                    }
                    downloadUrl[0] = resolved.url
                    setDownloadState(DownloadPanelState.DOWNLOADING, localize("resourcify.download.starting"))
                    DownloadManager.downloadResolved(platformId, stage, resolved).whenCompleteAsync { result, failure ->
                        finishInstall(version, target, token, stage, result, failure, replace)
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        if (downloadState[0] != DownloadPanelState.DOWNLOADING) return
        downloadRequestToken++
        resolutionFuture?.cancel(false)
        resolutionFuture = null
        downloadUrl[0]?.let { DownloadManager.cancelDownload(it) }
        val returnState = when {
            undoTarget != null -> DownloadPanelState.DONE
            browserDownloadUrl[0] != null -> DownloadPanelState.BROWSER
            else -> DownloadPanelState.CANCELLED
        }
        setDownloadState(returnState, localize("resourcify.download.cancelled"))
    }

    fun enableDownloaded(): Boolean {
        val file = downloadedFile[0] ?: return true
        val enabled = if (isShader) ShaderGuiHelper.enableShaderPack(file) else Platform.enableResourcePack(file)
        if (enabled && !isShader) {
            industries.angelic.vintageresourcify.util.PackHostCompat.enable(sourceParent, file)
        }
        downloadStatus[0] = if (enabled) {
            localize("resourcify.download.enabled")
        } else {
            localize("resourcify.download.enable_failed")
        }
        return true
    }

    fun openManageScreen(): Boolean {
        if (isShader) {
            if (!ShaderGuiHelper.openShaderPackScreen(sourceParent) && sourceParent != null) {
                Minecraft.getMinecraft().displayGuiScreen(sourceParent)
            }
        } else {
            if (industries.angelic.vintageresourcify.util.PackHostCompat.isScreen(sourceParent)) {
                Minecraft.getMinecraft().displayGuiScreen(sourceParent)
                industries.angelic.vintageresourcify.util.PackHostCompat.refreshCurrent()
            } else Minecraft.getMinecraft().displayGuiScreen(GuiScreenResourcePacks(sourceParent))
        }
        return true
    }

    fun loadChangelog(version: IVersion) {
        downloadChangelogList.removeAll()
        downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.loading_changelog"))).color(accent))
        version.getChangeLog().whenComplete { changelog, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (selectedDownloadVersion[0] !== version || !downloadOverlay.isValid()) return@func_152344_a
                downloadChangelogList.removeAll()
                if (error != null) {
                    downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.failed_changelog"))).color(accent))
                    return@func_152344_a
                }
                if (changelog.isNullOrBlank()) {
                    downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.no_changelog"))).color(accent))
                    return@func_152344_a
                }
                MarkdownRenderer.render(changelog, downloadTextW).forEach { downloadChangelogList.child(it) }
            }
        }
    }

    fun openDownloadPanel(version: IVersion) {
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) return
        copies = InstalledPackLookup.projectFiles(type, packsFolder, platformId, project.getId())
        copyIndex = 0
        replacing = null
        undoTarget = null
        browserDownloadUrl[0] = null
        selectedDownloadVersion[0] = version
        downloadUrl[0] = null
        downloadedFile[0] = null
        setDownloadState(DownloadPanelState.READY, localize("resourcify.download.ready"))
        downloadOverlay.setEnabled(true)
        loadChangelog(version)
    }

    fun renderVersions() {
        versionsList.removeAll()
        val projectInstalls = installedEntries()
        val selected = selectedMcVersion[0]
        val matching = if (selected == null) allVersions[0]
        else allVersions[0].filter { it.getMinecraftVersions().contains(selected) }
        quickVersion = if (projectInstalls.isEmpty() && DistributionPolicy.canDownloadFrom(platformId))
            matching.filter { it.getProjectId() == project.getId() && compatibility(it) == PackCompatibility.MATCH }
                .maxByOrNull { runCatching { java.time.Instant.parse(it.getReleaseDate()) }.getOrDefault(java.time.Instant.MIN) }
        else null
        quickInstall.setEnabled(quickVersion != null)
        widenedFrom?.let {
            versionsList.child(TextWidget(IKey.str(localize("resourcify.project.show_all", it))).widthRel(1f).color(0xFFFFC266.toInt()))
        }
        if (matching.isEmpty()) {
            val label = if (selected == null) {
                localize("resourcify.project.no_versions")
            } else {
                localize("resourcify.project.no_versions_for", selected)
            }
            versionsList.child(TextWidget(IKey.str(label)).color(accent))
            return
        }
        val buttonW = 56
        val buttonRightInset = 6
        val nameLeft = 8
        matching.forEach { version: IVersion ->
            val review = compatibility(version)
            val installed = InstalledPackLookup.isVersionInstalled(projectInstalls, platformId, version)
            val nameWidget = SingleLineText(version.getName())
                .left(nameLeft).right(buttonW + buttonRightInset + 4).top(3).height(12)
                .color(accent)
            val tags = version.getMinecraftVersions().filter { it.isNotBlank() }
            val tagText = tags.sortedBy { it != Platform.getMcVersion() }.joinToString(", ").ifBlank { "?" }
            val info = version.getVersionType().localizedName + " - MC " + tagText
            val meta = SingleLineText(info).left(nameLeft).right(buttonRightInset).top(19).height(11)
                .color(if (review == PackCompatibility.MATCH) style.textSecondary else 0xFFFFC266.toInt())
            for (line in listOf(nameWidget, meta)) {
                line.tooltip().addLine(version.getName())
                line.tooltip().addLine(info)
                line.tooltip().addLine(localize(review.label))
            }
            val row = Container()
                .widthRel(1f).height(32).margin(0, 0, 0, 3)
                .sodiumSurface(rowBackground)
                .child(nameWidget)
                .child(meta)
                .child(
                    SimpleButton()
                        .size(buttonW, 16).right(buttonRightInset).top(3)
                        .sodiumButton(style)
                        .overlay(IKey.str(localize(if (installed) "resourcify.version.installed" else "resourcify.download.download")))
                        .onMousePressed { btn ->
                            if (btn == 0) {
                                openDownloadPanel(version)
                                if (installed) {
                                    val copy = copies.firstOrNull {
                                        InstalledPackLookup.isVersionInstalled(listOf(it.entry), platformId, version)
                                    }
                                    if (copy != null) {
                                        downloadedFile[0] = copy.file
                                        undoTarget = copy.takeIf { it.entry.backup != null }
                                        setDownloadState(DownloadPanelState.DONE, localize("resourcify.download.saved", copy.file.name))
                                    }
                                }
                                true
                            } else false
                        }
                )
            versionsList.child(row)
        }
    }
    refreshVersionsHolder[0] = ::renderVersions

    fun loadVersions() {
        project.getVersions().whenComplete { versions, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (error != null) {
                    VintageResourcify.LOG.warn("Failed to load versions for project {}", project.getId(), error)
                    versionsList.removeAll()
                    versionsList.child(TextWidget(IKey.str(localize("resourcify.project.failed_versions"))).color(accent))
                    versionsList.child(SimpleButton().widthRel(1f).height(18).sodiumButton(style)
                        .overlay(IKey.str(localize("resourcify.download.retry")))
                        .onMousePressed { b -> if (b == 0) { loadVersions(); true } else false })
                    return@func_152344_a
                }
                allVersions[0] = versions
                // Build the MC-version dropdown from every version this
                // project actually ships. Order: newest-first (lexicographic
                // by dotted segments is wrong for "1.10" vs "1.9", so we
                // compare as version tuples). "Any" sits at the top so users
                // can grab e.g. a shader that wasn't marked compatible with
                // their MC version but works anyway.
                val mcVersions = versions.flatMap { it.getMinecraftVersions() }.toSet().toList()
                    .sortedWith(Comparator { a, b -> compareVersionDesc(a, b) })

                // If the browse-screen MC version isn't among the project's
                // supported versions, default to "Any" so the user can still
                // see the version list instead of an empty pane.
                if (selectedMcVersion[0] != null && selectedMcVersion[0] !in mcVersions) {
                    widenedFrom = selectedMcVersion[0]
                    selectedMcVersion[0] = null
                }

                versionFilterHolder.removeAll()
                // Cap the popup so it never extends past the bottom of the
                // window. holder.top is bodyTop+18, popup sits at +28 inside
                // it, leave a GUTTER gutter at the bottom.
                val popupTopAbsolute = (GUTTER + 64) + 18 + 28
                val maxPopupH = (sr0.scaledHeight - popupTopAbsolute - GUTTER).coerceAtLeast(40)
                val desiredH = (mcVersions.size + 1) * 12 + 4
                val popup = SimpleList()
                    .top(28).left(0).widthRel(1f).height(desiredH.coerceAtMost(maxPopupH))
                    .sodiumSurface(style.popup)
                popup.setEnabled(false)
                filterPopup = popup
                val button = SimpleButton().widthRel(1f).height(14).top(12).left(0)
                    .sodiumButton(style)
                button.overlay(IKey.dynamic {
                    val label = selectedMcVersion[0] ?: localize("resourcify.project.any_version")
                    "$label  v"
                })
                button.onMousePressed { b ->
                    if (b == 0) {
                        popup.setEnabled(!popup.isEnabled)
                        val panel = versionsList.panel
                        if (panel != null && panel.isValid) {
                            com.cleanroommc.modularui.widget.WidgetTree.resizeInternal(panel.resizer(), false)
                        }
                        true
                    } else false
                }
                val options = mutableListOf<Pair<String?, String>>()
                options.add(null to localize("resourcify.project.any_version"))
                mcVersions.forEach { options.add(it to it) }
                for ((id, name) in options) {
                    val opt = SimpleButton().widthRel(1f).height(12)
                        .sodiumSelectorItem(style) { selectedMcVersion[0] == id }
                    opt.overlay(IKey.dynamic {
                        if (selectedMcVersion[0] == id) "§f§l$name§r" else "§7$name§r"
                    })
                    opt.onMousePressed { b ->
                        if (b == 0) {
                            widenedFrom = null
                            selectedMcVersion[0] = id
                            popup.setEnabled(false)
                            val panel = versionsList.panel
                            if (panel != null && panel.isValid) {
                                com.cleanroommc.modularui.widget.WidgetTree.resizeInternal(panel.resizer(), false)
                            }
                            renderVersions()
                            true
                        } else false
                    }
                    popup.child(opt)
                }
                versionFilterHolder.child(
                    TextWidget(IKey.str("§7${localize("resourcify.browse.minecraft_version")}§r")).color(accent)
                        .top(0).left(0).widthRel(1f).height(10)
                )
                versionFilterHolder.child(button)
                versionFilterHolder.child(popup)
                renderVersions()
            }
        }
    }

    fun loadDescription() {
        project.getDescription().whenComplete { rawMd, error ->
            Minecraft.getMinecraft().func_152344_a {
                descriptionList.removeAll()
                if (error != null) {
                    VintageResourcify.LOG.warn("Failed to load description for project {}", project.getId(), error)
                    descriptionList.child(TextWidget(IKey.str(localize("resourcify.project.failed_description"))).color(accent))
                } else if (rawMd.isBlank()) {
                    VintageResourcify.LOG.info("Project {} returned an empty description", project.getId())
                    descriptionList.child(TextWidget(IKey.str(localize("resourcify.project.no_description"))).color(accent))
                } else {
                    try {
                        val widgets = MarkdownRenderer.render(rawMd, descTextW)
                        widgets.forEach { descriptionList.child(it) }
                        VintageResourcify.LOG.info(
                            "Rendered {} description characters for project {} into {} widgets",
                            rawMd.length,
                            project.getId(),
                            widgets.size,
                        )
                    } catch (t: Throwable) {
                        VintageResourcify.LOG.error("Failed to render description for project {}", project.getId(), t)
                        descriptionList.child(
                            TextWidget(IKey.str(localize("resourcify.project.failed_description"))).color(accent)
                        )
                    }
                }

                // The request can complete after the panel's initial layout (especially on Java 8).
                // Recalculate the list so asynchronously-added children receive bounds and become visible.
                val panel = descriptionList.panel
                if (panel != null && panel.isValid) {
                    com.cleanroommc.modularui.widget.WidgetTree.resizeInternal(panel.resizer(), false)
                }
            }
        }
    }

    val iconSize = 40
    val projectIcon = AsyncIcon(project.getIconUrl(), iconSize).top(GUTTER).left(GUTTER)
    val textLeft = GUTTER + iconSize + 8
    val authorInfoColor = style.textSecondary
    val authorText = localize(
        "resourcify.browse.project_stats",
        project.getAuthor(),
        project.getDownloads().formatCompact(),
    )
    val font = Minecraft.getMinecraft().fontRenderer
    val defaultGalleryButtonLeft = GUTTER + descListW + GALLERY_BUTTON_GAP + GALLERY_BUTTON_RIGHT_NUDGE
    val maxGalleryButtonLeft = verColLeft - HEADER_ACTION_BUTTONS_WIDTH - GALLERY_BUTTON_GAP
    val idealGalleryButtonLeft = textLeft + font.getStringWidth(authorText) + GALLERY_BUTTON_GAP
    val galleryButtonLeft = idealGalleryButtonLeft
        .coerceAtLeast(defaultGalleryButtonLeft)
        .coerceAtMost(maxGalleryButtonLeft)
    val globeButtonLeft = galleryButtonLeft + GALLERY_BUTTON_SIZE + GALLERY_BUTTON_GAP
    val authorLineWidth = (galleryButtonLeft - textLeft - GALLERY_BUTTON_GAP).coerceAtLeast(20)
    installedProject[0] = installedEntries().isNotEmpty()
    val header = SingleLineText(project.getName(), bold = true)
        .scale(1.5f)
        .top(GUTTER).left(textLeft).right(CLOSE_BUTTON_RIGHT + CLOSE_BUTTON_SIZE + 6).height(14)
        .color(accent)
    val authorLine = SingleLineText(authorText)
        .top(GUTTER + 16).left(textLeft).width(authorLineWidth).height(12)
        .color(authorInfoColor)
    val installedLabel = TextWidget(IKey.dynamic {
        if (installedProject[0]) localize("resourcify.version.installed") else ""
    }).top(GUTTER + 16).left(verColLeft).width(verColW).height(12)
        .color(style.accent)
    quickInstall.top(GUTTER + 32).left(verColLeft).width(verColW).height(18).sodiumButton(style)
        .overlay(IKey.dynamic {
            val version = quickVersion
            trimPanelText(localize("resourcify.project.quick", version?.getVersionNumber() ?: version?.getName().orEmpty()), verColW - 8)
        }).onMousePressed { btn ->
            if (btn == 0) quickVersion?.let {
                openDownloadPanel(it)
                if (copies.isEmpty()) startDownload()
            }
            btn == 0
        }
    quickInstall.setEnabled(false)
    // Long summaries should scroll rather than overflow the header strip.
    // Wrap in a SimpleList so vertical scroll kicks in when content > 28px.
    val summaryWidth = (galleryButtonLeft - textLeft - GALLERY_BUTTON_GAP).coerceAtLeast(20)
    val summaryList = SimpleList()
        .top(GUTTER + 28).left(textLeft).width(summaryWidth).height(28)
        .sodiumTransparent()
        .child(
            TextWidget(IKey.str(project.getSummary()))
                .widthRel(1f)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.TopLeft)
        )

    val bodyTop = GUTTER + 64
    descriptionList
        .top(bodyTop).left(GUTTER).width(descListW).bottom(GUTTER)
        .sodiumSurface(descBackground)
        .padding(DESC_PAD, DESC_PAD, DESC_PAD, DESC_PAD)

    val galleryMessage = arrayOf<String?>(null)
    val galleryStatusHolder = arrayOf<IWidget?>(null)
    fun setGalleryMessage(message: String?) {
        galleryMessage[0] = message
        galleryStatusHolder[0]?.setEnabled(message != null)
    }

    lateinit var galleryOverlay: Container
    lateinit var galleryImage: GalleryImageWidget
    var galleryLoading = false
    val galleryImages = arrayOf<List<IGalleryImage>?>(null)
    val galleryIndex = intArrayOf(0)

    fun showGalleryImage(index: Int) {
        val images = galleryImages[0].orEmpty()
        if (images.isEmpty()) {
            galleryImage.show(null)
            setGalleryMessage(localize("resourcify.gallery.no_images"))
            return
        }
        galleryIndex[0] = (index + images.size) % images.size
        galleryImage.show(images[galleryIndex[0]].url.toURL())
    }

    fun loadGalleryImages() {
        if (galleryLoading) return
        galleryLoading = true
        setGalleryMessage(localize("resourcify.gallery.loading"))
        project.getGalleryImages().whenComplete { images, error ->
            Minecraft.getMinecraft().func_152344_a {
                galleryLoading = false
                if (!galleryOverlay.isValid() || !galleryOverlay.isEnabled) return@func_152344_a
                if (error != null || images == null) {
                    VintageResourcify.LOG.warn("Failed to load gallery for {}", project.getId(), error)
                    galleryImages[0] = emptyList()
                    setGalleryMessage(localize("resourcify.gallery.failed"))
                    return@func_152344_a
                }
                galleryImages[0] = images
                showGalleryImage(0)
            }
        }
    }

    fun openGallery() {
        galleryOverlay.setEnabled(true)
        val images = galleryImages[0]
        if (images != null) {
            showGalleryImage(galleryIndex[0])
        } else if (project.hasGallery()) {
            loadGalleryImages()
        } else {
            galleryImages[0] = emptyList()
            showGalleryImage(0)
        }
    }

    fun moveGallery(delta: Int): Boolean {
        val images = galleryImages[0].orEmpty()
        if (images.isEmpty()) return true
        showGalleryImage(galleryIndex[0] + delta)
        return true
    }

    val galleryImageLeft = (GALLERY_OVERLAY_MARGIN + GALLERY_ARROW_SIZE + GALLERY_ARROW_GAP)
        .coerceAtMost(sr0.scaledWidth / 4)
    val galleryImageTop = GALLERY_OVERLAY_MARGIN.coerceAtMost(sr0.scaledHeight / 4)
    val galleryImageW = (sr0.scaledWidth - 2 * galleryImageLeft).coerceAtLeast(32)
    val galleryImageH = (sr0.scaledHeight - 2 * galleryImageTop).coerceAtLeast(32)

    galleryOverlay = Container()
        .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        .sodiumTransparent()
    val galleryBackdrop = SimpleButton()
        .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        .sodiumSurface(style.overlayScrimStrong)
        .disableHoverThemeBackground(true)
        .playClickSound(false)
        .onKeyPressed { _, keyCode ->
            if (keyCode == Keyboard.KEY_ESCAPE) {
                galleryOverlay.setEnabled(false)
                true
            } else false
        }
        .onMousePressed { btn ->
            if (btn == 0 || btn == 1) {
                galleryOverlay.setEnabled(false)
                true
            } else false
        }
    galleryImage = GalleryImageWidget(::setGalleryMessage)
        .top(galleryImageTop).left(galleryImageLeft)
        .width(galleryImageW).height(galleryImageH)
    val galleryStatus = TextWidget(IKey.dynamic { galleryMessage[0] ?: "" })
        .top(sr0.scaledHeight / 2 - 5).left(0)
        .width(sr0.scaledWidth).height(10)
        .color(0xFFFFFFFF.toInt())
        .alignment(com.cleanroommc.modularui.utils.Alignment.Center)
    galleryStatus.setEnabled(false)
    galleryStatusHolder[0] = galleryStatus
    val galleryLeft = SimpleButton()
        .top(sr0.scaledHeight / 2 - GALLERY_ARROW_SIZE / 2)
        .left(GALLERY_OVERLAY_MARGIN)
        .size(GALLERY_ARROW_SIZE, GALLERY_ARROW_SIZE)
        .sodiumIconButton(style)
        .disableThemeBackground(true)
        .disableHoverThemeBackground(true)
        .overlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.LEFT, false))
        .hoverOverlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.LEFT, true))
        .onMousePressed { btn -> if (btn == 0) moveGallery(-1) else false }
    galleryLeft.tooltip().addLine(localize("resourcify.gallery.previous"))
    val galleryRight = SimpleButton()
        .top(sr0.scaledHeight / 2 - GALLERY_ARROW_SIZE / 2)
        .left(sr0.scaledWidth - GALLERY_OVERLAY_MARGIN - GALLERY_ARROW_SIZE)
        .size(GALLERY_ARROW_SIZE, GALLERY_ARROW_SIZE)
        .sodiumIconButton(style)
        .disableThemeBackground(true)
        .disableHoverThemeBackground(true)
        .overlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.RIGHT, false))
        .hoverOverlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.RIGHT, true))
        .onMousePressed { btn -> if (btn == 0) moveGallery(1) else false }
    galleryRight.tooltip().addLine(localize("resourcify.gallery.next"))
    galleryOverlay
        .child(galleryBackdrop)
        .child(galleryImage)
        .child(galleryStatus)
        .child(galleryLeft)
        .child(galleryRight)
        .child(
            KeyCatcherWidget {
                galleryOverlay.setEnabled(false)
            }
                .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        )
    galleryOverlay.setEnabled(false)

    val downloadPanelBg = style.panelRaised
    val downloadButtonTop = downloadPanelTop + downloadPanelH - 28
    val downloadProgressTop = downloadButtonTop - 16
    val downloadStatusTop = downloadProgressTop - 12
    val downloadChangelogTop = downloadPanelTop + 98
    val downloadChangelogH = (downloadStatusTop - downloadChangelogTop - 6).coerceAtLeast(24)
    val downloadInnerLeft = downloadPanelLeft + DOWNLOAD_PANEL_PAD
    val downloadBackdrop = SimpleButton()
        .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        .sodiumSurface(style.overlayScrim)
        .disableHoverThemeBackground(true)
        .playClickSound(false)
        .onMousePressed { btn ->
            if (btn == 0 || btn == 1) {
                closeDownloadPanel()
                true
            } else false
        }
    val downloadPanelBackground = SimpleButton()
        .top(downloadPanelTop).left(downloadPanelLeft).width(downloadPanelW).height(downloadPanelH)
        .sodiumSurface(downloadPanelBg)
        .disableHoverThemeBackground(true)
        .playClickSound(false)
        .onMousePressed { btn -> btn == 0 || btn == 1 }
    downloadChangelogList = SimpleList()
        .top(downloadChangelogTop).left(downloadInnerLeft)
        .width(downloadTextW).height(downloadChangelogH)
        .sodiumSurface(descBackground)
        .padding(4, 4, 4, 4)
    val downloadProgress = DownloadProgressBar(style, ::currentDownloadProgress)
        .top(downloadProgressTop).left(downloadInnerLeft)
        .width(downloadTextW).height(8)
    progressBarHolder[0] = downloadProgress
    val downloadStatusText = TextWidget(IKey.dynamic {
        val progress = (currentDownloadProgress() * 100f).toInt().coerceIn(0, 100)
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) trimPanelText("${downloadStatus[0]} ($progress%)", downloadTextW)
        else if (downloadState[0] == DownloadPanelState.READY && copies.isNotEmpty()) ""
        else trimPanelText(downloadStatus[0], downloadTextW)
    })
        .top(downloadStatusTop).left(downloadInnerLeft).width(downloadTextW).height(10)
        .color(accent)
        .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    chooseCopy.top(downloadStatusTop).left(downloadInnerLeft).width(downloadTextW).height(18)
        .sodiumButton(style)
        .overlay(IKey.dynamic {
            val file = copies.getOrNull(copyIndex)?.file
            val label = if (copies.size > 1) "[${copyIndex + 1}/${copies.size}] ${file?.parentFile?.name}/${file?.name} >" else file?.name.orEmpty()
            trimPanelText(localize("resourcify.download.replace_target", label), downloadTextW - 8)
        }).onMousePressed { btn ->
            if (btn == 0 && copies.size > 1) copyIndex = (copyIndex + 1) % copies.size
            btn == 0
        }
    chooseCopy.tooltip().addLine(IKey.dynamic {
        val file = copies.getOrNull(copyIndex)?.file
        file?.path.orEmpty() + if (copies.size > 1) " - " + localize("resourcify.download.next") else ""
    })
    extraAction.top(downloadButtonTop).left(downloadInnerLeft + 56)
        .width((downloadTextW - 186).coerceAtLeast(64)).height(16).sodiumButton(style)
        .overlay(IKey.dynamic {
            when (downloadState[0]) {
                DownloadPanelState.BROWSER -> localize(if (downloadTextW >= 310) "resourcify.download.pick" else "resourcify.download.pick_short")
                DownloadPanelState.DONE -> {
                    val previous = undoTarget?.entry?.backup?.previous?.let { LocalIndex.installedVersionLabel(it) }
                    trimPanelText(previous?.let { localize("resourcify.pack.undo_version", it) }
                        ?: localize("resourcify.pack.undo_short"), (downloadTextW - 194).coerceAtLeast(56))
                }
                else -> localize("resourcify.download.replace")
            }
        }).onMousePressed { btn ->
            if (btn == 0) when (downloadState[0]) {
                DownloadPanelState.BROWSER -> localInstall(false)
                DownloadPanelState.DONE -> localInstall(true)
                DownloadPanelState.READY -> {
                    replacing = copies.getOrNull(copyIndex)
                    if (replacing != null) startDownload()
                }
                else -> Unit
            }
            btn == 0
        }
    val closeDownloadButton = SimpleButton()
        .top(downloadButtonTop).left(downloadInnerLeft)
        .size(50, 16)
        .sodiumButton(style)
        .overlay(IKey.str(localize("resourcify.screens.close")))
        .onMousePressed { btn ->
            if (btn == 0) {
                closeDownloadPanel()
                true
            } else false
        }
    closeButtonHolder[0] = closeDownloadButton
    val startDownloadButton = SimpleButton()
        .top(downloadButtonTop).left(downloadPanelLeft + downloadPanelW - DOWNLOAD_PANEL_PAD - 80)
        .size(80, 16)
        .sodiumButton(style)
        .overlay(IKey.dynamic {
            when (downloadState[0]) {
                DownloadPanelState.BROWSER -> localize("resourcify.download.open_browser")
                DownloadPanelState.FAILED, DownloadPanelState.CANCELLED -> localize("resourcify.download.retry")
                DownloadPanelState.READY -> localize(when {
                    copies.isNotEmpty() -> "resourcify.download.keep"
                    selectedDownloadVersion[0]?.let { compatibility(it) } == PackCompatibility.MATCH -> "resourcify.download.download"
                    else -> "resourcify.download.anyway"
                })
                else -> ""
            }
        })
        .onMousePressed { btn ->
            if (btn == 0) {
                startDownload()
                true
            } else false
        }
    downloadButtonHolder[0] = startDownloadButton
    val cancelDownloadButton = SimpleButton()
        .top(downloadButtonTop).left(downloadPanelLeft + downloadPanelW - DOWNLOAD_PANEL_PAD - 80)
        .size(80, 16)
        .sodiumButton(style)
        .overlay(IKey.str(localize("gui.cancel")))
        .onMousePressed { btn ->
            if (btn == 0) {
                cancelDownload()
                true
            } else false
        }
    cancelButtonHolder[0] = cancelDownloadButton
    val enableDownloadButton = SimpleButton()
        .top(downloadButtonTop).left(downloadInnerLeft + 56)
        .size(64, 16)
        .sodiumButton(style)
        .overlay(IKey.str(localize("resourcify.download.enable")))
        .onMousePressed { btn -> if (btn == 0) enableDownloaded() else false }
    enableButtonHolder[0] = enableDownloadButton
    val manageDownloadButton = SimpleButton()
        .top(downloadButtonTop).left(downloadPanelLeft + downloadPanelW - DOWNLOAD_PANEL_PAD - 128)
        .size(128, 16)
        .sodiumButton(style)
        .overlay(IKey.str(manageScreenLabel))
        .onMousePressed { btn -> if (btn == 0) openManageScreen() else false }
    manageButtonHolder[0] = manageDownloadButton
    downloadOverlay = Container()
        .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        .child(downloadBackdrop)
        .child(downloadPanelBackground)
        .child(
            TextWidget(IKey.str(localize("resourcify.download.title")).style(EnumChatFormatting.BOLD))
                .top(downloadPanelTop + DOWNLOAD_PANEL_PAD).left(downloadInnerLeft)
                .width(downloadTextW).height(12)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(
            TextWidget(IKey.dynamic {
                val name = selectedDownloadVersion[0]?.getName() ?: ""
                localize("resourcify.download.version", trimPanelText(name, downloadTextW - 48))
            })
                .top(downloadPanelTop + 30).left(downloadInnerLeft)
                .width(downloadTextW).height(10)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(
            TextWidget(IKey.dynamic {
                val fileName = selectedDownloadVersion[0]?.getFileName() ?: ""
                localize("resourcify.download.file", trimPanelText(fileName, downloadTextW - 30))
            })
                .top(downloadPanelTop + 42).left(downloadInnerLeft)
                .width(downloadTextW).height(10)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(
            TextWidget(IKey.dynamic {
                val version = selectedDownloadVersion[0]
                trimPanelText(localize("resourcify.download.size", formatFileSize(version?.getFileSize())) +
                    " - " + version?.getVersionType()?.localizedName.orEmpty() + " - " +
                    version?.let { localize(compatibility(it).label) }.orEmpty(), downloadTextW)
            })
                .top(downloadPanelTop + 54).left(downloadInnerLeft)
                .width(downloadTextW).height(10)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(
            TextWidget(IKey.dynamic {
                val version = selectedDownloadVersion[0]
                val tags = version?.getMinecraftVersions().orEmpty().joinToString(", ").ifBlank { "?" }
                trimPanelText(localize("resourcify.download.preference", Platform.getMcVersion(), tags), downloadTextW)
            })
                .top(downloadPanelTop + 66).left(downloadInnerLeft)
                .width(downloadTextW).height(10)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(
            TextWidget(IKey.str(localize("resourcify.updates.changelog")).style(EnumChatFormatting.BOLD))
                .top(downloadPanelTop + 82).left(downloadInnerLeft)
                .width(downloadTextW).height(10)
                .color(accent)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
        )
        .child(downloadChangelogList)
        .child(downloadStatusText)
        .child(chooseCopy)
        .child(extraAction)
        .child(downloadProgress)
        .child(closeDownloadButton)
        .child(startDownloadButton)
        .child(cancelDownloadButton)
        .child(enableDownloadButton)
        .child(manageDownloadButton)
        .child(
            KeyCatcherWidget {
                if (downloadState[0] != DownloadPanelState.DOWNLOADING) closeDownloadPanel()
            }
                .top(0).left(0).width(sr0.scaledWidth).height(sr0.scaledHeight)
        )
    downloadOverlay.setEnabled(false)
    updateDownloadWidgets()

    val galleryButton = SimpleButton()
        .top(GUTTER + 16)
        .left(galleryButtonLeft)
        .size(GALLERY_BUTTON_SIZE, GALLERY_BUTTON_SIZE)
        .sodiumIconButton(style)
        .overlay(CenteredTextureDrawable(PAINTING_TEXTURE, PAINTING_ICON_TEXTURE_SIZE, PAINTING_ICON_SIZE, xOffset = -0.5f))
        .hoverOverlay(
            CenteredTextureDrawable(
                PAINTING_TEXTURE,
                PAINTING_ICON_TEXTURE_SIZE,
                PAINTING_ICON_SIZE,
                xOffset = -0.5f,
                darkened = true,
            )
        )
        .onMousePressed { btn ->
            if (btn == 0) {
                openGallery()
                true
            } else false
        }
    galleryButton.tooltip().addLine(localize("resourcify.gallery.view"))

    val websiteButton = SimpleButton()
        .top(GUTTER + 16)
        .left(globeButtonLeft)
        .size(GALLERY_BUTTON_SIZE, GALLERY_BUTTON_SIZE)
        .sodiumIconButton(style)
        .overlay(CenteredTextureDrawable(GLOBE_TEXTURE, GLOBE_ICON_TEXTURE_SIZE, GLOBE_ICON_SIZE))
        .hoverOverlay(CenteredTextureDrawable(GLOBE_TEXTURE, GLOBE_ICON_TEXTURE_SIZE, GLOBE_ICON_SIZE, darkened = true))
        .onMousePressed { btn ->
            if (btn == 0) {
                UrlOpener.openLinkPrompted(project.getBrowserUrl(), Minecraft.getMinecraft().currentScreen)
                true
            } else false
        }
    websiteButton.tooltip().addLine(localize("resourcify.project.open_page"))

    val closeButton = SimpleButton()
        .top(CLOSE_BUTTON_TOP).right(CLOSE_BUTTON_RIGHT).size(CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE)
        .disableThemeBackground(true)
        .disableHoverThemeBackground(true)
        .overlay(CloseButtonDrawable(false))
        .hoverOverlay(CloseButtonDrawable(true))
        .onMousePressed { btn ->
            if (btn == 0) {
                closeLikeEscape("project-close-button:${project.getId()}")
                true
            } else false
        }
    closeButton.tooltip().addLine(localize("resourcify.screens.back"))

    val versionsHeader = TextWidget(IKey.str(localize("resourcify.project.versions")).style(EnumChatFormatting.BOLD))
        .top(bodyTop).left(verColLeft).width(verColW).height(14)
        .color(accent)
        .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    // The dropdown's open popup paints from inside the holder; reserve a
    // 32px-tall slot (label + button) before the version list, then push the
    // list down. Popup floats over the list via z-order (last child below).
    versionFilterHolder
        .top(bodyTop + 18).left(verColLeft).width(verColW).height(28)
    versionsList
        .top(bodyTop + 50).left(verColLeft).width(verColW).bottom(GUTTER)
        .sodiumTransparent()

    (context.screen as ResourcifyScreen).dismissPopup = {
        when {
            downloadOverlay.isEnabled -> { closeDownloadPanel(); true }
            galleryOverlay.isEnabled -> { galleryOverlay.setEnabled(false); true }
            filterPopup?.isEnabled == true -> { filterPopup.setEnabled(false); true }
            else -> false
        }
    }
    loadVersions()
    loadDescription()

    VintageResourcify.LOG.info(
        "ProjectScreen lambda exit: building panel projectIcon={}",
        Integer.toHexString(System.identityHashCode(projectIcon)),
    )
    ModularPanel.defaultPanel("vintage-resourcify-project")
        .full()
        .sodiumSurface(style.screenScrim)
        .child(projectIcon)
        .child(header)
        .child(authorLine)
        .child(installedLabel)
        .child(quickInstall)
        .child(summaryList)
        .child(descriptionList)
        .child(galleryButton)
        .child(websiteButton)
        .child(closeButton)
        .child(versionsHeader)
        .child(versionsList)
        // Last child so the dropdown popup paints over versionsList rather
        // than being clipped behind it.
        .child(versionFilterHolder)
        .child(galleryOverlay)
        .child(downloadOverlay)
})
