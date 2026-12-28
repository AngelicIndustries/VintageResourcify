/*
 * This file is part of Resourcify
 * Copyright (C) 2023 DeDiamondPro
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

package industries.angelic.vintageresourcify.gui.pack

import com.cleanroommc.modularui.factory.ClientGUI
import industries.angelic.angellib.util.FileUtil
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.config.Config
import industries.angelic.vintageresourcify.config.UpdateChimeState
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.gui.browsepage.BrowseScreen
import industries.angelic.vintageresourcify.mixins.early.minecraft.PackScreenAccessor
import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.services.DistributionPolicy
import industries.angelic.vintageresourcify.services.UpdateResults
import industries.angelic.vintageresourcify.util.PackSourceLookup
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.services.ServiceRegistry
import industries.angelic.vintageresourcify.util.DownloadManager
import industries.angelic.vintageresourcify.util.DownloadResolver
import industries.angelic.vintageresourcify.util.DownloadResult
import industries.angelic.vintageresourcify.util.LocalIndex
import industries.angelic.vintageresourcify.util.PackCompatibility
import industries.angelic.vintageresourcify.util.PackFiles
import industries.angelic.vintageresourcify.util.PackHostCompat
import industries.angelic.vintageresourcify.util.PackReplacement
import industries.angelic.vintageresourcify.util.ResourcifySounds
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import industries.angelic.vintageresourcify.util.UrlOpener
import industries.angelic.vintageresourcify.util.localize
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture
import net.minecraft.client.Minecraft
import net.minecraft.client.audio.PositionedSoundRecord
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.gui.GuiScreenResourcePacks
import net.minecraft.util.ResourceLocation
import org.lwjgl.input.Keyboard
import org.lwjgl.input.Mouse
import org.lwjgl.opengl.GL11

object PackScreensAddition {

    private const val BUTTON_SIZE = 20
    private const val ICON_SIZE = 16
    private const val BUTTON_GAP = 4
    private const val PANEL_WIDTH = 390
    private const val PANEL_HEIGHT = 292
    private const val PANEL_PADDING = 10
    private const val PANEL_MARGIN = 12
    private const val ROW_HEIGHT = 46
    private const val SETTINGS_PANEL_WIDTH = 400
    private const val SETTINGS_PANEL_HEIGHT = 282
    private const val SETTINGS_DROPDOWN_ROW_HEIGHT = 14
    private const val SETTINGS_DROPDOWN_ROWS = 8
    private const val SETTINGS_IGNORED_ROW_HEIGHT = 38
    private const val TEXT_BUTTON_HEIGHT = 22
    private const val BADGE_HEIGHT = 14
    private const val PROGRESS_HEIGHT = 8
    private const val UPDATE_SCREEN_SCRIM = 0xD8000000.toInt()

    private val PLUS_TEXTURE = ResourceLocation(VintageResourcify.MODID, "plus.png")
    private val UPDATE_TEXTURE = ResourceLocation(VintageResourcify.MODID, "update.png")
    private val PICK_FILE_TEXTURE = ResourceLocation(VintageResourcify.MODID, "pick_file.png")
    private val PASSWORD_EYE_TEXTURE = ResourceLocation(VintageResourcify.MODID, "password_eye.png")
    private val BUTTON_PRESS_SOUND = ResourceLocation("gui.button.press")
    private val DOWNLOAD_CHIME_SOUND = ResourceLocation(VintageResourcify.MODID, "download_chime")
    private val IMPORT_CHIME_SOUND = ResourceLocation(VintageResourcify.MODID, "import_chime")
    private val UPDATE_CHIME_SOUND = ResourceLocation(VintageResourcify.MODID, "update_chime")

    @Volatile private var toastText: String? = null
    @Volatile private var toastUntil: Long = 0L
    @Volatile private var checkGeneration = 0
    private var lastScan: Scan? = null
    private var pendingMatch: PackSourceLookup.Match? = null
    private var lookupStatus = ""
    private var lookingUp = false
    private var settingsBrowser: URL? = null
    private var settingsCheckAny = false
    private var settingsOneTime = false
    private var changeText = ""
    private var wrappedText = ""
    private var changeWidth = 0
    private var changeLines = emptyList<String>()
    private var changeScroll = 0
    private var settingsFailed = false
    private var settingsReturnToPanel = false
    @Volatile private var checkInProgress = false
    @Volatile private var updatePanelOpen = false
    @Volatile private var updateInProgress = false
    @Volatile private var updateCancelRequested = false
    @Volatile private var panelType: ProjectType? = null
    @Volatile private var panelFolder: File? = null
    @Volatile private var updateStatusText: String = ""
    @Volatile private var updateScroll = 0
    @Volatile private var updateTotal = 0
    @Volatile private var updateCompleted = 0
    @Volatile private var packSettingsOpen = false
    @Volatile private var settingsType: ProjectType? = null
    @Volatile private var settingsFolder: File? = null
    @Volatile private var settingsFile: File? = null
    @Volatile private var settingsEntry: LocalIndex.Entry? = null
    @Volatile private var settingsCandidate: IVersion? = null
    @Volatile private var settingsLoading = false
    @Volatile private var settingsUpdating = false
    @Volatile private var settingsStatus = ""
    @Volatile private var settingsTab = SettingsTab.UPDATES
    @Volatile private var settingsTrackOptions: List<String?> = listOf(null)
    @Volatile private var settingsTrackNames: Map<String, String> = emptyMap()
    @Volatile private var settingsDropdownOpen = false
    @Volatile private var settingsDropdownScroll = 0
    @Volatile private var settingsIgnoredScroll = 0
    @Volatile private var settingsRequestToken = 0
    @Volatile private var directUpdateOpen = false
    @Volatile private var directUpdateType: ProjectType? = null
    @Volatile private var directUpdateFolder: File? = null
    @Volatile private var directUpdateFile: File? = null
    @Volatile private var directUpdateStatus = ""
    @Volatile private var currentDownloadUrl: URL? = null
    @Volatile private var activeResolution: CompletableFuture<*>? = null
    @Volatile private var activeDownload: CompletableFuture<DownloadResult>? = null

    private val prunedScreens = Collections.newSetFromMap(WeakHashMap<Any, Boolean>())
    private val autoCheckedScreens = Collections.newSetFromMap(WeakHashMap<Any, Boolean>())
    private val updateLock = Any()
    private val updateEntries = mutableListOf<UpdateEntry>()

    /** Existing updater surface, without the old stock-screen toolbar. */
    fun renderExternalPackPopups(screen: GuiScreen) {
        val type = ProjectType.RESOURCE_PACK
        val folder = Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks
        setPanelContext(type, folder)
        pruneIfFirstSeen(screen, type, folder)
        if (Config.instance.autoUpdateChecks) autoCheckIfFirstSeen(screen, type, folder)
        val (x, y) = scaledMousePosition(screen)
        when {
            directUpdateOpen -> drawDirectUpdatePopup(screen)
            updatePanelOpen -> drawUpdatePanel(type, folder, screen, x, y)
            packSettingsOpen -> drawPackSettings(screen, x, y)
            else -> drawToast(30)
        }
        PackOverlayRenderer.drainPendingTooltip()
    }

    fun openExternalPackUpdates() {
        val folder = Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks
        openUpdatePanel(ProjectType.RESOURCE_PACK, folder)
        if (!checkInProgress && shouldRefreshOnOpen()) startUpdateCheck(ProjectType.RESOURCE_PACK, folder)
    }

    fun openExternalPackBrowser(screen: GuiScreen) {
        // A MUI host must leave mouse dispatch before opening another MUI screen.
        industries.angelic.vintageresourcify.util.ClientGuiTasks.runNextClientTick {
            if (Minecraft.getMinecraft().currentScreen === screen) {
                openBrowser(ProjectType.RESOURCE_PACK, Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks, screen)
            }
        }
    }

    fun pickExternalPackFile() {
        pickAndCopyPackFile(ProjectType.RESOURCE_PACK, Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks)
    }

    fun externalPackUpdateLabel(): String {
        val folder = Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks
        val count = badgeCount(ProjectType.RESOURCE_PACK, folder)
        val review = reviewCount(ProjectType.RESOURCE_PACK, folder)
        val suffix = (if (count > 0) " ($count)" else "") + (if (review > 0) " $review?" else "")
        return localize("resourcify.pack.external_updates") + suffix
    }

    /** Paint only our icon/badge; the host owns layout, button styling, and input. */
    fun drawExternalPackIcon(kind: Int, x: Int, y: Int) {
        val texture = when (kind) { 0 -> PLUS_TEXTURE; 1 -> PICK_FILE_TEXTURE; else -> UPDATE_TEXTURE }
        Minecraft.getMinecraft().textureManager.bindTexture(texture)
        GL11.glColor4f(1f, 1f, 1f, 1f)
        Gui.func_152125_a(x + 2, y + 2, 0f, 0f, 16, 16, 16, 16, 16f, 16f)
        if (kind == 2) {
            val folder = Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks
            drawBadges(x, y, badgeCount(ProjectType.RESOURCE_PACK, folder), reviewCount(ProjectType.RESOURCE_PACK, folder))
        }
    }

    fun onRender(type: ProjectType, folder: File, screen: GuiScreen, mouseX: Int, mouseY: Int) {
        setPanelContext(type, folder)
        pruneIfFirstSeen(screen, type, folder)
        if (type.hasUpdateButton && Config.instance.autoUpdateChecks) {
            autoCheckIfFirstSeen(screen, type, folder)
        }

        if (PackDropOverlay.isOpen()) {
            PackDropOverlay.draw(screen)
            return
        }
        val updatePanelActive = updatePanelOpen && matchesPanel(type, folder)
        val settingsActive = packSettingsOpen && matchesSettings(type, folder)
        val directUpdateActive = directUpdateOpen && matchesDirectUpdate(type, folder)
        val panelActive = updatePanelActive || settingsActive || directUpdateActive
        val (topMouseX, topMouseY) = if (panelActive) -1 to -1 else mouseX to mouseY
        val topButtonTooltipEnabled = !panelActive
        val (plusX, plusY) = plusOrigin() ?: return
        drawIconButton(
            plusX,
            plusY,
            PLUS_TEXTURE,
            topMouseX,
            topMouseY,
            enabled = true,
            tooltip = browseTooltip(type).takeIf { topButtonTooltipEnabled },
        )

        if (supportsPackFilePicking(type)) {
            val (pickX, pickY) = pickOrigin() ?: return
            drawIconButton(
                pickX,
                pickY,
                PICK_FILE_TEXTURE,
                topMouseX,
                topMouseY,
                enabled = true,
                tooltip = importTooltip(type).takeIf { topButtonTooltipEnabled },
            )
        }

        if (type.hasUpdateButton) {
            val (upX, upY) = updateOrigin() ?: return
            drawIconButton(
                upX,
                upY,
                UPDATE_TEXTURE,
                topMouseX,
                topMouseY,
                enabled = true,
                tooltip = updateTooltip(type, folder).takeIf { topButtonTooltipEnabled },
            )
            val count = badgeCount(type, folder)
            val reviews = reviewCount(type, folder)
            drawBadges(upX, upY, count, reviews)
        }

        if (directUpdateActive) {
            drawDirectUpdatePopup(screen)
        } else if (updatePanelActive) {
            val (panelMouseX, panelMouseY) = scaledMousePosition(screen)
            drawUpdatePanel(type, folder, screen, panelMouseX, panelMouseY)
        } else if (settingsActive) {
            val (panelMouseX, panelMouseY) = scaledMousePosition(screen)
            drawPackSettings(screen, panelMouseX, panelMouseY)
        } else {
            drawToast(plusY + BUTTON_SIZE + 4)
        }

        PackOverlayRenderer.drainPendingTooltip()
    }

    fun onMouseClick(mouseX: Int, mouseY: Int, button: Int, type: ProjectType, folder: File, screen: GuiScreen): Boolean {
        if (directUpdateOpen || PackDropOverlay.isOpen()) return true
        if (button != 0) return false
        if (packSettingsOpen && matchesSettings(type, folder)) {
            return handlePackSettingsClick(mouseX, mouseY)
        }
        if (updatePanelOpen && matchesPanel(type, folder)) {
            return handleUpdatePanelClick(mouseX, mouseY, type, folder)
        }

        val plus = plusOrigin() ?: return false
        if (isInside(mouseX, mouseY, plus.first, plus.second, BUTTON_SIZE, BUTTON_SIZE)) {
            playDefaultButtonSound()
            openBrowser(type, folder, screen)
            return true
        }

        if (supportsPackFilePicking(type)) {
            val pick = pickOrigin() ?: return false
            if (isInside(mouseX, mouseY, pick.first, pick.second, BUTTON_SIZE, BUTTON_SIZE)) {
                playDefaultButtonSound()
                pickAndCopyPackFile(type, folder)
                return true
            }
        }

        if (!type.hasUpdateButton) return false
        val up = updateOrigin() ?: return false
        val reviews = reviewCount(type, folder)
        val safeUpdates = badgeCount(type, folder)
        if (isInside(mouseX, mouseY, up.first, up.second, BUTTON_SIZE, BUTTON_SIZE) ||
            isInside(mouseX, mouseY, up.first + BUTTON_SIZE + 4 - badgeWidth(safeUpdates) - badgeWidth(reviews),
                up.second - 1, badgeWidth(safeUpdates) + badgeWidth(reviews), BADGE_HEIGHT)) {
            playDefaultButtonSound()
            openUpdatePanel(type, folder)
            if (!checkInProgress && shouldRefreshOnOpen()) {
                startUpdateCheck(type, folder)
            }
            return true
        }
        return false
    }

    fun onKeyTyped(keyCode: Int): Boolean {
        if (PackDropOverlay.isOpen()) {
            if (keyCode == Keyboard.KEY_ESCAPE) PackDropOverlay.dismiss()
            return true
        }
        if (directUpdateOpen) return true
        if (packSettingsOpen) {
            if (!isSettingsVisibleOnCurrentScreen()) {
                closePackSettings()
                return false
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                if (settingsDropdownOpen) settingsDropdownOpen = false
                else if (settingsTab == SettingsTab.CHANGES) settingsTab = SettingsTab.UPDATES
                else if (!settingsUpdating) closePackSettings()
                return true
            }
            return false
        }
        if (!updatePanelOpen) return false
        if (!isPanelVisibleOnCurrentScreen()) {
            updatePanelOpen = false
            return false
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (!updateInProgress) {
                updatePanelOpen = false
            }
            return true
        }
        return false
    }

    fun onMouseInput(): Boolean {
        if (PackDropOverlay.isOpen()) return true
        if (directUpdateOpen) return false
        if (packSettingsOpen) return handlePackSettingsMouseInput()
        if (!updatePanelOpen) return false
        if (!isPanelVisibleOnCurrentScreen()) {
            updatePanelOpen = false
            return false
        }
        val wheel = Mouse.getEventDWheel()
        if (wheel == 0) return false

        val mc = Minecraft.getMinecraft()
        val screen = mc.currentScreen ?: return false
        val mouseX = Mouse.getEventX() * screen.width / mc.displayWidth
        val mouseY = screen.height - Mouse.getEventY() * screen.height / mc.displayHeight - 1
        val panelW = PANEL_WIDTH.coerceAtMost(screen.width - PANEL_MARGIN * 2).coerceAtLeast(240)
        val panelH = PANEL_HEIGHT.coerceAtMost(screen.height - PANEL_MARGIN * 2).coerceAtLeast(170)
        val panelX = (screen.width - panelW) / 2
        val panelY = (screen.height - panelH) / 2
        val listX = panelX + PANEL_PADDING
        val listY = panelY + 36
        val listW = panelW - PANEL_PADDING * 2
        val listH = panelH - 78
        val maxScroll = maxScroll(entriesSnapshot().size, listH)
        if (maxScroll > 0 && isInside(mouseX, mouseY, listX, listY, listW, listH)) {
            updateScroll = (updateScroll - wheelDirection(wheel)).coerceIn(0, maxScroll)
        }
        return true
    }

    fun shouldMaskParentMouse(type: ProjectType, folder: File): Boolean {
        return PackDropOverlay.isOpen() || (updatePanelOpen && matchesPanel(type, folder)) ||
            (packSettingsOpen && matchesSettings(type, folder)) ||
            (directUpdateOpen && matchesDirectUpdate(type, folder))
    }

    fun hasOpenPopup(): Boolean = PackDropOverlay.isOpen() || updatePanelOpen || packSettingsOpen || directUpdateOpen

    /**
     * Routes input to the currently visible modal without depending on the
     * host screen to reconstruct the same project type and folder identity.
     */
    fun onOpenPopupClick(mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (!hasOpenPopup()) return false
        if (button != 0) return true
        if (directUpdateOpen) return true
        if (packSettingsOpen) return handlePackSettingsClick(mouseX, mouseY)
        if (updatePanelOpen) {
            val type = panelType ?: return true
            val folder = panelFolder ?: return true
            return handleUpdatePanelClick(mouseX, mouseY, type, folder)
        }
        return true
    }

    fun openPackSettings(folder: File, file: File, type: ProjectType) = showSettings(folder, file, type)

    private fun showSettings(folder: File, file: File, type: ProjectType, completed: Boolean = false) {
        if (settingsUpdating || updateInProgress) return
        val entry = LocalIndex.forFolder(folder).lookupByFileName(file) ?: return
        settingsReturnToPanel = updatePanelOpen
        updatePanelOpen = false
        directUpdateOpen = false
        packSettingsOpen = true
        settingsType = type
        settingsFolder = safeCanonical(folder)
        settingsFile = file
        settingsEntry = entry
        settingsCheckAny = false
        settingsOneTime = false
        settingsCandidate = null
        settingsTab = SettingsTab.UPDATES
        settingsDropdownOpen = false
        settingsDropdownScroll = 0
        settingsIgnoredScroll = 0
        val cached = entriesSnapshot().firstOrNull { sameFile(it.oldFile, file) && it.localEntry == entry && it.status != UpdateStatus.UPDATED }
        settingsBrowser = cached?.browser
        if (completed) {
            settingsRequestToken++
            settingsLoading = false
            settingsFailed = false
            settingsStatus = localize("resourcify.pack_updates.status.updated")
            loadTrackOptions(entry, type, settingsRequestToken)
        } else if (cached?.version == null) loadPackSettings()
        else {
            settingsRequestToken++
            settingsCandidate = cached.version
            settingsLoading = false
            settingsFailed = cached.status == UpdateStatus.FAILED
            settingsStatus = statusLabel(cached)
            loadTrackOptions(entry, type, settingsRequestToken)
        }
    }

    fun hasAvailableUpdate(folder: File, file: File): Boolean = synchronized(updateLock) {
        updateEntries.any {
            sameFile(it.oldFile, file) && it.version != null &&
                it.status != UpdateStatus.UPDATED && it.status != UpdateStatus.UPDATING &&
                !isCandidateIgnored(it.localEntry, it.version!!)
        }
    }

    fun needsReview(file: File): Boolean = entriesSnapshot().any {
        sameFile(it.oldFile, file) && it.disposition == UpdateDisposition.REVIEW
    }

    fun openDirectUpdate(folder: File, file: File, type: ProjectType) {
        if (updateInProgress || directUpdateOpen || settingsUpdating || type != panelType) return
        val entry = synchronized(updateLock) {
            updateEntries.firstOrNull {
                sameFile(it.oldFile, file) && it.version != null &&
                    it.status != UpdateStatus.UPDATED && it.status != UpdateStatus.UPDATING
            }
        } ?: return
        playDefaultButtonSound()
        updatePanelOpen = false
        packSettingsOpen = false
        if (entry.disposition == UpdateDisposition.REVIEW) {
            openPackSettings(folder, file, type)
            return
        }
        directUpdateOpen = true
        directUpdateType = type
        directUpdateFolder = safeCanonical(folder)
        directUpdateFile = file
        directUpdateStatus = localize("resourcify.pack_updates.status.updating")
        updateCancelRequested = false
        entry.status = UpdateStatus.UPDATING
        Thread({
            val result = performUpdate(entry, type)
            runClientSync {
                entry.status = result
                directUpdateOpen = false
                if (panelType != type || !matchesDirectUpdate(type, panelFolder ?: return@runClientSync)) return@runClientSync
                if (result == UpdateStatus.UPDATED) {
                    removeCachedCandidate(file)
                    playDownloadChime()
                    showSettings(folder, file, type, completed = true)
                } else if (result == UpdateStatus.FAILED || result == UpdateStatus.BROWSER) {
                    openPackSettings(folder, file, type)
                } else showToast(statusLabel(entry), durationMs = 5_000)
            }
        }, "Resourcify-DirectPackUpdate").apply { isDaemon = true }.start()
    }

    private fun pruneIfFirstSeen(screen: GuiScreen, type: ProjectType, folder: File) {
        synchronized(prunedScreens) {
            if (!prunedScreens.add(screen)) return
        }
        for (packFolder in packFolders(type, folder)) {
            try {
                val removed = LocalIndex.forFolder(packFolder).prune()
                if (removed > 0) VintageResourcify.LOG.info("Pruned {} stale install index entries in {}", removed, packFolder)
            } catch (e: Throwable) {
                VintageResourcify.LOG.warn("Index prune failed for {}", packFolder, e)
            }
        }
    }

    private fun autoCheckIfFirstSeen(screen: GuiScreen, type: ProjectType, folder: File) {
        if (updateInProgress || settingsUpdating || directUpdateOpen || packSettingsOpen) return
        synchronized(autoCheckedScreens) {
            if (!autoCheckedScreens.add(screen)) return
        }
        startUpdateCheck(type, folder)
    }

    /** Returning from a project must not offer the old replacement again. */
    internal fun installedFromBrowser(type: ProjectType, file: File) {
        if (panelType != type) return
        if (checkInProgress) {
            checkGeneration++
            checkInProgress = false
        }
        autoCheckedScreens.clear()
        removeCachedCandidate(file)
        lastScan = null
    }

    fun openBrowser(type: ProjectType, folder: File, screen: GuiScreen) {
        updatePanelOpen = false
        val grandparent: GuiScreen? = when {
            PackHostCompat.isScreen(screen) -> screen
            screen is PackScreenAccessor -> (screen as PackScreenAccessor).parentScreen
            else -> ShaderGuiHelper.getShaderScreenParent(screen)
        }
        ClientGUI.open(BrowseScreen(type, folder, grandparent))
    }

    private fun pickAndCopyPackFile(type: ProjectType, folder: File) {
        showToast(localize("resourcify.pack.select_zip"), durationMs = 4_000)
        Thread({
            val result = try {
                FileUtil.pickFile(localize("resourcify.pack.select_zip_title"), FileUtil.getDefaultFileSelectionDirectory(), "zip")
            } catch (e: Throwable) {
                VintageResourcify.LOG.warn("File picker failed", e)
                showToast(localize("resourcify.pack.file_picker_failed"), durationMs = 5_000)
                return@Thread
            }
            when (result.status) {
                FileUtil.FilePickerResult.Status.SELECTED -> {
                    val source = result.file
                    if (source == null) {
                        showToast(localize("resourcify.pack.no_file_selected"), durationMs = 4_000)
                        return@Thread
                    }
                    importPackFile(type, folder, source)
                }
                FileUtil.FilePickerResult.Status.CANCELLED ->
                    showToast(localize("resourcify.pack.import_cancelled"), durationMs = 3_000)
                FileUtil.FilePickerResult.Status.UNAVAILABLE,
                FileUtil.FilePickerResult.Status.ERROR ->
                    showToast(localize("resourcify.pack.file_picker_failed"), durationMs = 6_000)
            }
        }, "Resourcify-PackFilePicker").apply { isDaemon = true }.start()
    }

    fun importPackFile(type: ProjectType, folder: File, source: File) = importPackFiles(type, folder, listOf(source))

    fun importPackFiles(type: ProjectType, folder: File, sources: List<File>) {
        if (sources.isEmpty()) return
        showToast(localize("resourcify.pack.importing", sources.first().name), durationMs = 5_000)
        Thread({
            var imported = 0
            var duplicates = 0
            var message = ""
            for (source in sources) {
                try {
                    if (!source.extension.equals("zip", true)) throw PackFiles.Invalid("resourcify.pack.zip_only")
                    val stage = PackFiles.stage(folder)
                    try {
                        source.copyTo(stage, overwrite = true)
                        PackFiles.validate(stage, type)
                        val result = PackFiles.install(stage, File(folder, targetFileName(source.name)))
                        if (result.duplicate) {
                            duplicates++
                            message = localize("resourcify.pack.duplicate", result.file.name)
                        } else {
                            imported++
                            message = localize("resourcify.pack.imported", result.file.name)
                        }
                    } finally {
                        stage.delete()
                    }
                } catch (e: Exception) {
                    VintageResourcify.LOG.warn("Could not import pack file {}", source, e)
                    message = localize((e as? PackFiles.Invalid)?.reason ?: "resourcify.pack.import_failed")
                }
            }
            runClientSync {
                if (panelType != type) return@runClientSync
                if (imported > 0) {
                    lastScan = lastScan?.let { it.copy(unmanaged = it.unmanaged + imported) }
                    playImportChime()
                    refreshHostPackScreen(type)
                }
                showToast(if (sources.size == 1) message else localize("resourcify.pack.import_summary",
                    imported, duplicates, sources.size - imported - duplicates), durationMs = 5_000)
            }
        }, "Resourcify-PackFileImport").apply { isDaemon = true }.start()
    }

    private fun targetFileName(sourceName: String): String {
        return if (sourceName.endsWith(".zip", ignoreCase = true) && !sourceName.endsWith(".zip")) {
            sourceName.dropLast(4) + ".zip"
        } else {
            sourceName
        }
    }

    private fun findPackSource(type: ProjectType, folder: File) {
        if (lookingUp || checkInProgress || updateInProgress) return
        val token = checkGeneration
        val roots = packFolders(type, folder).map(::safeCanonical)
        val confirm = pendingMatch
        pendingMatch = null
        lookingUp = true
        lookupStatus = localize("resourcify.pack_settings.loading")
        Thread({
            var match: PackSourceLookup.Match? = null
            var status = ""
            var verified = false
            try {
                if (confirm != null) {
                    verified = confirm.stillMatches()
                    if (!verified) status = localize("resourcify.pack.changed")
                } else {
                    val picked = FileUtil.pickFile(localize("resourcify.pack.choose_local"), folder, "zip")
                    val file = picked.file?.canonicalFile
                    if (file == null) {
                        if (picked.status != FileUtil.FilePickerResult.Status.CANCELLED)
                            status = localize("resourcify.pack.file_picker_failed")
                    } else {
                        val result = PackSourceLookup.find(file, roots, type, ServiceRegistry.getAllServices())
                        match = result.match
                        status = result.failedProvider?.let { localize("resourcify.pack.lookup_failed", it) }
                            ?: localize("resourcify.pack.no_source")
                    }
                }
            } catch (e: Exception) {
                status = localize((e as? PackFiles.Invalid)?.reason ?: "resourcify.pack_updates.check_failed")
            }
            runClientSync {
                if (token != checkGeneration) return@runClientSync
                lookingUp = false
                lookupStatus = status
                pendingMatch = match
                if (verified && confirm != null) {
                    val index = LocalIndex.forFolder(confirm.root)
                    if (index.lookupByFileName(confirm.file) == null && confirm.file.isFile) {
                        index.recordVerified(confirm.file, confirm.platform, confirm.version.getProjectId(), confirm.version,
                            Platform.getMcVersion(), null, confirm.sha, confirm.version.getVersionNumber() ?: confirm.version.getName())
                    }
                    startUpdateCheck(type, folder)
                }
            }
        }, "Resourcify-FindPackSource").apply { isDaemon = true }.start()
    }

    private fun startUpdateCheck(type: ProjectType, folder: File) {
        setPanelContext(type, folder)
        if (checkInProgress || updateInProgress || settingsUpdating || directUpdateOpen) return
        val token = ++checkGeneration
        checkInProgress = true
        pendingMatch = null
        lookupStatus = ""
        lookingUp = false
        lastScan = null
        synchronized(updateLock) {
            updateEntries.clear()
            updateScroll = 0
        }
        updateStatusText = localize("resourcify.updates.checking")
        Thread({
            val scan = try {
                scanUpdates(type, folder)
            } catch (e: Throwable) {
                VintageResourcify.LOG.warn("Update check failed for {}", folder, e)
                null
            }
            runClientSync {
                if (token != checkGeneration || !matchesPanel(type, folder)) return@runClientSync
                checkInProgress = false
                lastScan = scan
                if (scan == null) {
                    updateStatusText = localize("resourcify.pack_updates.check_failed")
                    return@runClientSync
                }
                synchronized(updateLock) {
                    updateEntries.clear()
                    updateEntries.addAll(scan.entries.filter { LocalIndex.forFolder(it.folder).lookupByFileName(it.oldFile) == it.localEntry })
                }
                refreshCachedUpdateStatus()
                val chimeGroup = updateChimeGroup(type)
                val safeUpdates = entriesSnapshot().filter { it.disposition == UpdateDisposition.SAFE }
                val chimeHash = safeUpdates.takeIf { it.isNotEmpty() }?.let { updateSetHash(it) }
                if (chimeGroup != null && scan.missing == 0 && UpdateChimeState.shouldPlay(chimeGroup, chimeHash)) {
                    playUpdateChime()
                }
            }
        }, "Resourcify-UpdateCheck").apply { isDaemon = true }.start()
    }

    private data class Scan(
        val entries: List<UpdateEntry>, val tracked: Int, val missing: Int,
        val unmanaged: Int, val ignored: Int,
    )

    private fun scanUpdates(type: ProjectType, folder: File): Scan {
        val seenNames = mutableSetOf<String>()
        val folders = packFolders(type, folder)
        val tracked = folders.flatMap { packFolder ->
            val index = LocalIndex.forFolder(packFolder)
            index.listEntries().mapNotNull { entry ->
                val file = File(packFolder, entry.fileName)
                file.takeIf { it.exists() && seenNames.add(safeCanonical(it).path) }?.let { TrackedPack(packFolder, it, entry) }
            }
        }
        val unmanaged = folders.flatMap { it.listFiles().orEmpty().asList() }.count {
            (it.isFile && it.extension.equals("zip", true) ||
                it.isDirectory && (File(it, "pack.mcmeta").isFile || File(it, "shaders").isDirectory)) &&
                safeCanonical(it).path !in seenNames
        }
        var missing = tracked.size
        var ignoredCount = 0


        val results = mutableListOf<UpdateEntry>()
        val byQuery = tracked.groupBy { UpdateQuery(it.localEntry.platform, it.localEntry.updateTrack) }
        for ((query, items) in byQuery) {
            val platform = query.platform
            fun problem(pack: TrackedPack, issue: Issue) {
                results.add(UpdateEntry(pack.folder, pack.file, null, pack.localEntry, UpdateDisposition.PROBLEM, issue = issue))
            }
            if (!DistributionPolicy.canDownloadFrom(platform)) {
                items.forEach { problem(it, Issue.DISABLED) }
                VintageResourcify.LOG.info("Skipping updates from platform {} because downloads are disabled for this distribution", platform)
                continue
            }
            val service = ServiceRegistry.getAllServices()
                .firstOrNull { it.getPlatformId() == platform && it.isProjectTypeSupported(type) }
            if (service == null) {
                items.forEach { problem(it, Issue.DISABLED) }
                VintageResourcify.LOG.warn("No service registered for platform {}", platform)
                continue
            }
            val map = try {
                service.getUpdates(items.map { it.file }, type, query.minecraftVersion).join()
            } catch (e: Throwable) {
                items.forEach { problem(it, Issue.FAILED) }
                VintageResourcify.LOG.warn("getUpdates failed for {}", service.getName(), e)
                continue
            }
            val byPath = map.entries.associateBy { safeCanonical(it.key) }
            for (trackedPack in items) {
                val file = trackedPack.file
                val response = byPath[safeCanonical(file)]
                val version = response?.value
                val localEntry = trackedPack.localEntry
                if (response == null || (version != null && version.getProjectId() != localEntry.projectId)) {
                    problem(trackedPack, issueFor(map, file, localEntry))
                    continue
                }
                missing--
                if (version == null) continue
                if (!isNewerThanInstalled(version, localEntry)) continue
                val signature = LocalIndex.versionSignature(platform, version)
                val ignored = signature == localEntry.ignoredVersion ||
                    localEntry.ignoredUpdates.orEmpty().any { it.signature == signature }
                if (ignored) {
                    ignoredCount++
                    continue
                }
                val disposition = disposition(type, version, localEntry)
                results.add(UpdateEntry(trackedPack.folder, file, version, localEntry, disposition))
            }
        }
        return Scan(results.sortedWith(compareBy<UpdateEntry> { it.disposition.sortOrder }
            .thenBy { it.oldFile.name.lowercase(Locale.ROOT) }), tracked.size, missing, unmanaged, ignoredCount)
    }

    private enum class Issue { FAILED, UNKNOWN, NO_BUILD, DISABLED }

    private fun issueFor(map: Map<File, IVersion?>?, file: File, entry: LocalIndex.Entry): Issue = when {
        map == null || map is UpdateResults && file in map.failed -> Issue.FAILED
        map is UpdateResults && map.unmatchedProjects[file] == entry.projectId -> Issue.NO_BUILD
        else -> Issue.UNKNOWN
    }

    private fun issueLabel(issue: Issue, entry: LocalIndex.Entry, track: String?) = when (issue) {
        Issue.FAILED -> localize("resourcify.pack.lookup_failed", entry.platform)
        Issue.DISABLED -> localize("resourcify.pack_settings.unavailable")
        Issue.UNKNOWN -> localize("resourcify.pack.unknown_file", entry.platform)
        Issue.NO_BUILD -> if (track != null) localize("resourcify.pack.no_build", track)
            else localize("resourcify.pack.no_loader")
    }

    private fun disposition(type: ProjectType, version: IVersion, entry: LocalIndex.Entry): UpdateDisposition {
        return if (PackCompatibility.assess(type, version, entry.allowPrereleases) == PackCompatibility.MATCH)
            UpdateDisposition.SAFE else UpdateDisposition.REVIEW
    }

    private fun isNewerThanInstalled(version: IVersion, entry: LocalIndex.Entry): Boolean {
        val installedDate = entry.installedReleaseDate ?: return true
        val candidateDate = version.getReleaseDate()
        if (candidateDate.isBlank()) return true
        return try {
            Instant.parse(candidateDate).isAfter(Instant.parse(installedDate))
        } catch (_: Throwable) {
            candidateDate > installedDate
        }
    }

    private fun loadPackSettings(allVersions: Boolean = false) {
        settingsCheckAny = false
        settingsOneTime = allVersions
        settingsBrowser = null
        settingsTab = SettingsTab.UPDATES
        val type = settingsType ?: return
        val folder = settingsFolder ?: return
        val file = settingsFile ?: return
        val entry = LocalIndex.forFolder(folder).lookupByFileName(file) ?: settingsEntry ?: return
        val service = ServiceRegistry.getAllServices()
            .firstOrNull { it.getPlatformId() == entry.platform && it.isProjectTypeSupported(type) }
        val token = ++settingsRequestToken
        settingsEntry = entry
        settingsFailed = false
        settingsLoading = true
        settingsCandidate = null
        settingsStatus = localize("resourcify.pack_settings.loading")
        if (service == null || !DistributionPolicy.canDownloadFrom(entry.platform)) {
            settingsLoading = false
            settingsFailed = true
            settingsStatus = localize("resourcify.pack_settings.unavailable")
            return
        }
        loadTrackOptions(entry, type, token)
        Thread({
            val track = entry.updateTrack.takeUnless { allVersions }
            val map = try {
                service.getUpdates(listOf(file), type, track).join()
            } catch (e: Throwable) {
                VintageResourcify.LOG.warn("Could not check updates for {}", file, e)
                null
            }
            val response = map?.entries?.firstOrNull { sameFile(it.key, file) }
            val candidate = response?.value?.takeIf { it.getProjectId() == entry.projectId && isNewerThanInstalled(it, entry) }
            runClientSync {
                if (token != settingsRequestToken || !packSettingsOpen) return@runClientSync
                val issue = if (response == null || response.value?.let { it.getProjectId() != entry.projectId } == true)
                    issueFor(map, file, entry) else null
                settingsFailed = issue == Issue.FAILED
                settingsCheckAny = issue == Issue.NO_BUILD && track != null
                settingsCandidate = candidate
                settingsLoading = false
                settingsStatus = when {
                    issue != null -> issueLabel(issue, entry, track)
                    candidate == null -> localize("resourcify.pack_settings.up_to_date")
                    isCandidateIgnored(entry, candidate) -> localize("resourcify.pack_updates.ignored")
                    else -> localize("resourcify.pack_settings.update_available")
                }
                if (!allVersions) syncCachedCandidate(file, entry, candidate, issue)
            }
        }, "Resourcify-PackSettings").apply { isDaemon = true }.start()
    }

    private fun loadTrackOptions(entry: LocalIndex.Entry, type: ProjectType, token: Int) {
        settingsTrackOptions = listOf(null, Platform.getMcVersion(), entry.updateTrack).distinct()
        settingsTrackNames = emptyMap()
        val service = ServiceRegistry.getAllServices().firstOrNull { it.getPlatformId() == entry.platform && it.isProjectTypeSupported(type) } ?: return
        service.getMinecraftVersions().exceptionally { emptyMap() }.thenAccept { versionNames ->
            runClientSync {
                if (token != settingsRequestToken || !packSettingsOpen) return@runClientSync
                val currentMinecraftVersion = Platform.getMcVersion()
                val versions = (versionNames.keys + entry.minecraftVersions.orEmpty() +
                    listOfNotNull(entry.updateTrack, currentMinecraftVersion)).distinct()
                    .sortedWith(Comparator(::compareMinecraftVersionsDesc))
                settingsTrackNames = versionNames
                settingsTrackOptions = listOf<String?>(null, currentMinecraftVersion) +
                    versions.filterNot { it == currentMinecraftVersion }
                settingsDropdownScroll = settingsDropdownScroll.coerceIn(
                    0,
                    (settingsTrackOptions.size - SETTINGS_DROPDOWN_ROWS).coerceAtLeast(0),
                )
            }
        }
    }

    private fun closePackSettings() {
        if (settingsReturnToPanel && settingsType == panelType && isPanelVisibleOnCurrentScreen()) updatePanelOpen = true
        settingsReturnToPanel = false
        packSettingsOpen = false
        settingsDropdownOpen = false
        settingsRequestToken++
    }

    private fun drawPackSettings(screen: GuiScreen, mouseX: Int, mouseY: Int) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val style = ResourcifyStyle.palette("default")
        val layout = settingsLayout(screen)
        Gui.drawRect(0, 0, screen.width, screen.height, UPDATE_SCREEN_SCRIM)
        Gui.drawRect(layout.panelX, layout.panelY, layout.panelX + layout.panelW, layout.panelY + layout.panelH, style.panelRaised)

        val fileName = settingsFile?.name.orEmpty()
        settingsFile?.let { PackOverlayRenderer.drawPackIcon(it, layout.panelX + PANEL_PADDING, layout.panelY + 7, 32) }
        val headingX = layout.panelX + PANEL_PADDING + 40
        fr.drawString(localize("resourcify.pack_settings.title"), headingX, layout.panelY + 9, style.textPrimary, false)
        val installedVersion = settingsEntry?.let { LocalIndex.installedVersionLabel(it) }
            ?: localize("resourcify.common.unknown")
        val subtitle = "${localize("resourcify.pack_settings.installed_version", installedVersion)}  •  $fileName"
        fr.drawString(trimToWidth(fr, subtitle, layout.panelW - PANEL_PADDING * 2 - 40), headingX, layout.panelY + 21, style.textSecondary, false)

        fr.drawString(localize("resourcify.pack_settings.track_label"), layout.panelX + PANEL_PADDING, layout.trackY + 7, style.textSecondary, false)
        val track = settingsEntry?.updateTrack
        val trackText = (if (settingsOneTime) localize(if (settingsLoading) "resourcify.pack.one_time" else "resourcify.pack.one_time_done")
            else trackDisplayName(track)) + "  v"
        drawTextButton(
            layout.trackX, layout.trackY, layout.trackW, TEXT_BUTTON_HEIGHT,
            trimToWidth(fr, trackText, layout.trackW - 8),
            enabled = !settingsLoading && !settingsUpdating,
            hover = !settingsLoading && !settingsUpdating && isInside(mouseX, mouseY, layout.trackX, layout.trackY, layout.trackW, TEXT_BUTTON_HEIGHT),
            style = style,
        )

        drawTextButton(layout.updatesTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT,
            localize("resourcify.pack_settings.updates_tab"), true,
            settingsTab == SettingsTab.UPDATES || isInside(mouseX, mouseY, layout.updatesTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT), style)
        drawTextButton(layout.ignoredTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT,
            localize("resourcify.pack_settings.ignored_tab_count", settingsIgnoredUpdates().size), true,
            settingsTab == SettingsTab.IGNORED || isInside(mouseX, mouseY, layout.ignoredTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT), style)

        val undoX = layout.ignoredTabX + layout.tabW + 4
        settingsEntry?.backup?.let { backup ->
            val previous = LocalIndex.installedVersionLabel(backup.previous)
            val undo = previous?.let { localize("resourcify.pack.undo_version", it) } ?: localize("resourcify.pack.undo")
            if (isInside(mouseX, mouseY, undoX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT))
                PackOverlayRenderer.queueTooltip(undo, mouseX, mouseY)
            drawTextButton(undoX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT, undo,
                !settingsUpdating, !settingsUpdating && isInside(mouseX, mouseY, undoX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT), style)
        }
        Gui.drawRect(layout.contentX, layout.contentY, layout.contentX + layout.contentW, layout.contentY + layout.contentH, style.panelInset)
        if (settingsTab == SettingsTab.CHANGES) {
            val width = layout.contentW - 22
            if (changeWidth != width || wrappedText != changeText) {
                changeWidth = width
                wrappedText = changeText
                changeLines = changeText.lines().flatMap { line ->
                    line.chunked(512).ifEmpty { listOf("") }.flatMap {
                        fr.listFormattedStringToWidth(it, width).map { part -> part.toString() }
                    }
                }
            }
            val lines = changeLines
            val visible = (layout.contentH - 8) / 10
            val max = (lines.size - visible).coerceAtLeast(0)
            changeScroll = changeScroll.coerceIn(0, max)
            lines.drop(changeScroll).take(visible).forEachIndexed { i, line ->
                fr.drawString(line, layout.contentX + 7, layout.contentY + 5 + 10 * i, style.textPrimary, false)
            }
            if (max > 0) {
                val top = layout.contentY + (layout.contentH - 10) * changeScroll / max
                Gui.drawRect(layout.contentX + layout.contentW - 5, top, layout.contentX + layout.contentW, top + 10, style.accent)
            }
        } else if (settingsTab == SettingsTab.UPDATES) {
            drawSettingsUpdateContent(layout, mouseX, mouseY, style)
        } else {
            drawSettingsIgnoredContent(layout, mouseX, mouseY, style)
        }

        if (settingsUpdating) {
            val progress = currentDownloadUrl?.let { DownloadManager.getProgress(it) } ?: 0f
            drawProgressBar(layout.panelX + PANEL_PADDING, layout.bottomY + 7, layout.panelW - PANEL_PADDING * 2 - 66, progress, style)
        } else {
            drawTextButton(layout.checkX, layout.bottomY, layout.checkW, TEXT_BUTTON_HEIGHT,
                localize(if (settingsFailed && settingsCandidate == null) "resourcify.download.retry" else "resourcify.pack_updates.check"), !settingsLoading,
                !settingsLoading && isInside(mouseX, mouseY, layout.checkX, layout.bottomY, layout.checkW, TEXT_BUTTON_HEIGHT), style)
            val x = layout.checkX + layout.checkW + 5
            val width = layout.closeX - x - 5
            val label = if (settingsEntry?.allowPrereleases == true) "resourcify.pack.include_beta" else "resourcify.pack.stable"
            drawTextButton(x, layout.bottomY, width, TEXT_BUTTON_HEIGHT, trimToWidth(fr, localize(label), width - 6),
                !settingsLoading, !settingsLoading && isInside(mouseX, mouseY, x, layout.bottomY, width, TEXT_BUTTON_HEIGHT), style)
        }
        drawTextButton(layout.closeX, layout.bottomY, layout.closeW, TEXT_BUTTON_HEIGHT,
            localize("resourcify.screens.close"), !settingsUpdating,
            !settingsUpdating && isInside(mouseX, mouseY, layout.closeX, layout.bottomY, layout.closeW, TEXT_BUTTON_HEIGHT), style)

        if (settingsDropdownOpen) drawSettingsTrackDropdown(layout, mouseX, mouseY, style)
    }

    private fun drawSettingsUpdateContent(
        layout: SettingsLayout,
        mouseX: Int,
        mouseY: Int,
        style: ResourcifyStyle.Palette,
    ) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val x = layout.contentX + 8
        val y = layout.contentY + 8
        val candidate = settingsCandidate
        val ignored = candidate != null && settingsEntry?.let { isCandidateIgnored(it, candidate) } == true
        if (settingsLoading || settingsUpdating || candidate == null || ignored) {
            fr.drawString(trimToWidth(fr, settingsStatus, layout.contentW - 16), x, y, style.textSecondary, false)
            if (settingsCheckAny && !settingsUpdating) drawTextButton(x, y + 16, 124, TEXT_BUTTON_HEIGHT,
                localize("resourcify.pack.check_any"), true, isInside(mouseX, mouseY, x, y + 16, 124, TEXT_BUTTON_HEIGHT), style)
            return
        }
        val browser = settingsBrowser != null
        val pick = browser && candidate.getSha1().isNotBlank()
        val title = when {
            settingsFailed -> settingsStatus
            browser -> localize(if (pick) "resourcify.download.browser_required" else "resourcify.download.no_hash")
            else -> versionLabel(candidate)
        }
        fr.drawString(trimToWidth(fr, title, layout.contentW - 16),
            x, y, if (settingsFailed) 0xFFFF7777.toInt() else style.textPrimary, false)
        fr.drawString(
            trimToWidth(
                fr,
                localize("resourcify.pack_settings.marked_for", minecraftVersionsLabel(candidate.getMinecraftVersions())),
                layout.contentW - 16,
            ),
            x,
            y + 14,
            style.textSecondary,
            false,
        )
        val compatibility = PackCompatibility.assess(settingsType ?: return, candidate, settingsEntry?.allowPrereleases == true)
        val safe = compatibility == PackCompatibility.MATCH
        fr.drawString(
            trimToWidth(fr, localize(compatibility.label) + " - " + candidate.getVersionType().localizedName, layout.contentW - 16),
            x,
            y + 29,
            if (safe) style.accent else 0xFFFFC266.toInt(),
            false,
        )
        val buttonY = layout.contentY + layout.contentH - TEXT_BUTTON_HEIGHT - 7
        val ignoreW = minOf(112, (layout.contentW - 120) / 2)
        drawTextButton(x, buttonY, ignoreW, TEXT_BUTTON_HEIGHT, localize(if (pick) "resourcify.download.pick_short" else "resourcify.pack_updates.ignore_version"), true,
            isInside(mouseX, mouseY, x, buttonY, ignoreW, TEXT_BUTTON_HEIGHT), style)
        val updateW = 96
        val updateX = layout.contentX + layout.contentW - updateW - 8
        val changesX = x + ignoreW + 4
        val changesW = updateX - changesX - 4
        drawTextButton(changesX, buttonY, changesW, TEXT_BUTTON_HEIGHT, localize("resourcify.updates.changelog"), true,
            isInside(mouseX, mouseY, changesX, buttonY, changesW, TEXT_BUTTON_HEIGHT), style)
        drawTextButton(updateX, buttonY, updateW, TEXT_BUTTON_HEIGHT,
            localize(if (browser) "resourcify.download.open_browser" else if (settingsFailed) "resourcify.download.retry" else if (safe) "resourcify.updates.update" else "resourcify.pack_updates.update_anyway"), true,
            isInside(mouseX, mouseY, updateX, buttonY, updateW, TEXT_BUTTON_HEIGHT), style)
    }

    private fun drawSettingsIgnoredContent(
        layout: SettingsLayout,
        mouseX: Int,
        mouseY: Int,
        style: ResourcifyStyle.Palette,
    ) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val ignored = settingsIgnoredUpdates()
        if (ignored.isEmpty()) {
            fr.drawString(localize("resourcify.pack_settings.no_ignored"), layout.contentX + 8, layout.contentY + 8, style.textSecondary, false)
            return
        }
        val visibleRows = (layout.contentH / SETTINGS_IGNORED_ROW_HEIGHT).coerceAtLeast(1)
        settingsIgnoredScroll = settingsIgnoredScroll.coerceIn(0, (ignored.size - visibleRows).coerceAtLeast(0))
        ignored.drop(settingsIgnoredScroll).take(visibleRows).forEachIndexed { index, ignoredUpdate ->
            val rowY = layout.contentY + index * SETTINGS_IGNORED_ROW_HEIGHT
            Gui.drawRect(layout.contentX, rowY, layout.contentX + layout.contentW, rowY + SETTINGS_IGNORED_ROW_HEIGHT - 1,
                if (index % 2 == 0) style.rowIdle else style.rowDisabled)
            val restoreW = 70
            val textW = layout.contentW - restoreW - 22
            fr.drawString(trimToWidth(fr, ignoredVersionLabel(ignoredUpdate), textW), layout.contentX + 7, rowY + 7, style.textPrimary, false)
            fr.drawString(trimToWidth(fr, minecraftVersionsLabel(ignoredUpdate.minecraftVersions), textW), layout.contentX + 7, rowY + 20, style.textSecondary, false)
            val restoreX = layout.contentX + layout.contentW - restoreW - 7
            val restoreY = rowY + 8
            drawTextButton(restoreX, restoreY, restoreW, TEXT_BUTTON_HEIGHT, localize("resourcify.pack_updates.restore"), true,
                isInside(mouseX, mouseY, restoreX, restoreY, restoreW, TEXT_BUTTON_HEIGHT), style)
        }
    }

    private fun drawSettingsTrackDropdown(layout: SettingsLayout, mouseX: Int, mouseY: Int, style: ResourcifyStyle.Palette) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val options = settingsTrackOptions.drop(settingsDropdownScroll).take(SETTINGS_DROPDOWN_ROWS)
        val height = options.size * SETTINGS_DROPDOWN_ROW_HEIGHT + 2
        val hasScroll = settingsTrackOptions.size > SETTINGS_DROPDOWN_ROWS
        val optionW = layout.trackW - if (hasScroll) 7 else 2
        Gui.drawRect(layout.trackX, layout.trackY + TEXT_BUTTON_HEIGHT, layout.trackX + layout.trackW,
            layout.trackY + TEXT_BUTTON_HEIGHT + height, style.popup)
        options.forEachIndexed { index, track ->
            val y = layout.trackY + TEXT_BUTTON_HEIGHT + 1 + index * SETTINGS_DROPDOWN_ROW_HEIGHT
            drawTextButton(layout.trackX + 1, y, optionW, SETTINGS_DROPDOWN_ROW_HEIGHT,
                trimToWidth(fr, trackDisplayName(track), optionW - 6), true,
                isInside(mouseX, mouseY, layout.trackX + 1, y, optionW, SETTINGS_DROPDOWN_ROW_HEIGHT), style)
        }
        if (hasScroll) {
            val barX = layout.trackX + layout.trackW - 5
            val barY = layout.trackY + TEXT_BUTTON_HEIGHT + 2
            val barH = (height - 4).coerceAtLeast(1)
            Gui.drawRect(barX, barY, barX + 3, barY + barH, ResourcifyStyle.SODIUM_SCROLLBAR_TRACK)
            val thumbH = (barH * SETTINGS_DROPDOWN_ROWS / settingsTrackOptions.size).coerceAtLeast(8)
            val maxScroll = settingsTrackOptions.size - SETTINGS_DROPDOWN_ROWS
            val thumbY = barY + (barH - thumbH) * settingsDropdownScroll / maxScroll
            Gui.drawRect(barX, thumbY, barX + 3, thumbY + thumbH, ResourcifyStyle.SODIUM_SCROLLBAR_THUMB)
        }
    }

    private fun handlePackSettingsClick(mouseX: Int, mouseY: Int): Boolean {
        val screen = Minecraft.getMinecraft().currentScreen ?: return true
        val layout = settingsLayout(screen)
        if (!isInside(mouseX, mouseY, layout.panelX, layout.panelY, layout.panelW, layout.panelH)) {
            if (!settingsUpdating) closePackSettings()
            return true
        }

        if (settingsDropdownOpen) {
            if (isInside(mouseX, mouseY, layout.trackX, layout.trackY, layout.trackW, TEXT_BUTTON_HEIGHT)) {
                playDefaultButtonSound()
                settingsDropdownOpen = false
                return true
            }
            val options = settingsTrackOptions.drop(settingsDropdownScroll).take(SETTINGS_DROPDOWN_ROWS)
            val dropdownY = layout.trackY + TEXT_BUTTON_HEIGHT + 1
            options.forEachIndexed { index, track ->
                val optionY = dropdownY + index * SETTINGS_DROPDOWN_ROW_HEIGHT
                if (isInside(mouseX, mouseY, layout.trackX + 1, optionY, layout.trackW - 2, SETTINGS_DROPDOWN_ROW_HEIGHT)) {
                    playDefaultButtonSound()
                    val file = settingsFile
                    val folder = settingsFolder
                    if (file != null && folder != null) {
                        LocalIndex.forFolder(folder).setUpdateTrack(file, track)
                        settingsEntry = settingsEntry?.copy(updateTrack = track)
                        removeCachedCandidate(file)
                    }
                    settingsDropdownOpen = false
                    loadPackSettings()
                    return true
                }
            }
            settingsDropdownOpen = false
            return true
        }

        if (!settingsLoading && !settingsUpdating &&
            isInside(mouseX, mouseY, layout.trackX, layout.trackY, layout.trackW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            settingsDropdownOpen = true
            val selected = settingsTrackOptions.indexOf(settingsEntry?.updateTrack).coerceAtLeast(0)
            settingsDropdownScroll = (selected - SETTINGS_DROPDOWN_ROWS / 2).coerceIn(
                0,
                (settingsTrackOptions.size - SETTINGS_DROPDOWN_ROWS).coerceAtLeast(0),
            )
            return true
        }

        if (isInside(mouseX, mouseY, layout.updatesTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            settingsTab = SettingsTab.UPDATES
            settingsIgnoredScroll = 0
            return true
        }
        if (isInside(mouseX, mouseY, layout.ignoredTabX, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            settingsTab = SettingsTab.IGNORED
            settingsIgnoredScroll = 0
            return true
        }

        if (!settingsUpdating && settingsEntry?.backup != null &&
            isInside(mouseX, mouseY, layout.ignoredTabX + layout.tabW + 4, layout.tabsY, layout.tabW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            settingsTab = SettingsTab.UPDATES
            settingsLoading = false
            startSettingsUpdate(null)
            return true
        }
        val preferenceX = layout.checkX + layout.checkW + 5
        if (!settingsLoading && !settingsUpdating && isInside(mouseX, mouseY, preferenceX, layout.bottomY,
                layout.closeX - preferenceX - 5, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            val index = LocalIndex.forFolder(settingsFolder ?: return true)
            val file = settingsFile ?: return true
            index.setPrereleases(file, settingsEntry?.allowPrereleases != true)
            settingsEntry = index.lookupByFileName(file)
            if (!settingsOneTime && settingsCandidate != null) settingsEntry?.let { syncCachedCandidate(file, it, settingsCandidate) }
            return true
        }
        if (!settingsLoading && !settingsUpdating && settingsTab == SettingsTab.UPDATES) {
            if (settingsCheckAny && isInside(mouseX, mouseY, layout.contentX + 8, layout.contentY + 24, 124, TEXT_BUTTON_HEIGHT)) {
                playDefaultButtonSound()
                loadPackSettings(allVersions = true)
                return true
            }
            val candidate = settingsCandidate
            if (candidate != null && settingsEntry?.let { !isCandidateIgnored(it, candidate) } == true) {
                val buttonY = layout.contentY + layout.contentH - TEXT_BUTTON_HEIGHT - 7
                val ignoreX = layout.contentX + 8
                val ignoreW = minOf(112, (layout.contentW - 120) / 2)
                val changesX = ignoreX + ignoreW + 4
                if (isInside(mouseX, mouseY, changesX, buttonY, layout.contentX + layout.contentW - 108 - changesX, TEXT_BUTTON_HEIGHT)) {
                    showChanges(candidate)
                    return true
                }
                if (isInside(mouseX, mouseY, ignoreX, buttonY, ignoreW, TEXT_BUTTON_HEIGHT)) {
                    playDefaultButtonSound()
                    if (settingsBrowser != null && candidate.getSha1().isNotBlank()) startSettingsUpdate(candidate, pick = true)
                    else ignoreSettingsCandidate(candidate)
                    return true
                }
                val updateW = 96
                val updateX = layout.contentX + layout.contentW - updateW - 8
                if (isInside(mouseX, mouseY, updateX, buttonY, updateW, TEXT_BUTTON_HEIGHT)) {
                    playDefaultButtonSound()
                    val browser = settingsBrowser
                    if (browser != null) UrlOpener.openLinkPrompted(browser.toString(), screen)
                    else startSettingsUpdate(candidate)
                    return true
                }
            }
        }

        if (!settingsUpdating && settingsTab == SettingsTab.IGNORED) {
            val ignored = settingsIgnoredUpdates()
            val visibleRows = (layout.contentH / SETTINGS_IGNORED_ROW_HEIGHT).coerceAtLeast(1)
            ignored.drop(settingsIgnoredScroll).take(visibleRows).forEachIndexed { index, ignoredUpdate ->
                val rowY = layout.contentY + index * SETTINGS_IGNORED_ROW_HEIGHT
                val restoreW = 70
                val restoreX = layout.contentX + layout.contentW - restoreW - 7
                if (isInside(mouseX, mouseY, restoreX, rowY + 8, restoreW, TEXT_BUTTON_HEIGHT)) {
                    playDefaultButtonSound()
                    restoreSettingsUpdate(ignoredUpdate.signature)
                    return true
                }
            }
        }

        if (!settingsLoading && !settingsUpdating &&
            isInside(mouseX, mouseY, layout.checkX, layout.bottomY, layout.checkW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            loadPackSettings()
            return true
        }
        if (!settingsUpdating && isInside(mouseX, mouseY, layout.closeX, layout.bottomY, layout.closeW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            closePackSettings()
        }
        return true
    }

    private fun showChanges(version: IVersion) {
        settingsTab = SettingsTab.CHANGES
        changeScroll = 0
        changeText = localize("resourcify.project.loading_changelog")
        val token = settingsRequestToken
        CompletableFuture.supplyAsync { version.getChangeLog().join() }.whenComplete { text, error ->
            runClientSync {
                if (token != settingsRequestToken || settingsCandidate !== version) return@runClientSync
                val title = localize("resourcify.pack.change_title", version.getVersionNumber() ?: version.getName())
                changeText = title + "\n\n" + when {
                    error != null -> localize("resourcify.project.failed_changelog")
                    text.isNullOrBlank() -> localize("resourcify.project.no_changelog")
                    else -> text.take(8192).replace(Regex("<[^>]+>"), " ").trim()
                }
            }
        }
    }

    private fun handlePackSettingsMouseInput(): Boolean {
        if (!isSettingsVisibleOnCurrentScreen()) {
            closePackSettings()
            return false
        }
        val wheel = Mouse.getEventDWheel()
        // Let ordinary press/release events continue to GuiScreen.mouseClicked,
        // where the modal routes and consumes them. Only intercept wheel input.
        if (wheel == 0) return false
        if (settingsDropdownOpen) {
            val max = (settingsTrackOptions.size - SETTINGS_DROPDOWN_ROWS).coerceAtLeast(0)
            settingsDropdownScroll = (settingsDropdownScroll - wheelDirection(wheel)).coerceIn(0, max)
        } else if (settingsTab == SettingsTab.CHANGES) {
            changeScroll = (changeScroll - 3 * wheelDirection(wheel)).coerceAtLeast(0)
        } else if (settingsTab == SettingsTab.IGNORED) {
            val screen = Minecraft.getMinecraft().currentScreen ?: return true
            val visibleRows = (settingsLayout(screen).contentH / SETTINGS_IGNORED_ROW_HEIGHT).coerceAtLeast(1)
            val max = (settingsIgnoredUpdates().size - visibleRows).coerceAtLeast(0)
            settingsIgnoredScroll = (settingsIgnoredScroll - wheelDirection(wheel)).coerceIn(0, max)
        }
        return true
    }

    private fun ignoreSettingsCandidate(candidate: IVersion) {
        val folder = settingsFolder ?: return
        val file = settingsFile ?: return
        val entry = settingsEntry ?: return
        LocalIndex.forFolder(folder).ignoreVersion(file, entry.platform, candidate)
        settingsEntry = LocalIndex.forFolder(folder).lookupByFileName(file)
        val signature = LocalIndex.versionSignature(entry.platform, candidate)
        synchronized(updateLock) {
            updateEntries.removeAll {
                sameFile(it.oldFile, file) && it.version?.let { version ->
                    LocalIndex.versionSignature(entry.platform, version) == signature
                } == true
            }
        }
        settingsStatus = localize("resourcify.pack_updates.ignored")
        refreshCachedUpdateStatus()
    }

    private fun ignoreCombinedUpdate(entry: UpdateEntry) {
        val version = entry.version ?: return
        LocalIndex.forFolder(entry.folder).ignoreVersion(entry.oldFile, entry.localEntry.platform, version)
        synchronized(updateLock) { updateEntries.remove(entry) }
        refreshCachedUpdateStatus()
    }

    private fun restoreSettingsUpdate(signature: String) {
        val folder = settingsFolder ?: return
        val file = settingsFile ?: return
        LocalIndex.forFolder(folder).restoreVersion(file, signature)
        settingsEntry = LocalIndex.forFolder(folder).lookupByFileName(file)
        settingsStatus = localize("resourcify.pack_settings.update_restored")
        val candidate = settingsCandidate
        val localEntry = settingsEntry
        if (!settingsOneTime && candidate != null && localEntry != null && !isCandidateIgnored(localEntry, candidate)) {
            syncCachedCandidate(file, localEntry, candidate)
        }
    }

    private fun removeCachedCandidate(file: File) {
        synchronized(updateLock) { updateEntries.removeAll { sameFile(it.oldFile, file) } }
        refreshCachedUpdateStatus()
    }

    private fun syncCachedCandidate(file: File, localEntry: LocalIndex.Entry, candidate: IVersion?, issue: Issue? = null) {
        synchronized(updateLock) {
            updateEntries.removeAll { sameFile(it.oldFile, file) }
            if (issue != null || (candidate != null && !isCandidateIgnored(localEntry, candidate) && isNewerThanInstalled(candidate, localEntry))) {
                val disposition = if (issue != null) UpdateDisposition.PROBLEM
                    else disposition(settingsType ?: return, checkNotNull(candidate), localEntry)
                val packFolder = settingsFolder ?: PackHostCompat.owner(file) ?: file.parentFile ?: return@synchronized
                updateEntries.add(UpdateEntry(packFolder, file, candidate, localEntry, disposition, issue = issue))
                updateEntries.sortWith(compareBy<UpdateEntry> { it.disposition.sortOrder }
                    .thenBy { it.oldFile.name.lowercase(Locale.ROOT) })
            }
        }
        refreshCachedUpdateStatus()
    }

    private fun refreshCachedUpdateStatus() {
        val entries = entriesSnapshot().filter { it.status != UpdateStatus.UPDATED }
        val safe = entries.count { it.disposition == UpdateDisposition.SAFE }
        val review = entries.count { it.disposition == UpdateDisposition.REVIEW }
        val scan = lastScan
        updateStatusText = when {
            scan?.tracked == 0 && entries.isEmpty() -> localize("resourcify.pack_updates.untracked")
            safe > 0 && review > 0 -> localize("resourcify.pack_updates.summary", safe, review)
            safe > 0 -> localize(
                if (safe == 1) "resourcify.pack_updates.available.one"
                else "resourcify.pack_updates.available.many",
                safe,
            )
            review > 0 -> localize(
                if (review == 1) "resourcify.pack_updates.review.one"
                else "resourcify.pack_updates.review.many",
                review,
            )
            entries.isNotEmpty() -> localize("resourcify.pack.issues", entries.size)
            scan == null -> localize("resourcify.pack_updates.check_again")
            scan.ignored > 0 -> localize("resourcify.pack_updates.ignored_count", scan.ignored)
            else -> localize("resourcify.pack_updates.all_up_to_date")
        }
    }

    private fun startSettingsUpdate(candidate: IVersion?, pick: Boolean = false) {
        val type = settingsType ?: return
        val folder = settingsFolder ?: return
        val file = settingsFile ?: return
        val localEntry = settingsEntry ?: return
        settingsUpdating = true
        settingsFailed = false
        updateCancelRequested = false
        settingsStatus = localize("resourcify.pack_updates.status.updating")
        val disposition = candidate?.let { disposition(type, it, localEntry) } ?: UpdateDisposition.SAFE
        val updateEntry = UpdateEntry(folder, file, candidate, localEntry, disposition)
        val token = ++settingsRequestToken
        Thread({
            val result = performUpdate(updateEntry, type, pick = pick)
            runClientSync {
                settingsUpdating = false
                if (token != settingsRequestToken || !packSettingsOpen) return@runClientSync
                updateEntry.status = result
                settingsStatus = statusLabel(updateEntry)
                if (result == UpdateStatus.BROWSER) settingsBrowser = updateEntry.browser
                if (result == UpdateStatus.UPDATED) {
                    playDownloadChime()
                    removeCachedCandidate(file)
                    settingsEntry = LocalIndex.forFolder(folder).lookupByFileName(file)
                    settingsOneTime = false
                    settingsCheckAny = false
                    settingsBrowser = null
                    settingsCandidate = null
                    if (candidate == null) settingsStatus = localize("resourcify.pack.restored")
                } else {
                    settingsFailed = result == UpdateStatus.FAILED
                }
            }
        }, "Resourcify-PackSettingsUpdate").apply { isDaemon = true }.start()
    }

    private fun settingsIgnoredUpdates(): List<LocalIndex.IgnoredUpdate> {
        val entry = settingsEntry ?: return emptyList()
        val updates = entry.ignoredUpdates.orEmpty().toMutableList()
        val legacy = entry.ignoredVersion
        if (legacy != null && updates.none { it.signature == legacy }) {
            val candidate = settingsCandidate
            if (candidate != null && LocalIndex.versionSignature(entry.platform, candidate) == legacy) {
                updates.add(candidate.toIgnoredUpdate(entry.platform))
            } else {
                updates.add(LocalIndex.IgnoredUpdate(legacy, localize("resourcify.pack_settings.unknown_update"), null, "", emptyList(), ""))
            }
        }
        return updates.sortedByDescending { it.releaseDate }
    }

    private fun IVersion.toIgnoredUpdate(platform: String) = LocalIndex.IgnoredUpdate(
        LocalIndex.versionSignature(platform, this), getName(), getVersionNumber(), getFileName(),
        getMinecraftVersions(), getReleaseDate(),
    )

    private fun isCandidateIgnored(entry: LocalIndex.Entry, candidate: IVersion): Boolean {
        val signature = LocalIndex.versionSignature(entry.platform, candidate)
        return entry.ignoredVersion == signature || entry.ignoredUpdates.orEmpty().any { it.signature == signature }
    }

    private fun ignoredVersionLabel(update: LocalIndex.IgnoredUpdate): String = when {
        update.versionNumber.isNullOrBlank() -> update.name
        update.name.isBlank() || update.name == update.versionNumber -> update.versionNumber
        else -> "${update.name} (${update.versionNumber})"
    }

    private fun trackDisplayName(track: String?): String {
        if (track == null) return localize("resourcify.pack_settings.latest_release")
        return settingsTrackNames[track]?.takeIf { it.isNotBlank() } ?: "Minecraft $track"
    }

    private fun settingsLayout(screen: GuiScreen): SettingsLayout {
        val panelW = SETTINGS_PANEL_WIDTH.coerceAtMost(screen.width - PANEL_MARGIN * 2).coerceAtLeast(250)
        val panelH = SETTINGS_PANEL_HEIGHT.coerceAtMost(screen.height - PANEL_MARGIN * 2).coerceAtLeast(210)
        val panelX = (screen.width - panelW) / 2
        val panelY = (screen.height - panelH) / 2
        val trackLabelW = 105
        val trackX = panelX + PANEL_PADDING + trackLabelW
        val trackW = 190.coerceAtMost(panelW - PANEL_PADDING * 2 - trackLabelW)
        val tabsY = panelY + 68
        val tabW = ((panelW - PANEL_PADDING * 2 - 8) / 3).coerceAtMost(100)
        val contentX = panelX + PANEL_PADDING
        val contentY = tabsY + TEXT_BUTTON_HEIGHT + 4
        val bottomY = panelY + panelH - TEXT_BUTTON_HEIGHT - PANEL_PADDING
        val contentH = (bottomY - contentY - 6).coerceAtLeast(54)
        return SettingsLayout(
            panelX, panelY, panelW, panelH,
            trackX, panelY + 39, trackW,
            tabsY, panelX + PANEL_PADDING, panelX + PANEL_PADDING + tabW + 4, tabW,
            contentX, contentY, panelW - PANEL_PADDING * 2, contentH,
            panelX + PANEL_PADDING, 58,
            panelX + panelW - PANEL_PADDING - 58, 58,
            bottomY,
        )
    }

    private fun drawDirectUpdatePopup(screen: GuiScreen) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val style = ResourcifyStyle.palette("default")
        val panelW = 310.coerceAtMost(screen.width - PANEL_MARGIN * 2).coerceAtLeast(230)
        val panelH = 86
        val panelX = (screen.width - panelW) / 2
        val panelY = (screen.height - panelH) / 2
        Gui.drawRect(0, 0, screen.width, screen.height, UPDATE_SCREEN_SCRIM)
        Gui.drawRect(panelX, panelY, panelX + panelW, panelY + panelH, style.panelRaised)
        val file = directUpdateFile
        if (file != null) PackOverlayRenderer.drawPackIcon(file, panelX + 10, panelY + 11, 48)
        val textX = panelX + 68
        val textW = panelW - 78
        fr.drawString(
            trimToWidth(fr, file?.name.orEmpty(), textW),
            textX,
            panelY + 13,
            style.textPrimary,
            false,
        )
        fr.drawString(
            trimToWidth(fr, directUpdateStatus, textW),
            textX,
            panelY + 29,
            style.textSecondary,
            false,
        )
        val progress = currentDownloadUrl?.let { DownloadManager.getProgress(it) } ?: 0f
        drawProgressBar(textX, panelY + 51, textW, progress, style)
    }

    private fun drawUpdatePanel(type: ProjectType, folder: File, screen: GuiScreen, mouseX: Int, mouseY: Int) {
        val mc = Minecraft.getMinecraft()
        val fr = mc.fontRenderer ?: return
        val style = ResourcifyStyle.palette("default")
        val panelW = PANEL_WIDTH.coerceAtMost(screen.width - PANEL_MARGIN * 2).coerceAtLeast(240)
        val panelH = PANEL_HEIGHT.coerceAtMost(screen.height - PANEL_MARGIN * 2).coerceAtLeast(170)
        val panelX = (screen.width - panelW) / 2
        val panelY = (screen.height - panelH) / 2

        Gui.drawRect(0, 0, screen.width, screen.height, UPDATE_SCREEN_SCRIM)
        Gui.drawRect(panelX, panelY, panelX + panelW, panelY + panelH, style.panelRaised)

        fr.drawString(localize("resourcify.pack_updates.title"), panelX + PANEL_PADDING, panelY + 8, style.textPrimary, false)
        val status = when {
            updateInProgress -> updateStatusText
            checkInProgress -> localize("resourcify.updates.checking")
            else -> updateStatusText
        }
        if (status.isNotBlank()) {
            fr.drawString(trimToWidth(fr, status, panelW - PANEL_PADDING * 2), panelX + PANEL_PADDING, panelY + 20, style.textSecondary, false)
        }

        val listX = panelX + PANEL_PADDING
        val listY = panelY + 36
        val listW = panelW - PANEL_PADDING * 2
        val listH = panelH - 78
        val entries = entriesSnapshot()
        val scan = lastScan
        val maxScroll = maxScroll(entries.size, listH)
        updateScroll = updateScroll.coerceIn(0, maxScroll)

        Gui.drawRect(listX, listY, listX + listW, listY + listH, style.panelInset)
        beginScissor(listX, listY, listW, listH, screen)
        try {
            if (entries.isEmpty()) {
                val text = if (checkInProgress) {
                    localize("resourcify.pack_updates.checking_short")
                } else {
                    when {
                        scan == null || scan.missing > 0 -> localize("resourcify.pack_updates.retry_hint")
                        scan.tracked == 0 -> localize("resourcify.pack_updates.manage_hint")
                        else -> localize("resourcify.pack_updates.none_available")
                    }
                }
                fr.drawString(trimToWidth(fr, text, listW - 16), listX + 8, listY + 8, style.textSecondary, false)
            } else {
                val first = updateScroll
                val last = (first + (listH + ROW_HEIGHT - 1) / ROW_HEIGHT).coerceAtMost(entries.size)
                for (index in first until last) {
                    drawUpdateEntry(entries[index], index, listX, listY + (index - first) * ROW_HEIGHT, listW, mouseX, if (mouseY in listY until listY + listH) mouseY else -1, style)
                }
            }
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST)
        }
        drawScrollBar(listX, listY, listW, listH, entries.size, maxScroll)
        if (scan != null && scan.unmanaged > 0 && !updateInProgress) {
            val match = pendingMatch
            val label = if (match == null) lookupStatus.ifEmpty {
                localize(if (scan.unmanaged == 1) "resourcify.pack_updates.unmanaged.one" else "resourcify.pack_updates.unmanaged", scan.unmanaged)
            } else "${match.platform} / ${match.version.getProjectId()} - ${match.file.name}"
            val footerY = listY + listH + 1
            fr.drawString(trimToWidth(fr, label, listW - 80), listX, footerY, style.textSecondary, false)
            val action = localize(if (match == null) "resourcify.pack.find_source" else "resourcify.pack.track")
            if (!lookingUp) fr.drawString(action, listX + listW - fr.getStringWidth(action), footerY, style.accent, false)
            if (isInside(mouseX, mouseY, listX, footerY, listW, 9)) {
                PackOverlayRenderer.queueTooltip(if (match == null) localize("resourcify.pack.find_tip")
                    else label + "\n" + match.version.getFileName(), mouseX, mouseY)
            }
        }

        if (updateInProgress) {
            val cancelW = 74
            val buttonY = panelY + panelH - TEXT_BUTTON_HEIGHT - PANEL_PADDING
            val barX = panelX + PANEL_PADDING
            val barY = buttonY + (TEXT_BUTTON_HEIGHT - PROGRESS_HEIGHT) / 2
            val barW = panelW - PANEL_PADDING * 3 - cancelW - 8
            drawProgressBar(barX, barY, barW, currentProgress(), style)
            drawTextButton(
                panelX + panelW - PANEL_PADDING - cancelW,
                buttonY,
                cancelW,
                TEXT_BUTTON_HEIGHT,
                localize("gui.cancel"),
                enabled = true,
                hover = isInside(mouseX, mouseY, panelX + panelW - PANEL_PADDING - cancelW, buttonY, cancelW, TEXT_BUTTON_HEIGHT),
                style = style,
            )
        } else {
            val buttons = bottomButtons(panelX, panelY, panelW, panelH)
            val canUpdate = updatableEntries().isNotEmpty()
            drawTextButton(
                buttons.updateAllX,
                buttons.y,
                buttons.updateAllW,
                TEXT_BUTTON_HEIGHT,
                localize("resourcify.updates.update_all"),
                enabled = canUpdate,
                hover = canUpdate && isInside(mouseX, mouseY, buttons.updateAllX, buttons.y, buttons.updateAllW, TEXT_BUTTON_HEIGHT),
                style = style,
            )
            drawTextButton(
                buttons.checkX,
                buttons.y,
                buttons.checkW,
                TEXT_BUTTON_HEIGHT,
                buttons.checkLabel,
                enabled = !checkInProgress,
                hover = !checkInProgress && isInside(mouseX, mouseY, buttons.checkX, buttons.y, buttons.checkW, TEXT_BUTTON_HEIGHT),
                style = style,
            )
            drawTextButton(
                buttons.closeX,
                buttons.y,
                buttons.closeW,
                TEXT_BUTTON_HEIGHT,
                localize("resourcify.screens.close"),
                enabled = true,
                hover = isInside(mouseX, mouseY, buttons.closeX, buttons.y, buttons.closeW, TEXT_BUTTON_HEIGHT),
                style = style,
            )
        }
    }

    private fun drawUpdateEntry(entry: UpdateEntry, index: Int, x: Int, y: Int, width: Int, mouseX: Int, mouseY: Int, style: ResourcifyStyle.Palette) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val hovered = isInside(mouseX, mouseY, x, y, width, ROW_HEIGHT)
        val rowColor = when {
            hovered -> style.rowHover
            index % 2 == 0 -> style.rowIdle
            else -> style.rowDisabled
        }
        Gui.drawRect(x, y, x + width, y + ROW_HEIGHT - 1, rowColor)
        val buttonEnabled = !updateInProgress && entry.version != null &&
            entry.status != UpdateStatus.UPDATED && entry.status != UpdateStatus.UPDATING
        val buttonX = x + width - BUTTON_SIZE - 6
        val ignoreX = buttonX - BUTTON_SIZE - 4
        val buttonY = y + (ROW_HEIGHT - BUTTON_SIZE) / 2
        val iconX = x + 6
        val iconY = y + (ROW_HEIGHT - 32) / 2
        val textX = iconX + 38
        val textW = ignoreX - textX - 6

        PackOverlayRenderer.drawPackIcon(entry.oldFile, iconX, iconY, 32)
        fr.drawString(trimToWidth(fr, entry.oldFile.name, textW), textX, y + 5, style.textPrimary, false)
        val installed = LocalIndex.installedVersionLabel(entry.localEntry) ?: localize("resourcify.common.unknown")
        val version = entry.version?.let { installed + " -> " + (it.getVersionNumber() ?: it.getName()) }
            ?: localize("resourcify.pack_settings.installed_version", installed)
        if (hovered && mouseX < ignoreX && !updateInProgress) {
            val details = entry.version?.takeUnless { entry.status == UpdateStatus.UPDATED }?.let { "\n" + it.getFileName() + "\n" + localize("resourcify.pack.changes") }.orEmpty()
            PackOverlayRenderer.queueTooltip(entry.oldFile.name + details, mouseX, mouseY)
        }
        fr.drawString(trimToWidth(fr, version, textW), textX, y + 17, style.textSecondary, false)

        val completed = entry.status == UpdateStatus.UPDATED
        val status = if (completed) localize("resourcify.pack.undo_version", installed) else statusLabel(entry)
        if (status.isNotEmpty()) {
            val statusColor = when (entry.status) {
                UpdateStatus.UPDATED -> style.accent
                UpdateStatus.FAILED, UpdateStatus.CANCELLED -> 0xFFFF7777.toInt()
                else -> if (entry.disposition == UpdateDisposition.REVIEW) 0xFFFFC266.toInt() else style.textSecondary
            }
            fr.drawString(trimToWidth(fr, status, textW), textX, y + 30, statusColor, false)
        }
        if (completed || entry.issue != null) {
            val label = if (completed) "resourcify.pack.undo_short" else "resourcify.pack.details"
            drawTextButton(ignoreX, buttonY, 44, BUTTON_SIZE, localize(label), !updateInProgress,
                !updateInProgress && isInside(mouseX, mouseY, ignoreX, buttonY, 44, BUTTON_SIZE), style)
            return
        }
        drawEyeOffButton(
            ignoreX,
            buttonY,
            mouseX,
            mouseY,
            enabled = buttonEnabled,
            tooltip = localize("resourcify.pack_updates.ignore_version").takeIf { buttonEnabled },
            accent = style.accent,
        )
        drawIconButton(
            buttonX,
            buttonY,
            UPDATE_TEXTURE,
            mouseX,
            mouseY,
            enabled = buttonEnabled,
            tooltip = localize(
                if (entry.status == UpdateStatus.BROWSER) "resourcify.download.open_browser"
                else if (entry.disposition == UpdateDisposition.REVIEW) "resourcify.pack.review"
                else "resourcify.updates.update"
            ).takeIf { buttonEnabled },
            accent = style.accent,
        )
    }

    private fun handleUpdatePanelClick(mouseX: Int, mouseY: Int, type: ProjectType, folder: File): Boolean {
        val screen = Minecraft.getMinecraft().currentScreen ?: return true
        val panelW = PANEL_WIDTH.coerceAtMost(screen.width - PANEL_MARGIN * 2).coerceAtLeast(240)
        val panelH = PANEL_HEIGHT.coerceAtMost(screen.height - PANEL_MARGIN * 2).coerceAtLeast(170)
        val panelX = (screen.width - panelW) / 2
        val panelY = (screen.height - panelH) / 2
        if (!isInside(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            if (!updateInProgress) updatePanelOpen = false
            return true
        }

        if (updateInProgress) {
            val cancelW = 74
            val cancelX = panelX + panelW - PANEL_PADDING - cancelW
            val cancelY = panelY + panelH - TEXT_BUTTON_HEIGHT - PANEL_PADDING
            if (isInside(mouseX, mouseY, cancelX, cancelY, cancelW, TEXT_BUTTON_HEIGHT)) {
                playDefaultButtonSound()
                updateCancelRequested = true
                updateStatusText = localize("resourcify.pack_updates.cancelling")
                currentDownloadUrl?.let { DownloadManager.cancelDownload(it) }
                activeResolution?.cancel(false)
                activeDownload?.cancel(false)
            }
            return true
        }

        val listX = panelX + PANEL_PADDING
        val listY = panelY + 36
        val listW = panelW - PANEL_PADDING * 2
        val listH = panelH - 78
        val entries = entriesSnapshot()
        if ((lastScan?.unmanaged ?: 0) > 0 && isInside(mouseX, mouseY, listX + listW - 74, listY + listH, 74, 10)) {
            findPackSource(type, folder)
            return true
        }
        val first = updateScroll.coerceIn(0, maxScroll(entries.size, listH))
        val last = (first + (listH + ROW_HEIGHT - 1) / ROW_HEIGHT).coerceAtMost(entries.size)
        val hit = first + (mouseY - listY) / ROW_HEIGHT
        if (isInside(mouseX, mouseY, listX, listY, listW, listH) && hit in first until last) {
            val index = hit
            val entry = entries[index]
            val rowY = listY + (index - first) * ROW_HEIGHT
            val buttonX = listX + listW - BUTTON_SIZE - 6
            val ignoreX = buttonX - BUTTON_SIZE - 4
            val buttonY = rowY + (ROW_HEIGHT - BUTTON_SIZE) / 2
            if (entry.status == UpdateStatus.UPDATED || entry.issue != null) {
                val undo = entry.status == UpdateStatus.UPDATED
                showSettings(entry.folder, entry.oldFile, type, completed = undo)
                if (undo && packSettingsOpen && settingsEntry?.backup != null &&
                    isInside(mouseX, mouseY, ignoreX, buttonY, 44, BUTTON_SIZE)) startSettingsUpdate(null)
                return true
            }
            if (entry.status != UpdateStatus.UPDATED &&
                entry.status != UpdateStatus.UPDATING &&
                entry.version != null &&
                isInside(mouseX, mouseY, ignoreX, buttonY, BUTTON_SIZE, BUTTON_SIZE)) {
                playDefaultButtonSound()
                ignoreCombinedUpdate(entry)
                return true
            }
            if (entry.status != UpdateStatus.UPDATED &&
                entry.status != UpdateStatus.UPDATING &&
                entry.version != null &&
                isInside(mouseX, mouseY, buttonX, buttonY, BUTTON_SIZE, BUTTON_SIZE)) {
                playDefaultButtonSound()
                if (entry.disposition == UpdateDisposition.REVIEW || entry.browser != null) openPackSettings(entry.folder, entry.oldFile, type)
                else startUpdate(listOf(entry), type, folder)
                return true
            }
            if (mouseX < ignoreX) {
                playDefaultButtonSound()
                openPackSettings(entry.folder, entry.oldFile, type)
                settingsCandidate?.let { showChanges(it) }
            }
            return true
        }

        val buttons = bottomButtons(panelX, panelY, panelW, panelH)
        if (isInside(mouseX, mouseY, buttons.updateAllX, buttons.y, buttons.updateAllW, TEXT_BUTTON_HEIGHT)) {
            val targets = updatableEntries()
            if (targets.isNotEmpty()) {
                playDefaultButtonSound()
                startUpdate(targets, type, folder)
            }
            return true
        }

        if (isInside(mouseX, mouseY, buttons.checkX, buttons.y, buttons.checkW, TEXT_BUTTON_HEIGHT)) {
            if (!checkInProgress) {
                playDefaultButtonSound()
                startUpdateCheck(type, folder)
            }
            return true
        }

        if (isInside(mouseX, mouseY, buttons.closeX, buttons.y, buttons.closeW, TEXT_BUTTON_HEIGHT)) {
            playDefaultButtonSound()
            updatePanelOpen = false
            return true
        }

        return true
    }

    private fun startUpdate(entries: List<UpdateEntry>, type: ProjectType, folder: File) {
        if (updateInProgress || settingsUpdating || directUpdateOpen || entries.isEmpty() || !matchesPanel(type, folder)) return
        setPanelContext(type, folder)
        updatePanelOpen = true
        updateInProgress = true
        updateCancelRequested = false
        updateTotal = entries.size
        updateCompleted = 0
        updateStatusText = localize("resourcify.pack_updates.progress", 0, entries.size)

        val token = checkGeneration
        Thread({
            val batch = mutableListOf<PreparedUpdate>()
            val attempted = mutableListOf<UpdateEntry>()
            for (entry in entries) {
                if (updateCancelRequested) break
                attempted.add(entry)
                entry.status = UpdateStatus.UPDATING
                if (token == checkGeneration) updateStatusText = localize(
                    "resourcify.pack_updates.progress_file", updateCompleted, updateTotal, entry.oldFile.name,
                )
                entry.status = performUpdate(entry, type, batch = batch)
                updateCompleted++
            }
            applyBatch(batch, type)
            runClientSync {
                updateInProgress = false
                if (token != checkGeneration) return@runClientSync
                val updated = attempted.count { it.status == UpdateStatus.UPDATED }
                val failed = attempted.count { it.status == UpdateStatus.FAILED }
                updateStatusText = when {
                    updateCancelRequested -> localize("resourcify.pack_updates.cancelled_after", updated, updateTotal)
                    failed > 0 -> localize("resourcify.pack_updates.result_failed", updated, failed)
                    attempted.any { it.status == UpdateStatus.BROWSER } -> localize("resourcify.pack_updates.browser_required")
                    updated == 1 -> localize("resourcify.pack_updates.result.one", updated)
                    else -> localize("resourcify.pack_updates.result.many", updated)
                }
                if (updated > 0) playDownloadChime()
                attempted.singleOrNull()?.takeIf { it.status == UpdateStatus.BROWSER }?.let {
                    openPackSettings(it.folder, it.oldFile, type)
                }
            }
        }, "Resourcify-PackUpdate").apply { isDaemon = true }.start()
    }

    private fun applyBatch(batch: List<PreparedUpdate>, type: ProjectType) {
        if (batch.isEmpty()) return
        try {
            runClientSync {
                Platform.applyReplacements(batch.map { it.replacement },
                    type == ProjectType.IRIS_SHADER || type == ProjectType.OPTIFINE_SHADER)
            }
            batch.forEach { it.entry.status = UpdateStatus.UPDATED }
        } catch (e: Throwable) {
            VintageResourcify.LOG.warn("Could not apply pack updates", e)
            batch.forEach {
                it.replacement.discard()
                it.entry.failure = "resourcify.pack.activation_failed"
                it.entry.status = UpdateStatus.FAILED
            }
        }
    }

    private fun performUpdate(
        entry: UpdateEntry, type: ProjectType, pick: Boolean = false,
        batch: MutableList<PreparedUpdate>? = null,
    ): UpdateStatus {
        entry.failure = null
        val version = entry.version
        val platformId = entry.localEntry.platform
        var stage: File? = null
        try {
            if (updateCancelRequested) return UpdateStatus.CANCELLED
            if (pick && version != null) {
                check(DistributionPolicy.canDownloadFrom(platformId))
                stage = PackFiles.stage(entry.oldFile.parentFile)
                val selected = FileUtil.pickFile(localize("resourcify.download.pick"), FileUtil.getDefaultFileSelectionDirectory(), "zip")
                val file = selected.file ?: return UpdateStatus.CANCELLED
                PackFiles.copyDownloadedZip(file, stage, version)
            } else if (version != null) {
                check(DistributionPolicy.canDownloadFrom(platformId))
                DownloadResolver.targetFile(entry.oldFile.parentFile, version)
                val resolution = DownloadResolver.resolve(platformId, version)
                activeResolution = resolution
                if (updateCancelRequested) resolution.cancel(false)
                val resolved = resolution.get()
                activeResolution = null
                if (updateCancelRequested) return UpdateStatus.CANCELLED
                if (resolved.isBrowser) {
                    entry.browser = resolved.url
                    return UpdateStatus.BROWSER
                }
                stage = PackFiles.stage(entry.oldFile.parentFile)
                currentDownloadUrl = resolved.url
                val future = DownloadManager.downloadResolved(platformId, stage, resolved)
                activeDownload = future
                if (updateCancelRequested) DownloadManager.cancelDownload(resolved.url)
                when (future.get()) {
                    DownloadResult.CANCELLED -> return UpdateStatus.CANCELLED
                    DownloadResult.SUCCESS -> Unit
                    else -> return UpdateStatus.FAILED
                }
            } else stage = PackFiles.stage(entry.oldFile.parentFile)
            if (updateCancelRequested) return UpdateStatus.CANCELLED
            val replacement = PackReplacement.prepare(entry.folder, entry.oldFile, entry.localEntry, stage, type, version)
            stage = null
            if (updateCancelRequested) {
                replacement.discard()
                return UpdateStatus.CANCELLED
            }
            val prepared = PreparedUpdate(entry, replacement)
            if (batch != null) {
                batch.add(prepared)
                return UpdateStatus.UPDATING
            }
            applyBatch(listOf(prepared), type)
            return entry.status
        } catch (e: Throwable) {
            if (updateCancelRequested) return UpdateStatus.CANCELLED
            VintageResourcify.LOG.warn("Update failed for {}", entry.oldFile, e)
            entry.failure = (e as? PackFiles.Invalid)?.reason
            return UpdateStatus.FAILED
        } finally {
            activeResolution = null
            activeDownload = null
            currentDownloadUrl = null
            stage?.delete()
        }
    }

    private fun drawToast(yTop: Int) {
        val message = toastText ?: return
        if (Minecraft.getSystemTime() > toastUntil) {
            toastText = null
            return
        }
        val mc = Minecraft.getMinecraft()
        val fr = mc.fontRenderer ?: return
        val (plusX, _) = plusOrigin() ?: return
        val text = trimToWidth(fr, message, plusX + BUTTON_SIZE - 12)
        val tw = fr.getStringWidth(text)
        val pad = 4
        val boxW = tw + pad * 2
        val boxH = fr.FONT_HEIGHT + pad * 2
        val x = plusX + BUTTON_SIZE - boxW
        Gui.drawRect(x, yTop, x + boxW, yTop + boxH, 0xCC000000.toInt())
        fr.drawString(text, x + pad, yTop + pad, 0xFFFFFF, false)
    }

    private fun drawIconButton(
        x: Int,
        y: Int,
        texture: ResourceLocation,
        mouseX: Int,
        mouseY: Int,
        enabled: Boolean,
        tooltip: String? = null,
        accent: Int? = null,
    ) {
        val hover = enabled && isInside(mouseX, mouseY, x, y, BUTTON_SIZE, BUTTON_SIZE)
        val background = when {
            !enabled -> 0x33000000
            hover -> 0x99000000.toInt()
            else -> 0x66000000
        }
        Gui.drawRect(x, y, x + BUTTON_SIZE, y + BUTTON_SIZE, background)
        if (hover && accent != null) {
            Gui.drawRect(x, y + BUTTON_SIZE - 1, x + BUTTON_SIZE, y + BUTTON_SIZE, accent)
        }
        Minecraft.getMinecraft().textureManager.bindTexture(texture)
        val alpha = if (enabled) 1f else 0.35f
        GL11.glColor4f(1f, 1f, 1f, alpha)
        val iconX = x + (BUTTON_SIZE - ICON_SIZE) / 2
        val iconY = y + (BUTTON_SIZE - ICON_SIZE) / 2
        Gui.func_152125_a(
            iconX, iconY, 0f, 0f, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE.toFloat(), ICON_SIZE.toFloat()
        )
        GL11.glColor4f(1f, 1f, 1f, 1f)
        if (hover && tooltip != null) {
            PackOverlayRenderer.queueTooltip(tooltip, mouseX, mouseY)
        }
    }

    private fun drawEyeOffButton(
        x: Int,
        y: Int,
        mouseX: Int,
        mouseY: Int,
        enabled: Boolean,
        tooltip: String? = null,
        accent: Int? = null,
    ) {
        val hover = enabled && isInside(mouseX, mouseY, x, y, BUTTON_SIZE, BUTTON_SIZE)
        Gui.drawRect(
            x,
            y,
            x + BUTTON_SIZE,
            y + BUTTON_SIZE,
            when {
                !enabled -> 0x33000000
                hover -> 0x99000000.toInt()
                else -> 0x66000000
            },
        )
        if (hover && accent != null) {
            Gui.drawRect(x, y + BUTTON_SIZE - 1, x + BUTTON_SIZE, y + BUTTON_SIZE, accent)
        }
        Minecraft.getMinecraft().textureManager.bindTexture(PASSWORD_EYE_TEXTURE)
        GL11.glColor4f(1f, 1f, 1f, if (enabled) 1f else 0.35f)
        val iconX = x + (BUTTON_SIZE - ICON_SIZE) / 2
        val iconY = y + (BUTTON_SIZE - ICON_SIZE) / 2
        Gui.func_152125_a(
            iconX, iconY, 24f, 0f, 24, 24,
            ICON_SIZE, ICON_SIZE, 48f, 24f,
        )
        GL11.glColor4f(1f, 1f, 1f, 1f)
        if (hover && tooltip != null) PackOverlayRenderer.queueTooltip(tooltip, mouseX, mouseY)
    }

    private fun drawTextButton(x: Int, y: Int, width: Int, height: Int, text: String, enabled: Boolean, hover: Boolean, style: ResourcifyStyle.Palette) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        val fill = when {
            !enabled -> style.buttonDisabled
            hover -> style.buttonHover
            else -> style.buttonIdle
        }
        Gui.drawRect(x, y, x + width, y + height, fill)
        if (enabled && hover) {
            Gui.drawRect(x, y + height - 1, x + width, y + height, style.accent)
        }
        val color = if (enabled) style.textPrimary else style.textSecondary
        val label = trimToWidth(fr, text, width - 4)
        fr.drawString(label, x + (width - fr.getStringWidth(label)) / 2, y + (height - fr.FONT_HEIGHT) / 2, color, false)
    }

    private fun badgeLabel(count: Int) = if (count > 99) "99+" else count.toString()

    private fun badgeWidth(count: Int) = if (count <= 0) 0 else
        (Minecraft.getMinecraft().fontRenderer.getStringWidth(badgeLabel(count)) + 6).coerceAtLeast(BADGE_HEIGHT)

    private fun drawBadges(buttonX: Int, buttonY: Int, ready: Int, review: Int) {
        val fr = Minecraft.getMinecraft().fontRenderer ?: return
        var right = buttonX + BUTTON_SIZE + 4
        val y = buttonY - 1
        fun badge(count: Int, color: Int) {
            if (count == 0) return
            val text = badgeLabel(count)
            val width = badgeWidth(count)
            val x = right - width
            Gui.drawRect(x, y, right, y + BADGE_HEIGHT, 0xFF000000.toInt())
            Gui.drawRect(x + 1, y + 1, right - 1, y + BADGE_HEIGHT - 1, color)
            fr.drawString(text, x + (width - fr.getStringWidth(text) + 1) / 2, y + (BADGE_HEIGHT - fr.FONT_HEIGHT + 1) / 2, 0x202020, false)
            right = x
        }
        badge(review, 0xFFFFB453.toInt())
        badge(ready, 0xFF91E49C.toInt())
    }

    private fun drawProgressBar(x: Int, y: Int, width: Int, progress: Float, style: ResourcifyStyle.Palette) {
        Gui.drawRect(x, y, x + width, y + PROGRESS_HEIGHT, style.progressBackground)
        Gui.drawRect(x + 1, y + 1, x + width - 1, y + PROGRESS_HEIGHT - 1, style.progressTrack)
        val fillWidth = ((width - 2) * progress.coerceIn(0f, 1f)).toInt()
        if (fillWidth > 0) {
            Gui.drawRect(x + 1, y + 1, x + 1 + fillWidth, y + PROGRESS_HEIGHT - 1, style.progressFill)
        }
    }

    private fun bottomButtons(panelX: Int, panelY: Int, panelW: Int, panelH: Int): BottomButtons {
        val innerW = panelW - PANEL_PADDING * 2
        val compact = innerW < 280
        val updateAllW = if (compact) 78 else 88
        val checkW = if (compact) 58 else 112
        val closeW = if (compact) 50 else 58
        val gap = if (compact) 4 else 8
        val y = panelY + panelH - TEXT_BUTTON_HEIGHT - PANEL_PADDING
        val closeX = panelX + panelW - PANEL_PADDING - closeW
        val checkX = closeX - gap - checkW
        val checkKey = when {
            !checkInProgress && (lastScan == null || entriesSnapshot().any { it.issue == Issue.FAILED }) -> "resourcify.download.retry"
            compact -> "resourcify.pack_updates.check"
            else -> "resourcify.pack_updates.check_updates"
        }
        return BottomButtons(
            updateAllX = panelX + PANEL_PADDING,
            updateAllW = updateAllW,
            checkX = checkX,
            checkW = checkW,
            checkLabel = localize(checkKey),
            closeX = closeX,
            closeW = closeW,
            y = y,
        )
    }

    private fun drawScrollBar(x: Int, y: Int, width: Int, height: Int, rowCount: Int, maxScroll: Int) {
        if (maxScroll <= 0 || rowCount <= 0) return
        val barW = ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH
        val barX = x + width - barW
        val thumbH = (height * (height / ROW_HEIGHT).toFloat() / rowCount.toFloat()).toInt().coerceIn(18, height)
        val thumbY = y + ((height - thumbH) * (updateScroll.toFloat() / maxScroll.toFloat())).toInt()
        Gui.drawRect(barX, y, barX + barW, y + height, ResourcifyStyle.SODIUM_SCROLLBAR_TRACK)
        Gui.drawRect(barX, thumbY, barX + barW, thumbY + thumbH, ResourcifyStyle.SODIUM_SCROLLBAR_THUMB)
    }

    private fun beginScissor(x: Int, y: Int, width: Int, height: Int, screen: GuiScreen) {
        val mc = Minecraft.getMinecraft()
        val scaleX = mc.displayWidth.toDouble() / screen.width.toDouble()
        val scaleY = mc.displayHeight.toDouble() / screen.height.toDouble()
        GL11.glEnable(GL11.GL_SCISSOR_TEST)
        GL11.glScissor(
            (x * scaleX).toInt(),
            (mc.displayHeight - (y + height) * scaleY).toInt(),
            (width * scaleX).toInt(),
            (height * scaleY).toInt(),
        )
    }

    private fun currentProgress(): Float {
        if (updateTotal <= 0) return 0f
        val current = currentDownloadUrl?.let { DownloadManager.getProgress(it) } ?: 0f
        return ((updateCompleted.toFloat() + current) / updateTotal.toFloat()).coerceIn(0f, 1f)
    }

    private fun entriesSnapshot(): List<UpdateEntry> = synchronized(updateLock) { updateEntries.toList() }

    private fun updatableEntries(): List<UpdateEntry> {
        return synchronized(updateLock) {
            updateEntries.filter {
                it.disposition == UpdateDisposition.SAFE &&
                    it.status != UpdateStatus.UPDATED && it.status != UpdateStatus.UPDATING
            }
        }
    }

    private fun shouldRefreshOnOpen(): Boolean = synchronized(updateLock) {
        lastScan == null || updateEntries.all { it.status == UpdateStatus.UPDATED || it.issue != null }
    }

    private fun badgeCount(type: ProjectType, folder: File): Int {
        if (!matchesPanel(type, folder)) return 0
        return synchronized(updateLock) {
            updateEntries.count { it.disposition == UpdateDisposition.SAFE && it.status != UpdateStatus.UPDATED }
        }
    }

    private fun reviewCount(type: ProjectType, folder: File): Int {
        if (!matchesPanel(type, folder)) return 0
        return synchronized(updateLock) {
            updateEntries.count { it.disposition == UpdateDisposition.REVIEW && it.status != UpdateStatus.UPDATED }
        }
    }

    private fun statusLabel(entry: UpdateEntry): String {
        return when (entry.status) {
            UpdateStatus.PENDING -> when (entry.disposition) {
                UpdateDisposition.REVIEW -> entry.version?.let {
                    val reason = PackCompatibility.assess(panelType ?: return "", it, entry.localEntry.allowPrereleases)
                    val summary = if (reason == PackCompatibility.DIFFERENT_VERSION) {
                        localize("resourcify.pack_updates.needs_review", minecraftVersionsLabel(it.getMinecraftVersions()), Platform.getMcVersion())
                    } else localize(reason.label)
                    summary + " - " + it.getVersionType().localizedName
                }.orEmpty()
                UpdateDisposition.PROBLEM -> issueLabel(checkNotNull(entry.issue), entry.localEntry, entry.localEntry.updateTrack)
                UpdateDisposition.SAFE -> fileSizeLabel(entry.version?.getFileSize())
            }
            UpdateStatus.UPDATING -> localize("resourcify.pack_updates.status.updating")
            UpdateStatus.UPDATED -> localize("resourcify.pack_updates.status.updated")
            UpdateStatus.FAILED -> localize(entry.failure ?: "resourcify.pack_updates.status.failed")
            UpdateStatus.CANCELLED -> localize("resourcify.pack_updates.status.cancelled")
            UpdateStatus.BROWSER -> localize("resourcify.download.open_browser")
        }
    }

    private fun minecraftVersionsLabel(versions: List<String>): String {
        if (versions.isEmpty()) return localize("resourcify.common.unknown")
        if (versions.size <= 3) return versions.joinToString(", ")
        return "${versions.first()} … ${versions.last()}"
    }

    private fun compareMinecraftVersionsDesc(a: String, b: String): Int {
        val aParts = a.split(".", "-").mapNotNull { it.toIntOrNull() }
        val bParts = b.split(".", "-").mapNotNull { it.toIntOrNull() }
        val length = maxOf(aParts.size, bParts.size)
        for (i in 0 until length) {
            val av = aParts.getOrNull(i) ?: 0
            val bv = bParts.getOrNull(i) ?: 0
            if (av != bv) return bv - av
        }
        return b.compareTo(a)
    }

    private fun versionLabel(version: IVersion): String {
        val name = version.getName()
        val number = version.getVersionNumber()
        return when {
            number.isNullOrBlank() -> name
            name.isBlank() -> number
            name.contains(number, ignoreCase = true) -> name
            else -> "$name ($number)"
        }
    }

    private fun fileSizeLabel(size: Long?): String {
        if (size == null || size < 0) return ""
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = size.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.size - 1) {
            value /= 1024.0
            unit++
        }
        return if (unit == 0) "${value.toLong()} ${units[unit]}" else String.format(Locale.ROOT, "%.1f %s", value, units[unit])
    }

    private fun trimToWidth(fr: net.minecraft.client.gui.FontRenderer, text: String, maxWidth: Int): String {
        if (fr.getStringWidth(text) <= maxWidth) return text
        val suffix = "..."
        val trimmed = fr.trimStringToWidth(text, (maxWidth - fr.getStringWidth(suffix)).coerceAtLeast(0))
        return trimmed + suffix
    }

    private fun maxScroll(rowCount: Int, listH: Int): Int {
        val visibleRows = (listH / ROW_HEIGHT).coerceAtLeast(1)
        return (rowCount - visibleRows).coerceAtLeast(0)
    }

    private fun wheelDirection(wheel: Int): Int = when {
        wheel > 0 -> 1
        wheel < 0 -> -1
        else -> 0
    }

    private fun scaledMousePosition(screen: GuiScreen): Pair<Int, Int> {
        val mc = Minecraft.getMinecraft()
        if (mc.displayWidth <= 0 || mc.displayHeight <= 0) return 0 to 0
        val x = Mouse.getX() * screen.width / mc.displayWidth
        val y = screen.height - Mouse.getY() * screen.height / mc.displayHeight - 1
        return x.coerceIn(0, (screen.width - 1).coerceAtLeast(0)) to y.coerceIn(0, (screen.height - 1).coerceAtLeast(0))
    }

    private fun playDefaultButtonSound() {
        Minecraft.getMinecraft().soundHandler.playSound(
            PositionedSoundRecord.func_147674_a(BUTTON_PRESS_SOUND, 1.0f)
        )
    }

    private fun playUpdateChime() {
        ResourcifySounds.play(UPDATE_CHIME_SOUND)
    }

    private fun playDownloadChime() {
        ResourcifySounds.play(DOWNLOAD_CHIME_SOUND)
    }

    private fun playImportChime() {
        ResourcifySounds.play(IMPORT_CHIME_SOUND)
    }

    private fun showToast(text: String, durationMs: Long) {
        toastText = text
        toastUntil = Minecraft.getSystemTime() + durationMs
    }

    private fun setPanelContext(type: ProjectType, folder: File) {
        if (panelType == type && panelFolder == folder) return
        val canonicalFolder = safeCanonical(folder)
        val changed = panelType != type || panelFolder?.let { !sameFile(it, canonicalFolder) } ?: true
        panelType = type
        panelFolder = canonicalFolder
        if (changed) {
            checkGeneration++
            pendingMatch = null
            lookupStatus = ""
            lookingUp = false
            lastScan = null
            toastText = null
            checkInProgress = false
            updatePanelOpen = false
            autoCheckedScreens.clear()
            if (packSettingsOpen && !matchesSettings(type, folder)) {
                settingsReturnToPanel = false
                closePackSettings()
            }
            synchronized(updateLock) {
                updateEntries.clear()
                updateScroll = 0
            }
            updateStatusText = ""
        }
    }

    private fun openUpdatePanel(type: ProjectType, folder: File) {
        setPanelContext(type, folder)
        updatePanelOpen = true
        if (updateStatusText.isBlank()) {
            updateStatusText = localize("resourcify.updates.checking")
        }
    }

    private fun matchesPanel(type: ProjectType, folder: File): Boolean {
        val currentType = panelType ?: return false
        val currentFolder = panelFolder ?: return false
        return currentType == type && sameFile(currentFolder, folder)
    }

    private fun matchesSettings(type: ProjectType, folder: File): Boolean {
        val currentType = settingsType ?: return false
        val currentFolder = settingsFolder ?: return false
        return currentType == type && packFolders(type, folder).any { sameFile(currentFolder, it) }
    }

    private fun matchesDirectUpdate(type: ProjectType, folder: File): Boolean {
        val currentType = directUpdateType ?: return false
        val currentFolder = directUpdateFolder ?: return false
        return currentType == type && packFolders(type, folder).any { sameFile(currentFolder, it) }
    }

    private fun isPanelVisibleOnCurrentScreen(): Boolean {
        val screen = Minecraft.getMinecraft().currentScreen ?: return false
        val type = panelType ?: return false
        val folder = panelFolder ?: return false
        return when (type) {
            ProjectType.RESOURCE_PACK, ProjectType.AYCY_RESOURCE_PACK ->
                (screen is GuiScreenResourcePacks || PackHostCompat.isScreen(screen)) &&
                    sameFile(folder, Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks)
            ProjectType.IRIS_SHADER, ProjectType.OPTIFINE_SHADER ->
                ShaderGuiHelper.isShaderPackScreen(screen) && sameFile(folder, ShaderGuiHelper.getShaderpacksFolder(screen))
            else -> false
        }
    }

    private fun isSettingsVisibleOnCurrentScreen(): Boolean {
        val screen = Minecraft.getMinecraft().currentScreen ?: return false
        val type = settingsType ?: return false
        settingsFolder ?: return false
        return when (type) {
            ProjectType.RESOURCE_PACK, ProjectType.AYCY_RESOURCE_PACK ->
                screen is GuiScreenResourcePacks || PackHostCompat.isScreen(screen)
            ProjectType.IRIS_SHADER, ProjectType.OPTIFINE_SHADER ->
                ShaderGuiHelper.isShaderPackScreen(screen)
            else -> false
        }
    }

    private fun packFolders(type: ProjectType, primaryFolder: File): List<File> {
        return PackHostCompat.roots(type, primaryFolder)
    }

    private fun isInside(mouseX: Int, mouseY: Int, x: Int, y: Int, width: Int, height: Int): Boolean {
        return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height
    }

    private fun browseTooltip(type: ProjectType): String {
        return localize(if (isShaderType(type)) "resourcify.pack.browse_shaders" else "resourcify.pack.browse_resource_packs")
    }

    private fun importTooltip(type: ProjectType): String {
        return localize(if (isShaderType(type)) "resourcify.pack.import_shader" else "resourcify.pack.import_resource")
    }

    private fun updateTooltip(type: ProjectType, folder: File): String {
        val safe = badgeCount(type, folder)
        val review = reviewCount(type, folder)
        return when {
            checkInProgress && matchesPanel(type, folder) -> localize("resourcify.pack_updates.checking_updates")
            safe > 0 && review > 0 -> localize("resourcify.pack_updates.tooltip_summary", safe, review)
            safe > 0 -> localize("resourcify.pack_updates.view_updates")
            review > 0 -> localize(
                if (review == 1) "resourcify.pack_updates.review.one" else "resourcify.pack_updates.review.many",
                review,
            )
            else -> localize("resourcify.pack_updates.check_updates")
        }
    }

    private fun isShaderType(type: ProjectType): Boolean {
        return type == ProjectType.IRIS_SHADER || type == ProjectType.OPTIFINE_SHADER
    }

    private fun updateChimeGroup(type: ProjectType): String? {
        return when {
            type == ProjectType.RESOURCE_PACK || type == ProjectType.AYCY_RESOURCE_PACK -> UpdateChimeState.RESOURCE_PACKS
            isShaderType(type) -> UpdateChimeState.SHADER_PACKS
            else -> null
        }
    }

    private fun updateSetHash(entries: List<UpdateEntry>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        entries.map { updateSignature(it) }.sorted().forEach { signature ->
            digest.update(signature.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
        }
        return digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    private fun updateSignature(entry: UpdateEntry): String {
        val version = entry.version ?: return entry.oldFile.name
        return listOf(
            entry.oldFile.name,
            version.getProjectId(),
            version.getFileName(),
            version.getSha1(),
            version.getVersionNumber().orEmpty(),
            version.getName(),
        ).joinToString("\u001F")
    }

    private fun plusOrigin(): Pair<Int, Int>? {
        val screen = Minecraft.getMinecraft().currentScreen ?: return null
        return (screen.width - BUTTON_SIZE - 4) to 4
    }

    private fun pickOrigin(): Pair<Int, Int>? {
        val (px, py) = plusOrigin() ?: return null
        return (px - BUTTON_SIZE - BUTTON_GAP) to py
    }

    private fun updateOrigin(): Pair<Int, Int>? {
        val (pickX, pickY) = pickOrigin() ?: return null
        return (pickX - BUTTON_SIZE - BUTTON_GAP) to pickY
    }

    private fun runClientSync(action: () -> Unit) {
        val mc = Minecraft.getMinecraft()
        if (mc.func_152345_ab()) {
            action()
            return
        }
        mc.func_152344_a(Runnable { action() }).get()
    }

    private fun refreshHostPackScreen(type: ProjectType) {
        if (type == ProjectType.RESOURCE_PACK || type == ProjectType.AYCY_RESOURCE_PACK) {
            if (!PackHostCompat.refreshCurrent()) {
                val mc = Minecraft.getMinecraft()
                mc.resourcePackRepository.updateRepositoryEntriesAll()
                (mc.currentScreen as? PackListRefresh)?.resourcifyRefreshList()
            }
        }
        // Angelica watches the folder and SwanSong polls it. Keep their existing screens alive.
    }

    private fun safeCanonical(file: File): File {
        return try {
            file.canonicalFile
        } catch (_: Throwable) {
            file.absoluteFile
        }
    }

    private fun sameFile(a: File, b: File): Boolean = safeCanonical(a) == safeCanonical(b)

    private fun supportsPackFilePicking(type: ProjectType): Boolean {
        return when (type) {
            ProjectType.RESOURCE_PACK,
            ProjectType.AYCY_RESOURCE_PACK,
            ProjectType.IRIS_SHADER,
            ProjectType.OPTIFINE_SHADER -> true
            else -> false
        }
    }

    private data class BottomButtons(
        val updateAllX: Int,
        val updateAllW: Int,
        val checkX: Int,
        val checkW: Int,
        val checkLabel: String,
        val closeX: Int,
        val closeW: Int,
        val y: Int,
    )

    private data class SettingsLayout(
        val panelX: Int,
        val panelY: Int,
        val panelW: Int,
        val panelH: Int,
        val trackX: Int,
        val trackY: Int,
        val trackW: Int,
        val tabsY: Int,
        val updatesTabX: Int,
        val ignoredTabX: Int,
        val tabW: Int,
        val contentX: Int,
        val contentY: Int,
        val contentW: Int,
        val contentH: Int,
        val checkX: Int,
        val checkW: Int,
        val closeX: Int,
        val closeW: Int,
        val bottomY: Int,
    )

    private data class PreparedUpdate(val entry: UpdateEntry, val replacement: PackReplacement)

    private data class UpdateQuery(val platform: String, val minecraftVersion: String?)

    private data class TrackedPack(val folder: File, val file: File, val localEntry: LocalIndex.Entry)

    private data class UpdateEntry(
        val folder: File,
        val oldFile: File,
        @Volatile var version: IVersion?,
        @Volatile var localEntry: LocalIndex.Entry,
        @Volatile var disposition: UpdateDisposition,
        @Volatile var status: UpdateStatus = UpdateStatus.PENDING,
        var failure: String? = null,
        val issue: Issue? = null,
        var browser: URL? = null,
    )

    private enum class UpdateDisposition(val sortOrder: Int) {
        SAFE(0),
        REVIEW(1),
        PROBLEM(2),
    }

    private enum class SettingsTab {
        UPDATES,
        IGNORED,
        CHANGES,
    }

    private enum class UpdateStatus {
        BROWSER,
        PENDING,
        UPDATING,
        UPDATED,
        FAILED,
        CANCELLED,
    }
}
