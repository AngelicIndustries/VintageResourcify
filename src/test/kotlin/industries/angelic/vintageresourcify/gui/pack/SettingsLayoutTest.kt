package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.vintageresourcify.gui.OPTION_HEIGHT
import industries.angelic.vintageresourcify.gui.SELECTOR_HEIGHT
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLayoutTest {
    @Test fun actionsMenusAndFootersStaySeparateOnResize() {
        for (width in 320..640) for (height in 240..312) for (label in listOf(32, 94, 300)) {
            with(SettingsLayout(width, height, label)) {
                assertTrue(trackX >= contentX && trackX + trackW <= contentX + contentW)
                assertTrue(menuY + menuRows * OPTION_HEIGHT + 4 <= bottomY)
                assertTrue(ignoredTabX + 2 * tabW + 4 <= contentX + contentW)
                assertTrue(actionY >= contentY + 48 && actionY + SELECTOR_HEIGHT < bottomY)
                assertTrue(ignoreX + ignoreW < changesX && changesX + changesW < updateX)
                assertTrue(ignoreW >= 84 && changesW >= 64 && updateX + updateW < contentX + contentW)
                assertTrue(closeX + closeW < preferenceX && preferenceX + preferenceW < checkX)
                assertTrue(checkX + checkW <= contentX + contentW)
                assertTrue(restoreY(contentY) + SELECTOR_HEIGHT < contentY + SettingsLayout.IGNORED_ROW_HEIGHT)
            }
        }
    }
}
