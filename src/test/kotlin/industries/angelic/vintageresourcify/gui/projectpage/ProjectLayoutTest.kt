package industries.angelic.vintageresourcify.gui.projectpage

import org.junit.Assert.*
import org.junit.Test

class ProjectLayoutTest {
    @Test fun scaledWindowsFitBothThePageAndTheDialog() {
        for (width in 320..1920) {
            for (height in listOf(240, 260, 425, 1080)) {
                with(ProjectLayout(width, height)) {
                    assertTrue(left >= 10 && right <= width - 10)
                    assertEquals(right, versionLeft + versionWidth)
                    if (stacked) {
                        assertEquals(pageWidth, descriptionWidth)
                        assertEquals(pageWidth, versionWidth)
                    } else {
                        assertTrue(descriptionWidth >= 190 && versionWidth >= 156)
                        assertEquals(versionLeft, left + descriptionWidth + 10)
                    }
                    assertTrue(dialogWidth <= width - 16 && dialogHeight <= height - 16)
                    assertTrue(notesHeight(true) >= 109)
                    assertTrue(notesHeight(true, true) >= 85)
                    assertEquals(buttonTop - 6, notesTop + notesHeight(false))
                    assertEquals(notesHeight(false), notesHeight(true) + 24)
                }
            }
        }
    }

    @Test fun managementActionsLeaveRoomForStatusAndGaps() {
        for (width in 284..476) {
            for (enable in listOf(true, false)) {
                val actions = ManageLayout(width, manage = true, enable = enable, delete = true)
                with(actions) {
                    assertTrue(statusWidth >= 64)
                    assertTrue(statusInset >= deleteInset + deleteWidth + 6)
                    assertTrue(deleteInset >= manageInset + manageWidth + 6)
                    if (enable) assertTrue(manageInset >= enableWidth + 6)
                }
            }
            assertEquals(0, ManageLayout(width, manage = false, enable = false, delete = true).deleteInset)
        }
    }
}
