package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.vintageresourcify.gui.OPTION_HEIGHT
import industries.angelic.vintageresourcify.gui.SELECTOR_HEIGHT

/** Drawing and input share the same bounds, including at the minimum 320 × 240 GUI size. */
internal class SettingsLayout(width: Int, height: Int, labelWidth: Int) {
    val panelW = minOf(400, width - 24)
    val panelH = minOf(282, height - 24)
    val panelX = (width - panelW) / 2
    val panelY = (height - panelH) / 2
    val contentX = panelX + 10
    val contentW = panelW - 20
    val trackW = 120
    val trackX = contentX + minOf(labelWidth + 12, contentW - trackW)
    val trackY = panelY + 43
    val menuY = trackY + SELECTOR_HEIGHT + 2
    val tabsY = trackY + SELECTOR_HEIGHT + 6
    val tabW = minOf(100, (contentW - 8) / 3)
    val updatesTabX = contentX
    val ignoredTabX = updatesTabX + tabW + 4
    val contentY = tabsY + SELECTOR_HEIGHT + 4
    val bottomY = panelY + panelH - SELECTOR_HEIGHT - 10
    val contentH = bottomY - contentY - 6
    val menuRows = ((bottomY - menuY - 8) / OPTION_HEIGHT).coerceAtLeast(1)

    val closeX = contentX
    val closeW = 58
    val checkW = 58
    val checkX = contentX + contentW - checkW
    val preferenceW = minOf(96, checkX - closeX - closeW - 10)
    val preferenceX = checkX - preferenceW - 5

    val actionY = contentY + contentH - SELECTOR_HEIGHT - 8
    val ignoreX = contentX + 8
    val ignoreW = minOf(96, (contentW - 108) / 2)
    val updateW = 92
    val updateX = contentX + contentW - updateW - 8
    val changesX = ignoreX + ignoreW + 4
    val changesW = minOf(88, updateX - changesX - 4)
    val restoreW = 70
    fun restoreX(inset: Int) = contentX + contentW - inset - restoreW - 7
    fun restoreY(rowY: Int) = rowY + (IGNORED_ROW_HEIGHT - SELECTOR_HEIGHT) / 2

    companion object {
        const val IGNORED_ROW_HEIGHT = 38
    }
}
