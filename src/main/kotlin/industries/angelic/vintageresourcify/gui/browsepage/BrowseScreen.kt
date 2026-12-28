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

package industries.angelic.vintageresourcify.gui.browsepage

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.api.widget.IWidget
import com.cleanroommc.modularui.factory.ClientGUI
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.screen.ModularScreen
import com.cleanroommc.modularui.widgets.ButtonWidget
import com.cleanroommc.modularui.widgets.TextWidget
import com.cleanroommc.modularui.widget.ParentWidget
import com.cleanroommc.modularui.widgets.layout.Flow
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget
import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.config.Config
import industries.angelic.vintageresourcify.gui.CloseButtonDrawable
import industries.angelic.vintageresourcify.gui.CONFIG_BUTTON_RIGHT
import industries.angelic.vintageresourcify.gui.CONFIG_BUTTON_SIZE
import industries.angelic.vintageresourcify.gui.CONFIG_BUTTON_TOP
import industries.angelic.vintageresourcify.gui.ConfigButtonDrawable
import industries.angelic.vintageresourcify.gui.openConfigScreen
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_RIGHT
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_SIZE
import industries.angelic.vintageresourcify.gui.CLOSE_BUTTON_TOP
import industries.angelic.vintageresourcify.gui.SingleLineText
import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import industries.angelic.vintageresourcify.gui.ResourcifyScreen
import industries.angelic.vintageresourcify.gui.closeLikeEscape
import industries.angelic.vintageresourcify.gui.projectpage.ProjectScreen
import industries.angelic.vintageresourcify.gui.sodiumButton
import industries.angelic.vintageresourcify.gui.sodiumTab
import industries.angelic.vintageresourcify.gui.SodiumList
import industries.angelic.vintageresourcify.gui.ChoiceMenu
import industries.angelic.vintageresourcify.gui.SELECTOR_HEIGHT
import industries.angelic.vintageresourcify.gui.selectorText
import industries.angelic.vintageresourcify.gui.OPTION_HEIGHT
import industries.angelic.vintageresourcify.gui.sodiumSurface
import industries.angelic.vintageresourcify.gui.sodiumTextField
import industries.angelic.vintageresourcify.gui.sodiumTransparent
import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.services.IProject
import industries.angelic.vintageresourcify.services.IService
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.services.ServiceRegistry
import industries.angelic.vintageresourcify.util.AsyncIcon
import industries.angelic.vintageresourcify.util.ClientGuiTasks
import industries.angelic.vintageresourcify.util.InstalledPackLookup
import industries.angelic.vintageresourcify.util.formatCompact
import industries.angelic.vintageresourcify.util.localize
import industries.angelic.vintageresourcify.util.MultiThreading
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiScreen
import org.lwjgl.input.Keyboard
import java.io.File
import industries.angelic.vintageresourcify.util.providerRequest

// F-bounded self-types in Kotlin need a concrete subclass.
private class SimpleButton : ButtonWidget<SimpleButton>()
private class Container : ParentWidget<Container>()
private class NonHoverableContainer : ParentWidget<NonHoverableContainer>() {
    override fun canHover(): Boolean = false
}

// Card layout constants. Sized so a 1080p window shows 6-7 cards above the
// fold and small windows still render readable text.
private const val CARD_HEIGHT = 52
private const val CARD_GAP = 4
private const val ICON_SIZE = 44
private const val INNER_PAD = 6
private const val PLATFORM_BUTTON_TOP = 12
private const val VERSION_LABEL_TOP = PLATFORM_BUTTON_TOP + SELECTOR_HEIGHT + 4
private const val VERSION_BUTTON_TOP = VERSION_LABEL_TOP + 12
private const val SELECTORS_HEIGHT = VERSION_BUTTON_TOP + SELECTOR_HEIGHT

class BrowseScreen(
    initialType: ProjectType,
    initialFolder: File,
    sourceParent: GuiScreen?,
) : ResourcifyScreen({ context ->
    val navigation = context.screen as ResourcifyScreen
    val mainPanel = ModularPanel.defaultPanel("vintage-resourcify-browse")
    // Type, service, sort and folder are all "var" because the user can flip
    // between resource packs and shaders via the top tab row without leaving
    // the screen. Cards capture the current type/folder at construction time;
    // switching tabs clears the results and rebuilds cards with new values.
    var currentType = initialType
    var service = ServiceRegistry.getDefaultService(currentType)
    var packsFolder = initialFolder

    val style = ResourcifyStyle.palette
    val choices = ChoiceMenu(mainPanel, style)
    navigation.resizeContent = { _, _ -> choices.dismiss() }

    var triggerSearch: (() -> Unit)? = null
    val searchBox = object : TextFieldWidget() {
        override fun onKeyPressed(character: Char, keyCode: Int): com.cleanroommc.modularui.api.widget.Interactable.Result {
            if (isFocused && (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER)) {
                triggerSearch?.invoke()
                return com.cleanroommc.modularui.api.widget.Interactable.Result.SUCCESS
            }
            return super.onKeyPressed(character, keyCode)
        }
    }.sodiumTextField(style).hintText(localize("resourcify.browse.search.placeholder"))
    val resultsList = SodiumList()
    val filtersList = SodiumList()
    val versionDropdownHolder = Container()
    // Pagination state. Modrinth and CurseForge both return one page per
    // search call (Modrinth: 20 per page); we append additional pages on
    // demand instead of fetching them all up front so an empty/broad query
    // doesn't hammer the API.
    var results = BrowseResults(IProject::getId)
    var loadingPage = false
    var searchGeneration = 0
    var filtersGeneration = 0
    data class Tab(val service: IService, val query: String, val sort: String, val categories: Set<String>,
        val versions: List<String>, val results: BrowseResults<IProject>?, val scroll: Int, val filterScroll: Int)
    val tabs = mutableMapOf<ProjectType, Tab>()
    var currentQuery = ""
    var loadMoreBtn: IWidget? = null
    var autoPage = false
    var previousScroll = 0
    var seenRevision = InstalledPackLookup.revision
    // Search-as-you-type debounce. The tick-driven onUpdateListener on the
    // search box compares `searchBox.text` against `lastObservedText` each
    // tick; any diff resets `lastKeystrokeMs`. Once DEBOUNCE_MS of stillness
    // has passed and the text differs from `currentQuery` (the last actually-
    // issued search), it fires loadPage. `currentQuery` doubles as the "last
    // fired query" so we don't keep a separate field.
    var lastObservedText = ""
    var lastKeystrokeMs = -1L
    val DEBOUNCE_MS = 300L
    // Filter state, kept generic so any IService.getCategories /
    // getSortOptions shape works - we just round-trip ids back to the
    // service in search(). Different platforms can ship different group
    // names and category lists without UI changes.
    val selectedCategories = mutableSetOf<String>()
    var currentSort = service.getSortOptions().keys.firstOrNull().orEmpty()
    // MC version filter. Default to whatever MC we're running on so the
    // first search shows immediately-relevant results.
    var currentMcVersions: List<String> = listOf(Platform.getMcVersion())

    fun snapshot(): Tab {
        val text = searchBox.text.orEmpty()
        // A tab change during debounce or an unfinished first page must rerun the visible query.
        val saved = results.takeIf { text == currentQuery && (it.projects.isNotEmpty() || !loadingPage && !it.retry) }
        return Tab(service, text, currentSort, selectedCategories.toSet(), currentMcVersions, saved,
            resultsList.scrollArea.scrollY?.scroll ?: 0, filtersList.scrollArea.scrollY?.scroll ?: 0)
    }

    fun loadPage(append: Boolean, restore: Tab? = null) {
        if (append && loadingPage) return
        autoPage = false
        if (!append && restore == null) navigation.forward = null
        val request = ++searchGeneration
        val provider = service
        loadingPage = true
        if (!append) {
            resultsList.removeAll()
            results = restore?.results ?: BrowseResults(IProject::getId)
            loadMoreBtn = null
            resultsList.scrollArea.scrollY?.scrollTo(resultsList.scrollArea, 0)
            previousScroll = 0
            currentQuery = searchBox.text ?: ""
            // Snap debounce state so the tick observer doesn't re-fire the
            // search we just issued manually (filter pill, platform/version
            // change, Enter, button, type switch, initial load).
            lastObservedText = currentQuery
            lastKeystrokeMs = -1L
            resultsList.child(TextWidget(IKey.str(localize("resourcify.browse.searching"))).color(style.textSecondary))
        } else {
            loadMoreBtn?.let { resultsList.remove(it) }
            loadMoreBtn = null
            // Keep the footer height constant. A shorter placeholder clamps the scroll position
            // and leaves Retry half off screen if the next request fails.
            val loadingMore = TextWidget(IKey.str(localize("resourcify.browse.loading_more")))
                .height(20).margin(0, 0, 0, CARD_GAP).color(style.textSecondary)
            resultsList.child(loadingMore)
            loadMoreBtn = loadingMore
        }
        val query = currentQuery
        val offset = results.offset
        val typeAtRequest = currentType
        val folderAtRequest = packsFolder
        val sortAtRequest = currentSort
        val categoriesAtRequest = selectedCategories.toList()
        val mcVersionsAtRequest = currentMcVersions
        fun display(page: List<IProject>?, total: Int) {
            if (request != searchGeneration) return
            loadingPage = false
            if (!append) resultsList.removeAll()
            else loadMoreBtn?.let { resultsList.remove(it); loadMoreBtn = null }
            val projects = when {
                restore?.results != null -> results.projects
                page == null -> {
                    results.retry = true
                    emptyList()
                }
                else -> results.append(page, total)
            }
            if (projects.isNotEmpty()) {
                val platformId = provider.getPlatformId()
                val installs = InstalledPackLookup.projects(typeAtRequest, folderAtRequest, platformId)
                projects.forEach { project ->
                    resultsList.child(buildCard(project, typeAtRequest, folderAtRequest, sourceParent, platformId,
                        mcVersionsAtRequest.firstOrNull(), style, installs[project.getId()].orEmpty()))
                }
            }
            if (results.retry) {
                val retryAppend = results.projects.isNotEmpty()
                val retry = SimpleButton().left(0).right(10).height(20).margin(0, 0, 0, CARD_GAP).sodiumButton(style)
                    .overlay(IKey.str(localize("resourcify.browse.retry", provider.getName())))
                    .onMousePressed { b -> if (b == 0) { loadPage(retryAppend); true } else false }
                resultsList.child(retry)
                loadMoreBtn = retry
                return
            }
            if (results.projects.isEmpty()) {
                resultsList.child(TextWidget(IKey.str(localize("resourcify.browse.no_results"))).color(style.textSecondary))
                if (currentMcVersions.isNotEmpty()) {
                    resultsList.child(SimpleButton().left(0).right(10).height(20).sodiumButton(style)
                        .overlay(IKey.str(localize("resourcify.browse.all_versions")))
                        .onMousePressed { b ->
                            if (b == 0) {
                                currentMcVersions = emptyList()
                                loadPage(false)
                                true
                            } else false
                        })
                }
                return
            }
            if (results.hasMore) {
                val btn = SimpleButton()
                    // Right margin clears the ListWidget scrollbar. Cards
                    // don't need this because their content uses
                    // right(INNER_PAD); the button is a single
                    // edge-to-edge overlay and would otherwise paint
                    // under the scrollbar track.
                    .left(0).right(10).height(20).margin(0, 0, 0, CARD_GAP)
                    .sodiumButton(style)
                    .overlay(IKey.str(localize("resourcify.browse.load_more", results.projects.size, results.total)))
                    .onMousePressed { b -> if (b == 0) { loadPage(append = true); true } else false }
                resultsList.child(btn)
                loadMoreBtn = btn
                autoPage = true
            }
        }
        if (restore?.results != null) {
            display(results.projects, results.total)
            val panel = resultsList.panel
            if (panel != null && panel.isValid) com.cleanroommc.modularui.widget.WidgetTree.resizeInternal(panel.resizer(), false)
            resultsList.scrollArea.scrollY?.scrollTo(resultsList.scrollArea, restore.scroll)
            previousScroll = restore.scroll
            return
        }
        MultiThreading.supplyAsync {
            provider.search(query, sortAtRequest, mcVersionsAtRequest, categoriesAtRequest, offset, typeAtRequest)
        }.whenComplete { result, error ->
            Minecraft.getMinecraft().func_152344_a {
                if (error != null) VintageResourcify.LOG.warn("Search failed", error)
                display(result?.projects, result?.totalCount ?: 0)
            }
        }
    }

    // Browsing and downloading shaders does not require a shader renderer.
    // Keep "Resource Packs" on a single line at default font scale.
    val shadersAvailable = Config.instance.shaderPacksEnabled
    val packsTab = SimpleButton().size(112, 18)
        .sodiumTab(style) { currentType == ProjectType.RESOURCE_PACK }
    val shadersTab = SimpleButton().size(112, 18)
        .sodiumTab(style) { currentType == ProjectType.IRIS_SHADER }

    packsTab.overlay(IKey.str(localize("resourcify.browse.tab.resource_packs")))
    shadersTab.overlay(IKey.str(localize("resourcify.browse.tab.shaders")))

    // Compact pill: a centered overlay label that reflects selection state.
    // We localize at display time so services can hand back raw i18n keys
    // (Modrinth returns "resourcify.browse.sort.relevance" and friends).
    // IKey.dynamic re-evaluates each frame, so toggling state updates the
    // visible label without rebuilding the widget.
    fun filterPill(
        displayName: String,
        isSelected: () -> Boolean,
        onToggle: () -> Unit,
    ): SimpleButton {
        // Right margin clears the filtersList scrollbar (~6px); without it,
        // the pill's right edge paints under the scroll track.
        val btn = SimpleButton().left(0).right(7).height(OPTION_HEIGHT).margin(0, 0, 1, 1)
            .sodiumButton(style, isSelected)
        btn.overlay(IKey.dynamic {
            val resolved = industries.angelic.vintageresourcify.util.localizeOrDefault(displayName, displayName)
            if (isSelected()) "\u00a7f\u00a7l$resolved\u00a7r" else "\u00a7f$resolved\u00a7r"
        })
        btn.onMousePressed { b -> if (b == 0) { onToggle(); loadPage(append = false); true } else false }
        return btn
    }

    // Re-fetch categories from the current service for the current type
    // and rebuild the filter sidebar. The sidebar is fully driven by the
    // service contract (getCategories + getSortOptions) so adding a new
    // platform requires no UI changes.
    // Assigned after rebuildFilters, whose platform dropdown calls it.
    var selectService: (IService) -> Unit = {}

    fun rebuildFilters(restoreScroll: Int = 0) {
        val generation = ++filtersGeneration
        filtersList.scrollArea.scrollY?.scrollTo(filtersList.scrollArea, 0)
        filtersList.removeAll()
        versionDropdownHolder.removeAll()

        // Platform dropdown: same shape as the MC-version one below. Picking
        // a new platform throws away the current filter state (its categories
        // and sort keys are platform-specific) and reloads.
        versionDropdownHolder.child(
            SingleLineText(localize("resourcify.browse.platform"), bold = true).color(style.textPrimary).top(0).left(0).widthRel(1f).height(10)
        )
        val availableServices = ServiceRegistry.getServices(currentType)
        val platformButton = SimpleButton().widthRel(1f).height(SELECTOR_HEIGHT).top(PLATFORM_BUTTON_TOP).left(0).sodiumButton(style)
        platformButton.overlay(IKey.dynamic { selectorText(service.getName(), platformButton.area.w()) }).onMousePressed { b ->
            if (b == 0) choices.show(platformButton, availableServices, service, { it.getName() }) {
                if (it !== service) selectService(it)
            }
            b == 0
        }
        platformButton.tooltip().addLine(IKey.dynamic { service.getName() })
        versionDropdownHolder.child(platformButton)

        versionDropdownHolder.child(
            SingleLineText(localize("resourcify.browse.minecraft_version"), bold = true).color(style.textPrimary).top(VERSION_LABEL_TOP).left(0).widthRel(1f).height(10)
        )

        val versionPlaceholder = TextWidget(IKey.str("§7${localize("resourcify.project.loading_versions")}§r")).color(style.textSecondary)
            .top(VERSION_BUTTON_TOP).left(0).widthRel(1f).height(SELECTOR_HEIGHT)
        versionDropdownHolder.child(versionPlaceholder)
        val typeAtVersions = currentType
        val serviceAtVersions = service
        providerRequest { serviceAtVersions.getMinecraftVersions() }.exceptionally { emptyMap() }.thenAccept { versions ->
            Minecraft.getMinecraft().func_152344_a {
                if (generation != filtersGeneration || typeAtVersions != currentType || serviceAtVersions !== service) return@func_152344_a
                val current = Platform.getMcVersion()
                val button = choices.versionSelector(
                    versions + (currentMcVersions + current).associateWith { versions[it] ?: it },
                    { currentMcVersions.firstOrNull() },
                ) { id ->
                    currentMcVersions = listOfNotNull(id)
                    loadPage(append = false)
                }.top(VERSION_BUTTON_TOP).left(0)
                versionDropdownHolder.remove(versionPlaceholder)
                versionDropdownHolder.child(button)
                if (versionDropdownHolder.isValid) versionDropdownHolder.scheduleResize()
            }
        }

        // Sort group: synchronous list from the service.
        val sortOptions = service.getSortOptions()
        if (sortOptions.isNotEmpty()) {
            filtersList.child(TextWidget(IKey.str("§l${localize("resourcify.browse.sort_by")}§r")).color(style.textPrimary).margin(0, 2, 0, 2))
            for ((id, label) in sortOptions) {
                val pill = filterPill(label, { id == currentSort }) { currentSort = id }
                filtersList.child(pill)
            }
        }

        // Categories: async because services may need a network round-trip
        // (Modrinth caches the tag dump). Show a loading line until ready.
        val loadingMarker = TextWidget(IKey.str("§7${localize("resourcify.browse.loading_categories")}§r")).color(style.textSecondary).margin(0, 4, 0, 2)
        filtersList.child(loadingMarker)
        val typeAtRequest = currentType
        val serviceAtRequest = service
        providerRequest { serviceAtRequest.getCategories(typeAtRequest) }.exceptionally { emptyMap() }.thenAccept { groups ->
            Minecraft.getMinecraft().func_152344_a {
                if (generation != filtersGeneration || typeAtRequest != currentType || serviceAtRequest !== service) return@func_152344_a
                filtersList.remove(loadingMarker)
                fun category(id: String, label: String) {
                    filtersList.child(filterPill(label, { id in selectedCategories }) {
                        if (!selectedCategories.add(id)) selectedCategories.remove(id)
                    })
                }
                // Keep active filters removable even if the provider lost them or failed to load.
                val missing = selectedCategories - groups.values.flatMap { it.keys }.toSet()
                missing.forEach { category(it, it) }
                if (groups.isEmpty() && missing.isEmpty()) {
                    filtersList.child(TextWidget(IKey.str("§7${localize("resourcify.browse.no_categories")}§r")).color(style.textSecondary))
                }
                for ((groupName, members) in groups) {
                    if (members.isEmpty()) continue
                    val header = TextWidget(IKey.str("§l${groupName.replaceFirstChar { it.uppercase() }}§r"))
                        .color(style.textPrimary).margin(0, 6, 0, 2)
                    filtersList.child(header)
                    members.forEach { (id, name) -> category(id, name) }
                }
                if (restoreScroll > 0 && filtersList.scrollArea.scrollY?.scroll == 0) {
                    filtersList.scrollAfterResize(restoreScroll)
                }
            }
        }
    }

    // A new platform throws away the current filter state (its categories and sort keys are platform-specific)
    // and reloads.
    selectService = { svc ->
        if (svc !== service) {
            service = svc
            currentSort = service.getSortOptions().keys.firstOrNull().orEmpty()
            selectedCategories.clear()
            currentMcVersions = listOf(Platform.getMcVersion())
            rebuildFilters()
            loadPage(append = false)
        }
    }

    fun switchType(t: ProjectType) {
        if (t == currentType) return
        tabs[currentType] = snapshot()
        choices.dismiss()
        navigation.forward = null
        currentType = t
        val tab = tabs.remove(t)
        service = tab?.service ?: ServiceRegistry.getDefaultService(t)
        currentSort = tab?.sort ?: service.getSortOptions().keys.firstOrNull().orEmpty()
        selectedCategories.clear()
        selectedCategories.addAll(tab?.categories.orEmpty())
        currentMcVersions = tab?.versions ?: listOf(Platform.getMcVersion())
        searchBox.text = tab?.query.orEmpty()
        packsFolder = when (t) {
            initialType -> initialFolder
            ProjectType.IRIS_SHADER -> ShaderGuiHelper.getShaderpacksFolder()
            else -> Minecraft.getMinecraft().resourcePackRepository.dirResourcepacks
        }
        rebuildFilters(tab?.filterScroll ?: 0)
        loadPage(append = false, restore = tab)
    }
    packsTab.onMousePressed { b -> if (b == 0) { switchType(ProjectType.RESOURCE_PACK); true } else false }
    shadersTab.onMousePressed { b -> if (b == 0) { switchType(ProjectType.IRIS_SHADER); true } else false }

    val tabRow = Flow.row().top(6).left(10).height(18)
        .sodiumTransparent()
        .child(packsTab.margin(0, 4, 0, 0))
        .apply { if (shadersAvailable) child(shadersTab) }

    val closeButton = SimpleButton()
        .top(CLOSE_BUTTON_TOP).right(CLOSE_BUTTON_RIGHT).size(CLOSE_BUTTON_SIZE, CLOSE_BUTTON_SIZE)
        .disableThemeBackground(true)
        .disableHoverThemeBackground(true)
        .overlay(CloseButtonDrawable(false))
        .hoverOverlay(CloseButtonDrawable(true))
        .onMousePressed { b ->
            if (b == 0) {
                closeLikeEscape("browse-close-button")
                true
            } else false
        }
    closeButton.tooltip().addLine(localize("resourcify.screens.close"))

    val configButton = SimpleButton()
        .top(CONFIG_BUTTON_TOP).right(CONFIG_BUTTON_RIGHT).size(CONFIG_BUTTON_SIZE, CONFIG_BUTTON_SIZE)
        .disableThemeBackground(true)
        .disableHoverThemeBackground(true)
        .overlay(ConfigButtonDrawable(false))
        .hoverOverlay(ConfigButtonDrawable(true))
        .onMousePressed { b ->
            if (b == 0) {
                // Show a newly chosen default platform as soon as this screen is back.
                val defaultBefore = Config.instance.defaultService
                openConfigScreen {
                    if (Config.instance.defaultService != defaultBefore) {
                        selectService(ServiceRegistry.getDefaultService(currentType))
                    }
                }
                true
            } else false
        }
    configButton.tooltip().addLine(localize("resourcify.config.title"))

    // Search fires automatically on idle via the tick-driven debounce below;
    // Enter still triggers an immediate search through searchBox's key handler.
    val searchRow = Flow.row().top(28).left(10).right(10).height(16)
        .sodiumTransparent()
        .child(searchBox.heightRel(1f).widthRel(1f))

    triggerSearch = { loadPage(append = false) }
    // Search-as-you-type. Runs on every client tick (~20Hz) via MUI2's per-
    // widget onUpdate hook. We rely on currentQuery being kept in sync inside
    // loadPage(!append), so a fire only happens when the visible text has
    // actually diverged from what was last searched.
    searchBox.onUpdateListener { _ ->
        val area = resultsList.scrollArea
        val scroll = area.scrollY
        val pos = scroll?.scroll ?: 0
        val current = searchBox.text ?: ""
        if (!loadingPage && current == currentQuery && seenRevision != InstalledPackLookup.revision) {
            seenRevision = InstalledPackLookup.revision
            if (results.projects.isNotEmpty()) loadPage(false, snapshot())
        } else if (autoPage && current == currentQuery && scroll != null && pos > previousScroll &&
            pos + scroll.getVisibleSize(area) + CARD_HEIGHT >= scroll.scrollSize) {
            loadPage(append = true)
        }
        previousScroll = pos
        if (current != lastObservedText) {
            lastObservedText = current
            lastKeystrokeMs = System.currentTimeMillis()
        } else if (lastKeystrokeMs >= 0 && current != currentQuery
            && System.currentTimeMillis() - lastKeystrokeMs >= DEBOUNCE_MS) {
            loadPage(append = false)
        }
    }
    versionDropdownHolder.top(50).left(10).width(120).height(SELECTORS_HEIGHT)
        .sodiumTransparent()
    filtersList.top(50 + SELECTORS_HEIGHT + 6).left(10).width(120).bottom(10)
        .sodiumTransparent()
    resultsList.top(50).left(140).right(10).bottom(10)
        .sodiumTransparent()
        .child(TextWidget(IKey.str(localize("resourcify.common.loading"))).color(style.textSecondary))
    rebuildFilters()
    loadPage(append = false)

    mainPanel.full()
        .sodiumSurface(style.screenScrim)
        .child(tabRow)
        .child(searchRow)
        .child(filtersList)
        .child(resultsList)
        .child(versionDropdownHolder)
        .child(configButton)
        .child(closeButton)
})

/** Rewrap at the final widget width, including after a live GUI-scale change. */
private class CardSummary(text: String) : TextWidget<CardSummary>(IKey.str(text)) {
    private val source = text.replace('\n', ' ').replace('\r', ' ')
    private var displayed = source

    override fun postResize() {
        super.postResize()
        val font = Minecraft.getMinecraft().fontRenderer
        val width = area.paddedWidth().coerceAtLeast(12)
        @Suppress("UNCHECKED_CAST")
        val lines = font.listFormattedStringToWidth(source, width) as List<String>
        displayed = if (lines.size <= 2) source else {
            val second = font.trimStringToWidth(lines[1] + " " + lines[2], width - font.getStringWidth("..."))
            lines[0] + "\n" + second.trimEnd() + "..."
        }
    }

    override fun checkString(): String = displayed
}

/** Project result card: thumbnail + title + author + summary, clickable. */
private fun buildCard(
    project: IProject,
    type: ProjectType,
    packsFolder: File,
    sourceParent: GuiScreen?,
    platformId: String,
    initialMcVersion: String?,
    style: ResourcifyStyle.Palette,
    copies: List<InstalledPackLookup.Install>,
): IWidget {
    val card = SimpleButton()
    fun openProject() {
        VintageResourcify.LOG.info(
            "BrowseScreen card clicked: {} (id={})",
            project.getName(), project.getId(),
        )
        // ClientGUI.open immediately calls displayGuiScreen. Opening from
        // inside MUI2's mouse dispatch can leave the new wrapper visible
        // while ClientScreenHandler.currentScreen is invalidated, so do a
        // real tick defer instead of Minecraft.func_152344_a (which runs
        // immediately when already on the client thread).
        val clickedFrom = Minecraft.getMinecraft().currentScreen
        ClientGuiTasks.runNextClientTick {
            if (Minecraft.getMinecraft().currentScreen !== clickedFrom) {
                VintageResourcify.LOG.info(
                    "Skipping stale project open for {} because current screen changed",
                    project.getId(),
                )
                return@runNextClientTick
            }
            try {
                val newScreen = ProjectScreen(project, type, packsFolder, sourceParent, platformId, initialMcVersion)
                // Go through MUI2's official entry point so UISettings,
                // recipe-viewer integration, etc. get wired up. Calling
                // displayGuiScreen on a hand-constructed wrapper skips
                // that and crashes on the first mouse press (NEI ghost
                // ingredient check reads UISettings).
                ClientGUI.open(newScreen)
            } catch (t: Throwable) {
                VintageResourcify.LOG.error("Opening ProjectScreen threw", t)
            }
        }
    }
    val click = { btn: Int ->
        if (btn == 0) {
            (ModularScreen.getCurrent() as? BrowseScreen)?.forward = ::openProject
            openProject()
            true
        } else false
    }
    val textLeft = INNER_PAD + ICON_SIZE + 10
    val fr = Minecraft.getMinecraft().fontRenderer
    val installed = copies.isNotEmpty()
    val installedLabel = InstalledPackLookup.status(type, copies)
    val installedWidth = (fr.getStringWidth(installedLabel) + 1).coerceAtMost(60)
    val authorRight = INNER_PAD + if (installed) installedWidth + 6 else 0
    val rawAuthor = localize(
        "resourcify.browse.project_stats",
        project.getAuthor(),
        project.getDownloads().formatCompact(),
    )
    // Vertically center the icon and right-side text column inside the
    // CARD_HEIGHT box. The text column is 36px tall (title 10 + author 9 +
    // summary 17), centered.
    val iconTop = (CARD_HEIGHT - ICON_SIZE) / 2
    val textBlockH = 36
    val textTop = (CARD_HEIGHT - textBlockH) / 2
    val content = NonHoverableContainer()
        .widthRel(1f).heightRel(1f)
        .sodiumTransparent()
        .child(
            AsyncIcon(project.getIconUrl(), ICON_SIZE)
                .top(iconTop).left(INNER_PAD)
        )
        .child(
            SingleLineText(project.getName(), bold = true)
                .top(textTop).left(textLeft).right(INNER_PAD).height(10)
                .color(style.textPrimary)
        )
        .child(
            SingleLineText(rawAuthor)
                .top(textTop + 11).left(textLeft).right(authorRight).height(9)
                .color { if (card.isHovering) style.textSecondaryHover else style.textSecondary }
        )
        .apply {
            if (installed) child(
                SingleLineText(installedLabel)
                    .top(textTop + 11).right(INNER_PAD).width(installedWidth).height(9)
                    .color(style.accent)
            )
        }
        .child(
            CardSummary(project.getSummary().take(512))
                .top(textTop + 22).left(textLeft).right(INNER_PAD).height(18)
                .color(style.textPrimary)
                .alignment(com.cleanroommc.modularui.utils.Alignment.TopLeft)
        )

    return card
        .widthRel(1f).height(CARD_HEIGHT).margin(0, 0, 0, CARD_GAP)
        .background(ResourcifyStyle.dynamicRect { if (card.isHovering) style.rowHover else style.rowIdle })
        .disableHoverThemeBackground(true)
        .overlay()
        .child(content)
        .onMousePressed(click)
}
