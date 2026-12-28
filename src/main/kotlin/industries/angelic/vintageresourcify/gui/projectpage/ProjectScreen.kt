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

import com.cleanroommc.modularui.api.IMuiScreen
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
import com.cleanroommc.modularui.widgets.TextWidget
import com.cleanroommc.modularui.widget.ParentWidget
import com.cleanroommc.modularui.widget.Widget
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.gui.CloseButtonDrawable
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_RIGHT
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_SIZE
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_TOP
import industries.angelic.vintageresourcify.gui.SingleLineText
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.gui.ResourcifyScreen
import industries.angelic.vintageresourcify.gui.closeLikeEscape
import industries.angelic.vintageresourcify.gui.sodiumButton
import industries.angelic.vintageresourcify.gui.sodiumTab
import industries.angelic.vintageresourcify.gui.sodiumIconButton
import industries.angelic.vintageresourcify.gui.SodiumList
import industries.angelic.vintageresourcify.gui.ChoiceMenu
import industries.angelic.vintageresourcify.gui.VERSION_SELECTOR_WIDTH
import industries.angelic.vintageresourcify.gui.SELECTOR_HEIGHT
import industries.angelic.vintageresourcify.gui.selectorText
import industries.angelic.vintageresourcify.gui.PopupPanel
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
import industries.angelic.vintageresourcify.util.ClientGuiTasks
import industries.angelic.vintageresourcify.util.PackHostCompat
import industries.angelic.vintageresourcify.util.DownloadManager
import industries.angelic.vintageresourcify.util.DownloadResolver
import industries.angelic.vintageresourcify.util.DownloadResult
import industries.angelic.vintageresourcify.util.InstalledPackLookup
import industries.angelic.vintageresourcify.util.LocalIndex
import industries.angelic.angellib.util.FileUtil
import industries.angelic.vintageresourcify.gui.compactTags
import industries.angelic.vintageresourcify.gui.releaseDay
import industries.angelic.vintageresourcify.gui.releaseSummary
import industries.angelic.vintageresourcify.gui.releaseTitle
import industries.angelic.vintageresourcify.gui.pack.DeletePackPrompt
import industries.angelic.vintageresourcify.gui.pack.PackOverlayRenderer
import industries.angelic.vintageresourcify.gui.pack.PackScreensAddition
import industries.angelic.vintageresourcify.util.PackReplacement
import industries.angelic.vintageresourcify.util.PackFiles
import industries.angelic.vintageresourcify.util.Utils
import industries.angelic.vintageresourcify.util.PackCompatibility
import industries.angelic.vintageresourcify.util.MarkdownRenderer
import industries.angelic.vintageresourcify.util.MarkdownThemes
import industries.angelic.vintageresourcify.config.Config
import industries.angelic.vintageresourcify.util.ResourcifySounds
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import industries.angelic.vintageresourcify.util.UrlOpener
import industries.angelic.vintageresourcify.util.ImageSize
import industries.angelic.vintageresourcify.util.RemoteImage
import industries.angelic.vintageresourcify.util.localize
import industries.angelic.vintageresourcify.util.toURL
import org.commonmark.node.Node
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.gui.GuiScreenResourcePacks
import net.minecraft.client.gui.ScaledResolution
import net.minecraft.util.ResourceLocation
import net.minecraft.util.EnumChatFormatting
import org.lwjgl.opengl.GL11
import java.io.File
import java.net.URL
import java.util.concurrent.CompletableFuture
import industries.angelic.vintageresourcify.util.providerRequest
import industries.angelic.vintageresourcify.util.supplyAsync

private class SimpleButton : ButtonWidget<SimpleButton>()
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
    private val dismiss: () -> Unit,
) : Widget<GalleryImageWidget>(), Interactable {
    private var requestedUrl: URL? = null
    private val image = RemoteImage(this, ImageSize.GALLERY)

    fun clear() {
        requestedUrl = null
        image.clear()
    }

    override fun dispose() {
        clear()
        super.dispose()
    }

    fun show(url: URL?) {
        if (url != null && url.toExternalForm() == requestedUrl?.toExternalForm() && !image.failed) return
        clear()
        requestedUrl = url
        if (url == null) {
            setStatus(localize("resourcify.gallery.invalid_image"))
            return
        }
        setStatus(localize("resourcify.gallery.loading_image"))
    }

    override fun onMousePressed(mouseButton: Int): Interactable.Result {
        if (mouseButton != 0 && mouseButton != 1) return Interactable.Result.IGNORE
        val bounds = renderedImageBounds()
        if (bounds == null || context.mouseX !in bounds.x until bounds.x + bounds.width ||
            context.mouseY !in bounds.y until bounds.y + bounds.height) dismiss()
        return Interactable.Result.SUCCESS
    }

    override fun draw(context: ModularGuiContext, widgetTheme: WidgetThemeEntry<*>) {
        image.request(requestedUrl ?: return) {
            setStatus(if (image.failed) localize("resourcify.gallery.failed_image") else null)
        }
        val bounds = renderedImageBounds() ?: return
        image.draw(bounds.x, bounds.y, bounds.width, bounds.height)
    }

    private fun renderedImageBounds(): ImageBounds? {
        val w = image.width
        val h = image.height
        if (w <= 0 || h <= 0) return null
        val areaW = getArea().width.coerceAtLeast(1)
        val areaH = getArea().height.coerceAtLeast(1)
        val marginX = minOf(GALLERY_OVERLAY_MARGIN + GALLERY_ARROW_SIZE + GALLERY_ARROW_GAP, areaW / 4)
        val marginY = minOf(GALLERY_OVERLAY_MARGIN, areaH / 4)
        val scale = minOf((areaW - 2 * marginX).toFloat() / w, (areaH - 2 * marginY).toFloat() / h)
        val drawW = (w * scale).toInt().coerceAtLeast(1)
        val drawH = (h * scale).toInt().coerceAtLeast(1)
        return ImageBounds((areaW - drawW) / 2, (areaH - drawH) / 2, drawW, drawH)
    }

    private data class ImageBounds(val x: Int, val y: Int, val width: Int, val height: Int)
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

// Layout constants live here so the column edges line up across the header,
// summary, body. Values are in GUI-scaled pixels.
private const val GUTTER = 10
private const val DESC_PAD = 6
private const val GALLERY_BUTTON_SIZE = 20
private const val GALLERY_BUTTON_GAP = 4
private const val PAINTING_ICON_TEXTURE_SIZE = 16
private const val PAINTING_ICON_SIZE = 20
private const val GLOBE_ICON_TEXTURE_SIZE = 10
private const val GLOBE_ICON_SIZE = 16
private const val GALLERY_OVERLAY_MARGIN = 24
private const val GALLERY_ARROW_SIZE = 32
private const val GALLERY_ARROW_GAP = 8
private const val DOWNLOAD_PANEL_PAD = 10
private val PAINTING_TEXTURE = ResourceLocation("textures/items/painting.png")
private val GLOBE_TEXTURE = ResourceLocation(VintageResourcify.MODID, "globe.png")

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
    val mainPanel = ModularPanel.defaultPanel("vintage-resourcify-project")
    var widenedFrom: String? = null
    var quickVersion: IVersion? = null
    val quickDownload = SimpleButton()
    VintageResourcify.LOG.info("ProjectScreen lambda entry: project={}", project.getId())
    val style = ResourcifyStyle.palette
    val choices = ChoiceMenu(mainPanel, style)
    val markdown = MarkdownThemes.named(Config.instance.markdownTheme)
    val lightMarkdown = markdown === MarkdownThemes.LIGHT
    val markdownText = markdown.text or 0xFF000000.toInt()
    val descBackground = if (lightMarkdown) style.lightPaper else style.panel
    val rowBackground = style.rowIdle

    val descriptionList = SodiumList()
        .sodiumTransparent()
        .child(TextWidget(IKey.str(localize("resourcify.project.loading_description"))).color(markdownText))
    val versionsList = SodiumList().sodiumTransparent()
    val versionFilterHolder = Container()
        .sodiumTransparent()
    val selectedMcVersion = arrayOf<String?>(initialMcVersion)
    val allVersions = arrayOf<List<IVersion>>(emptyList())
    var projectStatus = ""
    val refreshVersionsHolder = arrayOf<(() -> Unit)?>(null)

    val client = Minecraft.getMinecraft()
    val initial = ScaledResolution(client, client.displayWidth, client.displayHeight)
    var layout = ProjectLayout(initial.scaledWidth, initial.scaledHeight)
    var downloadTextW = layout.textWidth
    var descTextW = layout.descriptionWidth - DESC_PAD * 2 - 8
    var descriptionSource: Node? = null
    var notesSource: Node? = null
    val isShader = type == ProjectType.IRIS_SHADER || type == ProjectType.OPTIFINE_SHADER
    val canManagePacks = !isShader || ShaderGuiHelper.isPresent()
    val manageScreenLabel = if (isShader) {
        localize("resourcify.download.go_to_shaders")
    } else {
        localize("resourcify.download.go_to_resource_packs")
    }

    lateinit var downloadChangelogList: SodiumList
    val selectedDownloadVersion = arrayOf<IVersion?>(null)
    val downloadState = arrayOf(DownloadPanelState.READY)
    val downloadPanel = PopupPanel(mainPanel, "resourcify-download") {
        downloadState[0] != DownloadPanelState.DOWNLOADING
    }
    var downloadStatus = ""
    var inlineStatus = false
    val downloadUrl = arrayOf<URL?>(null)
    val downloadedFile = arrayOf<File?>(null)
    val browserDownloadUrl = arrayOf<URL?>(null)
    var downloadRequestToken = 0
    var resolutionFuture: CompletableFuture<*>? = null
    var transfer: CompletableFuture<DownloadResult>? = null
    lateinit var updateDownloadWidgets: () -> Unit

    var copies = CopySelection(emptyList())
    // Remember only explicit choices, so inspecting a different release
    // doesn't silently redirect a subsequent replacement to the first ZIP.
    var chosenFile: File? = null
    fun projectFiles() = InstalledPackLookup.projectFiles(type, packsFolder, platformId, project.getId())
    var replacing: InstalledPackLookup.Install? = null
    val extraAction = SimpleButton()
    val chooseCopy = SimpleButton()

    fun setDownloadState(state: DownloadPanelState, status: String, inline: Boolean = false) {
        inlineStatus = inline
        downloadState[0] = state
        downloadStatus = status
        updateDownloadWidgets()
    }

    fun currentDownloadProgress(): Float {
        val url = downloadUrl[0] ?: return 0f
        return DownloadManager.getProgress(url) ?: 0f
    }

    fun trimPanelText(text: String, width: Int): String {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return text
        if (fr.getStringWidth(text) <= width) return text
        return fr.trimStringToWidth(text, width - fr.getStringWidth("...")) + "..."
    }

    fun compatibility(version: IVersion) = PackCompatibility.assess(type, version)

    fun showPackState(file: File) {
        downloadedFile[0] = file
        if (isShader && canManagePacks && !ShaderGuiHelper.canSelect(file)) {
            setDownloadState(DownloadPanelState.DONE, localize("resourcify.download.shadowed"))
            return
        }
        val active = InstalledPackLookup.enabled(type, file)
        val label = if (active) "resourcify.download.enabled" else "resourcify.version.downloaded"
        setDownloadState(DownloadPanelState.DONE, localize(label), inline = true)
    }

    fun showExistingCopy(version: IVersion, preferred: File? = null): Boolean {
        val files = projectFiles()
        val matches = InstalledPackLookup.matching(files, platformId, version)
        val desired = preferred?.absoluteFile ?: chosenFile
        val copy = matches.firstOrNull { it.file.absoluteFile == desired }
            ?: matches.firstOrNull { InstalledPackLookup.enabled(type, it.file) }
            ?: matches.firstOrNull()
        if (copy == null) {
            val candidates = if (preferred == null) files else emptyList()
            copies = CopySelection(candidates, candidates.firstOrNull { it.file.absoluteFile == desired })
            return false
        }
        copies = CopySelection(matches, copy)
        showPackState(copy.file)
        return true
    }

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
                    copies = CopySelection(emptyList())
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
                if (!showExistingCopy(version, target)) showPackState(target)
                PackScreensAddition.packChangedInBrowser(type, target)
                refreshVersionsHolder[0]?.invoke()
                ResourcifySounds.downloadComplete()
            }
        }
    }

    // Called on a worker. The request token also covers picking and validating a ZIP.
    fun finishInstall(version: IVersion, target: File, token: Int, stage: File, result: DownloadResult?,
                      failure: Throwable?, replace: InstalledPackLookup.Install?) {
        var sha: String? = null
        var prepared: PackReplacement? = null
        val error = if (failure == null && result == DownloadResult.SUCCESS) runCatching {
            if (replace != null) {
                prepared = PackReplacement.prepare(replace.folder, replace.file, replace.entry, stage, type, version)
            } else {
                PackFiles.validate(stage, type)
                sha = checkNotNull(Utils.getSha1(stage))
            }
        }.exceptionOrNull() else failure
        Minecraft.getMinecraft().func_152344_a publish@{
            val replacement = prepared
            try {
                if (token != downloadRequestToken || !downloadPanel.isOpen) {
                    replacement?.discard()
                    return@publish
                }
                if (error != null || result != DownloadResult.SUCCESS) {
                    if (browserDownloadUrl[0] != null) setDownloadState(DownloadPanelState.BROWSER,
                        localize((error as? PackFiles.Invalid)?.reason ?: "resourcify.download.browser_required"))
                    else completeDownload(version, target, result, error)
                } else if (replacement != null && replace != null) {
                    Platform.applyReplacements(listOf(replacement), isShader)
                    PackScreensAddition.packChangedInBrowser(type, replace.file)
                    if (!showExistingCopy(version, replace.file)) showPackState(replace.file)
                    refreshVersionsHolder[0]?.invoke()
                    ResourcifySounds.downloadComplete()
                } else {
                    val install = PackFiles.install(stage, target, sha)
                    completeDownload(version, install.file, result, null, install.duplicate, sha)
                }
            } catch (e: Exception) {
                replacement?.discard()
                VintageResourcify.LOG.warn("Could not publish pack", e)
                setDownloadState(DownloadPanelState.FAILED,
                    localize("resourcify.pack.activation_failed"))
            } finally {
                stage.delete()
            }
        }
    }

    fun importDownloadedZip() {
        val version = selectedDownloadVersion[0] ?: return
        val replace = replacing
        val target = replace?.file ?: downloadedFile[0] ?: return
        val token = ++downloadRequestToken
        downloadUrl[0] = null
        setDownloadState(DownloadPanelState.DOWNLOADING, localize("resourcify.download.pick"))
        CompletableFuture.runAsync {
            val stage = try { PackFiles.stage(target.parentFile) } catch (_: Exception) {
                Minecraft.getMinecraft().func_152344_a {
                    if (token == downloadRequestToken && downloadPanel.isOpen) setDownloadState(DownloadPanelState.BROWSER,
                        localize("resourcify.download.failed"))
                }
                return@runAsync
            }
            val error = runCatching {
                val picked = FileUtil.pickFile(localize("resourcify.download.pick"), FileUtil.getDefaultFileSelectionDirectory(), "zip")
                val source = picked.file ?: throw PackFiles.Invalid(if (picked.status == FileUtil.FilePickerResult.Status.CANCELLED)
                    "resourcify.download.browser_required" else "resourcify.pack.file_picker_failed")
                PackFiles.copyDownloadedZip(source, stage, version)
            }.exceptionOrNull()
            finishInstall(version, target, token, stage, DownloadResult.SUCCESS, error, replace)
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
        if (showExistingCopy(version)) return
        val replace = replacing
        if (replace != null && replace !in copies.files) {
            setDownloadState(DownloadPanelState.FAILED, localize("resourcify.pack.changed"))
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
        downloadUrl[0] = null
        downloadedFile[0] = target
        setDownloadState(DownloadPanelState.DOWNLOADING, localize("resourcify.download.resolving"))
        resolutionFuture = DownloadResolver.resolve(platformId, version).whenComplete { resolved, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (token != downloadRequestToken || !downloadPanel.isOpen) return@func_152344_a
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
                    val request = DownloadManager.downloadResolved(platformId, stage, resolved)
                    transfer = request
                    request.whenCompleteAsync { result, failure ->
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
        transfer?.let { DownloadManager.cancelDownload(it) }
        transfer = null
        val returnState = when {
            browserDownloadUrl[0] != null -> DownloadPanelState.BROWSER
            else -> DownloadPanelState.CANCELLED
        }
        setDownloadState(returnState, localize("resourcify.download.cancelled"))
    }

    fun enableDownloaded(): Boolean {
        val file = downloadedFile[0] ?: return true
        val selected = copies.selected
        if (!file.isFile || selected != null && selected !in projectFiles()) {
            setDownloadState(DownloadPanelState.DONE, localize("resourcify.pack.changed"))
            return true
        }
        val enabled = runCatching {
            if (isShader) ShaderGuiHelper.enableShaderPack(file) else Platform.enableResourcePack(file)
        }.onFailure { VintageResourcify.LOG.warn("Could not enable {}", file, it) }.getOrDefault(false)
        if (enabled && !isShader) PackHostCompat.enable(sourceParent, file)
        if (enabled) {
            InstalledPackLookup.revision++
            refreshVersionsHolder[0]?.invoke()
            showPackState(file)
        } else {
            setDownloadState(DownloadPanelState.DONE, localize("resourcify.download.enable_failed"))
        }
        return true
    }

    fun openManageScreen(): Boolean {
        val from = client.currentScreen
        ClientGuiTasks.runNextClientTick {
            if (client.currentScreen !== from || !downloadPanel.isOpen) return@runNextClientTick
            // Reuse the host that opened the browser to preserve pending edits, filter and scroll.
            val original = generateSequence(context.parentScreen) { (it as? IMuiScreen)?.screen?.context?.parentScreen }
                .take(8).firstOrNull {
                    if (isShader) ShaderGuiHelper.isShaderPackScreen(it)
                    else it is GuiScreenResourcePacks || PackHostCompat.isScreen(it)
                }
            when {
                original != null -> {
                    client.displayGuiScreen(original)
                    if (PackHostCompat.isScreen(original)) PackHostCompat.refreshCurrent()
                }
                isShader -> if (!ShaderGuiHelper.openShaderPackScreen(sourceParent)) client.displayGuiScreen(sourceParent)
                PackHostCompat.isScreen(sourceParent) -> {
                    client.displayGuiScreen(sourceParent)
                    PackHostCompat.refreshCurrent()
                }
                else -> client.displayGuiScreen(GuiScreenResourcePacks(sourceParent))
            }
        }
        return true
    }

    fun renderMarkdown(list: SodiumList, source: Node, width: Int) {
        val widgets = try {
            MarkdownRenderer.render(source, width)
        } catch (error: Exception) {
            VintageResourcify.LOG.warn("Failed to layout project markdown", error)
            val key = if (list === descriptionList) "resourcify.project.failed_description" else "resourcify.project.failed_changelog"
            listOf(TextWidget(IKey.str(localize(key))).color(markdownText))
        }
        list.removeAll()
        widgets.forEach { list.child(it) }
        if (list.isValid) list.scheduleResize()
    }

    var changelogRequest = 0
    // Even a cache hit can contain a long README. Keep parsing off the render thread.
    fun loadMarkdown(fetch: () -> CompletableFuture<String>): CompletableFuture<Node?> =
        providerRequest(fetch).thenCompose { text ->
            supplyAsync { text?.takeUnless { it.isBlank() }?.let(MarkdownRenderer::parse) }
        }

    fun loadChangelog(version: IVersion) {
        val request = ++changelogRequest
        notesSource = null
        downloadChangelogList.removeAll()
        downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.loading_changelog"))).color(markdownText))
        loadMarkdown(version::getChangeLog).whenComplete { document, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (request != changelogRequest || !downloadPanel.isOpen) return@func_152344_a
                downloadChangelogList.removeAll()
                if (error != null) {
                    downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.failed_changelog"))).color(markdownText))
                    return@func_152344_a
                }
                if (document == null) {
                    downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.no_changelog"))).color(markdownText))
                    return@func_152344_a
                }
                try {
                    notesSource = document
                    renderMarkdown(downloadChangelogList, document, downloadTextW - 8 - ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH)
                } catch (error: Exception) {
                    VintageResourcify.LOG.warn("Failed to parse changelog", error)
                    downloadChangelogList.child(TextWidget(IKey.str(localize("resourcify.project.failed_changelog"))).color(markdownText))
                }
            }
        }
    }

    fun openDownloadPanel(version: IVersion) {
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) return
        transfer = null
        replacing = null
        browserDownloadUrl[0] = null
        selectedDownloadVersion[0] = version
        downloadUrl[0] = null
        downloadedFile[0] = null
        if (!showExistingCopy(version)) setDownloadState(DownloadPanelState.READY, "")
        downloadPanel.show()
        downloadChangelogList.scrollArea.scrollY?.scrollTo(downloadChangelogList.scrollArea, 0)
        loadChangelog(version)
    }

    fun renderVersions() {
        versionsList.removeAll()
        val files = projectFiles()
        projectStatus = InstalledPackLookup.status(type, files)
        val selected = selectedMcVersion[0]
        val matching = if (selected == null) allVersions[0]
        else allVersions[0].filter { it.getMinecraftVersions().contains(selected) }
        quickVersion = if (files.isEmpty() && DistributionPolicy.canDownloadFrom(platformId))
            matching.filter { it.getProjectId() == project.getId() && compatibility(it) == PackCompatibility.MATCH }
                .maxByOrNull { runCatching { java.time.Instant.parse(it.getReleaseDate()) }.getOrDefault(java.time.Instant.MIN) }
        else null
        quickDownload.setEnabled(quickVersion != null)
        widenedFrom?.let {
            versionsList.child(TextWidget(IKey.str(localize("resourcify.project.show_all", it))).widthRel(1f).color(0xFFFFC266.toInt()))
        }
        if (matching.isEmpty()) {
            val label = if (selected == null) {
                localize("resourcify.project.no_versions")
            } else {
                localize("resourcify.project.no_versions_for", selected)
            }
            versionsList.child(TextWidget(IKey.str(label)).color(style.textPrimary))
            return
        }
        val buttonW = (client.fontRenderer.getStringWidth(localize("resourcify.download.download")) + 10).coerceIn(56, 84)
        val buttonRightInset = 6
        val nameLeft = 8
        matching.forEach { version: IVersion ->
            val review = compatibility(version)
            val matches = InstalledPackLookup.matching(files, platformId, version)
            val installed = matches.isNotEmpty()
            val displayName = version.getVersionNumber()?.takeIf { it.isNotBlank() } ?: version.getName()
            val nameWidget = SingleLineText(displayName)
                .left(nameLeft).right(buttonW + buttonRightInset + 4).top(3).height(12)
                .color(style.textPrimary)
            val date = releaseDay(version.getReleaseDate())
            val channel = version.getVersionType().localizedName
            val summary = when {
                installed -> InstalledPackLookup.status(type, matches)
                review != PackCompatibility.MATCH -> localize(review.label)
                else -> channel
            }
            val meta = SingleLineText(summary).left(nameLeft).right(buttonRightInset + if (date == null) 0 else 64).top(19).height(11)
                .color(if (installed) style.accent else if (review == PackCompatibility.MATCH) style.textSecondary else 0xFFFFC266.toInt())
            val published = SingleLineText(date.orEmpty()).right(buttonRightInset).width(60).top(19).height(11)
                .alignment(com.cleanroommc.modularui.utils.Alignment.CenterRight).color(style.textSecondary)
            for (line in listOf(nameWidget, meta, published)) {
                if (version.getName() != displayName) line.tooltip().addLine(trimPanelText(version.getName(), 210))
                line.tooltip().addLine(releaseSummary(channel, version.getFileSize()))
                line.tooltip().addLine(localize(review.label))
            }
            val row = Container()
                .widthRel(1f).height(32).margin(0, 0, 0, 3)
                .sodiumSurface(rowBackground)
                .child(nameWidget)
                .child(meta)
                .child(published)
                .child(
                    SimpleButton()
                        .size(buttonW, 16).right(buttonRightInset).top(3)
                        .sodiumButton(style)
                        .overlay(IKey.str(localize(if (installed) "resourcify.version.manage" else "resourcify.download.download")))
                        .onMousePressed { btn ->
                            if (btn == 0) {
                                openDownloadPanel(version)
                                true
                            } else false
                        }
                )
            versionsList.child(row)
        }
    }
    refreshVersionsHolder[0] = ::renderVersions

    fun loadVersions() {
        versionsList.removeAll()
        versionsList.child(TextWidget(IKey.str(localize("resourcify.project.loading_versions"))).color(style.textPrimary))
        providerRequest(project::getVersions).whenComplete { versions, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (error != null || versions == null) {
                    VintageResourcify.LOG.warn("Failed to load versions for project {}", project.getId(), error)
                    versionsList.removeAll()
                    versionsList.child(TextWidget(IKey.str(localize("resourcify.project.failed_versions"))).color(style.textPrimary))
                    versionsList.child(SimpleButton().widthRel(1f).height(18).sodiumButton(style)
                        .overlay(IKey.str(localize("resourcify.download.retry")))
                        .onMousePressed { b -> if (b == 0) { loadVersions(); true } else false })
                    return@func_152344_a
                }
                allVersions[0] = versions
                val mcVersions = versions.flatMap { it.getMinecraftVersions() }.toSet()
                // If the browse-screen MC version isn't among the project's
                // supported versions, default to "Any" so the user can still
                // see the version list instead of an empty pane.
                if (selectedMcVersion[0] != null && selectedMcVersion[0] !in mcVersions) {
                    widenedFrom = selectedMcVersion[0]
                    selectedMcVersion[0] = null
                }

                versionFilterHolder.removeAll()
                val button = choices.versionSelector(mcVersions.associateWith { it }, { selectedMcVersion[0] }) { id ->
                    widenedFrom = null
                    selectedMcVersion[0] = id
                    renderVersions()
                }.top(0).left(0)
                versionFilterHolder.child(button)
                renderVersions()
            }
        }
    }

    fun loadDescription() {
        loadMarkdown(project::getDescription).whenComplete { document, error ->
            Minecraft.getMinecraft().func_152344_a {
                descriptionList.removeAll()
                if (error != null) {
                    VintageResourcify.LOG.warn("Failed to load description for project {}", project.getId(), error)
                    descriptionList.child(TextWidget(IKey.str(localize("resourcify.project.failed_description"))).color(markdownText))
                } else if (document == null) {
                    VintageResourcify.LOG.info("Project {} returned an empty description", project.getId())
                    descriptionList.child(TextWidget(IKey.str(localize("resourcify.project.no_description"))).color(markdownText))
                } else {
                    try {
                        descriptionSource = document
                        renderMarkdown(descriptionList, document, descTextW)
                    } catch (t: Throwable) {
                        VintageResourcify.LOG.error("Failed to render description for project {}", project.getId(), t)
                        descriptionList.child(
                            TextWidget(IKey.str(localize("resourcify.project.failed_description"))).color(markdownText)
                        )
                    }
                }

                if (descriptionList.isValid) descriptionList.scheduleResize()
            }
        }
    }

    val iconSize = 40
    val projectIcon = AsyncIcon(project.getIconUrl(), iconSize).top(GUTTER)
    val authorText = localize(
        "resourcify.browse.project_stats",
        project.getAuthor(),
        project.getDownloads().formatCompact(),
    )
    val hasGallery = project.hasGallery()
    projectStatus = InstalledPackLookup.status(type, InstalledPackLookup.projectFiles(type, packsFolder, platformId, project.getId()))
    val header = SingleLineText(project.getName(), bold = true)
        .scale(1.5f).top(GUTTER).height(14).color(style.textPrimary)
    header.tooltip().addLine(project.getName())
    val authorLine = SingleLineText(authorText).top(26).height(11).color(style.textSecondary)
    val installedLabel = TextWidget(IKey.dynamic { projectStatus }).top(36).height(14).color(style.accent)
    quickDownload.top(34).height(18).sodiumButton(style)
        .overlay(IKey.dynamic {
            val version = quickVersion
            trimPanelText(localize("resourcify.project.quick", version?.getVersionNumber()?.takeIf { it.isNotBlank() } ?: version?.getName().orEmpty()), layout.quickWidth - 8)
        }).onMousePressed { btn ->
            if (btn == 0) quickVersion?.let(::openDownloadPanel)
            btn == 0
        }
    quickDownload.setEnabled(false)
    val summaryList = SodiumList().top(38).height(27)
        .sodiumTransparent()
        .child(
            TextWidget(IKey.str(project.getSummary().take(2048)))
                .widthRel(1f)
                .color(style.textPrimary)
                .alignment(com.cleanroommc.modularui.utils.Alignment.TopLeft)
        )

    val bodyTop = 70
    descriptionList.bottom(GUTTER)
        .sodiumSurface(descBackground)
        .padding(DESC_PAD, DESC_PAD, DESC_PAD, DESC_PAD)

    val galleryMessage = arrayOf<String?>(null)
    val galleryStatusHolder = arrayOf<IWidget?>(null)
    fun setGalleryMessage(message: String?) {
        galleryMessage[0] = message
        galleryStatusHolder[0]?.setEnabled(message != null)
    }

    val galleryPanel = PopupPanel(mainPanel, "resourcify-gallery")
    val galleryImage = GalleryImageWidget(::setGalleryMessage, galleryPanel::dismiss).full()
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
        providerRequest(project::getGalleryImages).whenComplete { images, error ->
            Minecraft.getMinecraft().func_152344_a {
                galleryLoading = false
                if (!galleryPanel.isOpen) return@func_152344_a
                if (error != null || images == null) {
                    VintageResourcify.LOG.warn("Failed to load gallery for {}", project.getId(), error)
                    setGalleryMessage(localize("resourcify.gallery.failed"))
                    return@func_152344_a
                }
                galleryImages[0] = images
                showGalleryImage(0)
            }
        }
    }

    fun openGallery() {
        galleryPanel.show()
        val images = galleryImages[0]
        if (images != null) {
            showGalleryImage(galleryIndex[0])
        } else {
            loadGalleryImages()
        }
    }

    fun moveGallery(delta: Int): Boolean {
        val images = galleryImages[0].orEmpty()
        if (images.size < 2) return true
        showGalleryImage(galleryIndex[0] + delta)
        return true
    }

    galleryPanel.wheelAction = { moveGallery(it) }
    val galleryStatus = TextWidget(IKey.dynamic { galleryMessage[0] ?: "" })
        .topRel(0.5f, 0, 0.5f).left(0)
        .widthRel(1f).height(10)
        .color(style.textPrimary)
        .alignment(com.cleanroommc.modularui.utils.Alignment.Center)
    galleryStatus.setEnabled(false)
    galleryStatusHolder[0] = galleryStatus
    val galleryLeft = SimpleButton()
        .topRel(0.5f, 0, 0.5f)
        .left(GALLERY_OVERLAY_MARGIN)
        .size(GALLERY_ARROW_SIZE, GALLERY_ARROW_SIZE)
        .setEnabledIf { galleryImages[0].orEmpty().size > 1 }
        .sodiumIconButton(style)
        .overlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.LEFT, false))
        .hoverOverlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.LEFT, true))
        .onMousePressed { btn -> if (btn == 0) moveGallery(-1) else false }
    galleryLeft.tooltip().addLine(localize("resourcify.gallery.previous"))
    val galleryRight = SimpleButton()
        .topRel(0.5f, 0, 0.5f)
        .right(GALLERY_OVERLAY_MARGIN)
        .size(GALLERY_ARROW_SIZE, GALLERY_ARROW_SIZE)
        .setEnabledIf { galleryImages[0].orEmpty().size > 1 }
        .sodiumIconButton(style)
        .overlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.RIGHT, false))
        .hoverOverlay(ResourcePackArrowDrawable(ResourcePackArrowDrawable.Direction.RIGHT, true))
        .onMousePressed { btn -> if (btn == 0) moveGallery(1) else false }
    galleryRight.tooltip().addLine(localize("resourcify.gallery.next"))
    val galleryClose = SimpleButton()
        .top(CLOSE_BUTTON_TOP).right(CLOSE_BUTTON_RIGHT).size(CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE)
        .sodiumTransparent()
        .overlay(CloseButtonDrawable(false))
        .hoverOverlay(CloseButtonDrawable(true))
        .onMousePressed { btn ->
            if (btn == 0) galleryPanel.dismiss()
            true
        }
    galleryClose.tooltip().addLine(localize("resourcify.screens.close"))
    galleryPanel.full().sodiumSurface(style.overlayScrimStrong).onCloseAction(galleryImage::clear)
        .child(galleryImage)
        .child(galleryStatus)
        .child(galleryLeft)
        .child(galleryRight)
        .child(galleryClose)

    val downloadInnerLeft = DOWNLOAD_PANEL_PAD
    downloadChangelogList = SodiumList()
        .top(layout.notesTop).left(downloadInnerLeft).right(downloadInnerLeft)
        .sodiumSurface(if (lightMarkdown) style.lightPaper else style.panelInset)
        .padding(4, 4, 4, 4)
    downloadPanel.scrollArea = downloadChangelogList.scrollArea
    val downloadProgress = DownloadProgressBar(style, ::currentDownloadProgress)
        .bottom(33).left(downloadInnerLeft).right(downloadInnerLeft).height(5)
    var downloadStatusWidth = downloadTextW
    val downloadStatusText = TextWidget(IKey.dynamic {
        val progress = (currentDownloadProgress() * 100f).toInt().coerceIn(0, 100)
        if (downloadState[0] == DownloadPanelState.DOWNLOADING) trimPanelText("${downloadStatus} ($progress%)", downloadTextW)
        else if (downloadState[0] == DownloadPanelState.READY && copies.files.size == 1)
            trimPanelText(localize("resourcify.download.replace_target", copies.files.single().entry.fileName), downloadTextW)
        else if (downloadState[0] == DownloadPanelState.READY && copies.files.size > 1) ""
        else trimPanelText(downloadStatus, if (inlineStatus) downloadStatusWidth else downloadTextW)
    })
        .bottom(43).left(downloadInnerLeft).right(downloadInnerLeft).height(10)
        .color(style.textPrimary)
        .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    downloadStatusText.tooltip().addLine(IKey.dynamic {
        if (downloadState[0] == DownloadPanelState.READY) copies.selected?.file?.absolutePath.orEmpty() else downloadStatus
    })
    chooseCopy.bottom(34).left(downloadInnerLeft).right(downloadInnerLeft).height(18)
        .sodiumButton(style)
        .overlay(IKey.dynamic {
            val selected = copies.selected ?: return@dynamic ""
            selectorText(localize("resourcify.download.replace_target", copies.label(selected)), downloadTextW)
        }).onMousePressed { btn ->
            if (btn == 0) copies.selected?.let { selected ->
                choices.show(chooseCopy, copies.files, selected, copies::label) { copy ->
                    copies.select(copy)
                    chosenFile = copy.file.absoluteFile
                    if (downloadState[0] == DownloadPanelState.DONE) showPackState(copy.file)
                }
            }
            btn == 0
        }
    chooseCopy.tooltip().addLine(IKey.dynamic { copies.selected?.file?.absolutePath.orEmpty() })
    chooseCopy.tooltip().addLine(localize("resourcify.download.next"))
    extraAction.bottom(10).height(18).sodiumButton(style)
        .overlay(IKey.dynamic {
            when (downloadState[0]) {
                DownloadPanelState.BROWSER -> localize(if (downloadTextW >= 346) "resourcify.download.pick" else "resourcify.download.pick_short")
                else -> localize("resourcify.download.replace")
            }
        }).onMousePressed { btn ->
            if (btn == 0) when (downloadState[0]) {
                DownloadPanelState.BROWSER -> importDownloadedZip()
                DownloadPanelState.READY -> {
                    replacing = copies.selected
                    if (replacing != null) startDownload()
                }
                else -> Unit
            }
            btn == 0
        }
    val closeDownloadButton = SimpleButton()
        .bottom(10).left(downloadInnerLeft)
        .size(46, 18)
        .sodiumButton(style)
        .overlay(IKey.str(localize("resourcify.screens.close")))
        .onMousePressed { btn ->
            if (btn == 0) {
                downloadPanel.dismiss()
                true
            } else false
        }
    val startDownloadButton = SimpleButton()
        .bottom(10).right(downloadInnerLeft)
        .size(98, 18)
        .sodiumButton(style)
        .overlay(IKey.dynamic {
            when (downloadState[0]) {
                DownloadPanelState.BROWSER -> localize("resourcify.download.open_browser")
                DownloadPanelState.FAILED, DownloadPanelState.CANCELLED -> localize("resourcify.download.retry")
                DownloadPanelState.READY -> localize(when {
                    copies.files.isNotEmpty() -> "resourcify.download.keep"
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
    val cancelDownloadButton = SimpleButton()
        .bottom(10).right(downloadInnerLeft)
        .size(98, 18)
        .sodiumButton(style)
        .overlay(IKey.str(localize("gui.cancel")))
        .onMousePressed { btn ->
            if (btn == 0) {
                cancelDownload()
                true
            } else false
        }
    val enableDownloadButton = SimpleButton()
        .bottom(10).right(downloadInnerLeft)
        .size(62, 18)
        .sodiumButton(style)
        .overlay(IKey.str(localize("resourcify.download.enable")))
        .onMousePressed { btn -> if (btn == 0) enableDownloaded() else false }
    val deletePrompt = DeletePackPrompt(downloadPanel)
    fun deleteResult(copy: InstalledPackLookup.Install, deleted: Boolean) {
        if (deleted || !copy.file.exists()) {
            PackScreensAddition.packChangedInBrowser(type, copy.file)
            downloadedFile[0] = null
            downloadPanel.dismiss()
            renderVersions()
        } else {
            setDownloadState(DownloadPanelState.DONE, localize("resourcify.pack.delete_failed"))
        }
    }
    var managedCopy: InstalledPackLookup.Install? = null
    val deleteButton = SimpleButton().bottom(10).height(18).sodiumButton(style)
        .playClickSound(false)
        .overlay(IKey.str(localize("resourcify.pack.delete")))
        .onMousePressed { mouse ->
            if (mouse == 0) managedCopy?.let { copy ->
                deletePrompt.show(copy.folder, copy.file, isShader, copy.entry) { deleteResult(copy, it) }
            }
            mouse == 0
        }
    var shortManageLabel = false
    val manageDownloadButton = SimpleButton()
        .bottom(10).height(18)
        .sodiumButton(style)
        .overlay(IKey.dynamic { if (shortManageLabel) localize("resourcify.version.manage") else manageScreenLabel })
        .onMousePressed { btn -> if (btn == 0) openManageScreen() else false }
    fun currentFileName(): String = if (downloadState[0] == DownloadPanelState.DONE)
        downloadedFile[0]?.name.orEmpty() else selectedDownloadVersion[0]?.getFileName().orEmpty()

    fun currentTitle() = selectedDownloadVersion[0]?.let { releaseTitle(it.getName(), it.getVersionNumber()) }.orEmpty()
    val title = TextWidget(IKey.dynamic {
        trimPanelText(EnumChatFormatting.BOLD.toString() + currentTitle(), downloadTextW - 64)
    }).top(6).left(downloadInnerLeft).right(downloadInnerLeft + 64).height(11)
        .color(style.textPrimary).alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    title.tooltip().addLine(IKey.dynamic { currentTitle() })
    val published = TextWidget(IKey.dynamic { releaseDay(selectedDownloadVersion[0]?.getReleaseDate()).orEmpty() })
        .top(6).right(downloadInnerLeft).width(60).height(11)
        .color(style.textSecondary).alignment(com.cleanroommc.modularui.utils.Alignment.CenterRight)
    val filename = TextWidget(IKey.dynamic { trimPanelText(currentFileName(), downloadTextW) })
        .top(18).left(downloadInnerLeft).right(downloadInnerLeft).height(10)
        .color(style.textSecondary).alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    filename.tooltip().addLine(IKey.dynamic {
        if (downloadState[0] == DownloadPanelState.DONE) downloadedFile[0]?.absolutePath.orEmpty() else currentFileName()
    })

    val details = TextWidget(IKey.dynamic {
        val version = selectedDownloadVersion[0] ?: return@dynamic ""
        val match = compatibility(version)
        val channel = version.getVersionType().localizedName
        val target = if (match == PackCompatibility.MATCH) localize("resourcify.download.minecraft", Platform.getMcVersion()) else localize(match.label)
        trimPanelText(releaseSummary(channel, version.getFileSize(), target), downloadTextW)
    }).top(30).left(downloadInnerLeft).right(downloadInnerLeft).height(10)
        .color { if (selectedDownloadVersion[0]?.let(::compatibility) == PackCompatibility.MATCH) style.textSecondary else 0xFFFFC266.toInt() }
        .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    details.tooltip().addLine(IKey.dynamic {
        val tags = selectedDownloadVersion[0]?.getMinecraftVersions().orEmpty()
        localize("resourcify.download.tags", compactTags(tags, Platform.getMcVersion()))
    })
    downloadPanel.sodiumSurface(style.panelRaised)
        .child(title)
        .child(published)
        .child(filename)
        .child(details)
        .child(TextWidget(IKey.str(localize("resourcify.updates.changelog")).style(EnumChatFormatting.BOLD))
            .top(44).left(downloadInnerLeft).right(downloadInnerLeft).height(10)
            .color(style.textPrimary).alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft))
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
        .child(deleteButton)
    updateDownloadWidgets = {
        val state = downloadState[0]
        val busy = state == DownloadPanelState.DOWNLOADING
        val done = state == DownloadPanelState.DONE
        val choice = state == DownloadPanelState.READY && copies.files.isNotEmpty()
        val showStatus = !inlineStatus && (state != DownloadPanelState.READY || choice)
        val selectCopy = (choice || done) && copies.files.size > 1
        val canEnable = done && canManagePacks && downloadedFile[0]?.let {
            it.isFile && (!isShader || ShaderGuiHelper.canSelect(it)) && !InstalledPackLookup.enabled(type, it)
        } == true
        managedCopy = copies.selected?.takeIf { done && PackOverlayRenderer.canDeletePack(it.folder, it.file) }
        val actions = ManageLayout(downloadTextW, canManagePacks, canEnable, managedCopy != null)
        shortManageLabel = actions.shortLabel
        deleteButton.width(actions.deleteWidth).right(downloadInnerLeft + actions.deleteInset)
        deleteButton.setEnabled(managedCopy != null)
        enableDownloadButton.width(actions.enableWidth)
        extraAction.width(if (downloadTextW < 346) 86 else 138).right(downloadInnerLeft + 104)
        manageDownloadButton.width(actions.manageWidth).right(downloadInnerLeft + actions.manageInset)
        chooseCopy.setEnabled(selectCopy)
        extraAction.setEnabled(choice ||
            state == DownloadPanelState.BROWSER && selectedDownloadVersion[0]?.getSha1()?.isNotBlank() == true)
        startDownloadButton.setEnabled(!busy && !done)
        cancelDownloadButton.setEnabled(busy)
        enableDownloadButton.setEnabled(canEnable)
        manageDownloadButton.setEnabled(done && canManagePacks)
        closeDownloadButton.setEnabled(!busy)
        downloadProgress.setEnabled(busy)
        downloadStatusText.setEnabled(inlineStatus || showStatus && (!selectCopy || done))
        if (inlineStatus) {
            downloadStatusWidth = actions.statusWidth
            downloadStatusText.left(downloadInnerLeft + 54).right(downloadInnerLeft + actions.statusInset)
                .bottom(14).color(style.accent)
        } else {
            downloadStatusText.left(downloadInnerLeft).right(downloadInnerLeft).bottom(if (selectCopy && done) 67 else 43).color(style.textPrimary)
        }
        downloadChangelogList.height(layout.notesHeight(showStatus || selectCopy, showStatus && done && selectCopy))
        downloadPanel.size(layout.dialogWidth, layout.dialogHeight)
        if (downloadPanel.isOpen) downloadPanel.scheduleResize()
    }
    updateDownloadWidgets()

    val iconTop = CLOSE_BUTTON_TOP + (CLOSE_BUTTON_SIZE - GALLERY_BUTTON_SIZE) / 2
    val galleryButton = SimpleButton()
        .top(iconTop)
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
    galleryButton.setEnabled(hasGallery)
    galleryButton.tooltip().addLine(localize("resourcify.gallery.view"))

    val websiteButton = SimpleButton()
        .top(iconTop)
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
        .top(bodyTop).height(18).color(style.textPrimary)
        .alignment(com.cleanroommc.modularui.utils.Alignment.CenterLeft)
    var showingVersions = false
    val descriptionTab = SimpleButton().top(bodyTop).size(80, 18).sodiumTab(style) { !showingVersions }
        .overlay(IKey.str(localize("resourcify.project.description")))
    val versionsTab = SimpleButton().top(bodyTop).size(70, 18).sodiumTab(style) { showingVersions }
        .overlay(IKey.str(localize("resourcify.project.versions")))
    versionFilterHolder.top(bodyTop).height(SELECTOR_HEIGHT)
    versionsList.top(bodyTop + 22).bottom(GUTTER).sodiumTransparent()

    fun updateTabs() {
        descriptionTab.setEnabled(layout.stacked)
        versionsTab.setEnabled(layout.stacked)
        versionsHeader.setEnabled(!layout.stacked)
        versionFilterHolder.setEnabled(!layout.stacked || showingVersions)
        versionsList.setEnabled(!layout.stacked || showingVersions)
        descriptionList.setEnabled(!layout.stacked || !showingVersions)
    }
    descriptionTab.onMousePressed { b ->
        if (b == 0) { showingVersions = false; updateTabs() }
        b == 0
    }
    versionsTab.onMousePressed { b ->
        if (b == 0) { showingVersions = true; updateTabs() }
        b == 0
    }

    fun applyLayout(next: ProjectLayout) {
        val previous = layout
        layout = next
        val left = layout.left
        val right = layout.right
        val textLeft = left + iconSize + 8
        val actionLeft = right - layout.quickWidth
        val websiteLeft = right - CLOSE_BUTTON_SIZE - 8 - GALLERY_BUTTON_SIZE
        val galleryLeft = websiteLeft - GALLERY_BUTTON_SIZE - GALLERY_BUTTON_GAP
        val titleRight = if (hasGallery) galleryLeft else websiteLeft
        projectIcon.left(left)
        header.left(textLeft).width(titleRight - textLeft - 6)
        websiteButton.left(websiteLeft)
        galleryButton.left(galleryLeft)
        closeButton.right(layout.width - right)
        authorLine.left(textLeft).width(actionLeft - textLeft - 6)
        summaryList.left(textLeft).width(actionLeft - textLeft - 6)
        installedLabel.left(actionLeft).width(layout.quickWidth)
        quickDownload.left(actionLeft).width(layout.quickWidth)
        descriptionTab.left(left)
        versionsTab.left(left + 84)
        descriptionList.left(left).width(layout.descriptionWidth).top(if (layout.stacked) bodyTop + 22 else bodyTop)
        val filterWidth = VERSION_SELECTOR_WIDTH
        versionsHeader.left(layout.versionLeft).width(layout.versionWidth - filterWidth - 4)
        versionFilterHolder.left(right - filterWidth).width(filterWidth)
        versionsList.left(layout.versionLeft).width(layout.versionWidth)
        updateTabs()
        downloadTextW = layout.textWidth
        descTextW = layout.descriptionWidth - DESC_PAD * 2 - 8
        updateDownloadWidgets()
        if (layout.descriptionWidth != previous.descriptionWidth) {
            descriptionSource?.let { renderMarkdown(descriptionList, it, descTextW) }
        }
        if (layout.dialogWidth != previous.dialogWidth && downloadPanel.isOpen) {
            notesSource?.let { renderMarkdown(downloadChangelogList, it, downloadTextW - 8 - ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH) }
        }
    }
    applyLayout(layout)
    (context.screen as ResourcifyScreen).resizeContent = { width, height ->
        if (layout.width != width || layout.height != height) {
            choices.dismiss()
            descriptionList.rememberScroll()
            if (downloadPanel.isOpen) downloadChangelogList.rememberScroll()
            applyLayout(ProjectLayout(width, height))
        }
    }
    loadVersions()
    loadDescription()

    VintageResourcify.LOG.info(
        "ProjectScreen lambda exit: building panel projectIcon={}",
        Integer.toHexString(System.identityHashCode(projectIcon)),
    )
    mainPanel.full()
        .sodiumSurface(style.screenScrim)
        .child(projectIcon)
        .child(header)
        .child(authorLine)
        .child(installedLabel)
        .child(quickDownload)
        .child(summaryList)
        .child(descriptionList)
        .child(galleryButton)
        .child(websiteButton)
        .child(closeButton)
        .child(descriptionTab)
        .child(versionsTab)
        .child(versionsHeader)
        .child(versionsList)
        .child(versionFilterHolder)
})
