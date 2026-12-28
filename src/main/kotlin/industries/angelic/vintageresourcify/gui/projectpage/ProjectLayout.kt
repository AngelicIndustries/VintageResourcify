package industries.angelic.vintageresourcify.gui.projectpage

/** All dimensions are in scaled GUI pixels. */
internal data class ProjectLayout(val width: Int, val height: Int) {
    val stacked = width < 380
    val pageWidth = minOf(width - 20, 740)
    val left = (width - pageWidth) / 2
    val right = left + pageWidth
    val versionWidth = if (stacked) pageWidth else (pageWidth * 2 / 5).coerceIn(156, 224)
    val versionLeft = right - versionWidth
    val descriptionWidth = if (stacked) pageWidth else versionLeft - left - 10
    val quickWidth = minOf(160, pageWidth * 2 / 5)
    val dialogWidth = minOf(width - 16, 496)
    val dialogHeight = minOf(height - 16, 380)
    val textWidth = dialogWidth - 20
    val buttonTop = dialogHeight - 28
    val notesTop = 57
    fun notesHeight(hasStatus: Boolean, extraRow: Boolean = false) =
        buttonTop - 6 - notesTop - (if (hasStatus) 24 else 0) - (if (extraRow) 24 else 0)
}

/** Reserve the right-hand actions first so the status cannot overlap them. */
internal class ManageLayout(width: Int, manage: Boolean, enable: Boolean, delete: Boolean) {
    val shortLabel = width < 374
    val manageWidth = when {
        !shortLabel -> 122
        width < 320 -> 50
        else -> 62
    }
    val enableWidth = if (width < 320) 50 else 62
    val deleteWidth = 46
    val manageInset = if (enable) enableWidth + 6 else 0
    val deleteInset = manageInset + if (manage) manageWidth + 6 else 0
    val statusInset = deleteInset + if (delete) deleteWidth + 6 else 0
    val statusWidth = width - 54 - statusInset
}
