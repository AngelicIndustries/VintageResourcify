package industries.angelic.vintageresourcify.gui

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Keep the publisher's calendar day, including for timestamps near midnight. */
internal fun releaseDay(value: String?): String? {
    if (value.isNullOrBlank()) return null
    return try {
        LocalDate.parse(value, if ('T' in value) DateTimeFormatter.ISO_DATE_TIME else DateTimeFormatter.ISO_DATE).toString()
    } catch (_: DateTimeParseException) {
        null
    }
}

/** Include the current version when present. Do not imply compatibility across gaps. */
internal fun compactTags(tags: List<String>, current: String): String {
    val unique = tags.filter { it.isNotBlank() }.distinct()
    val shown = unique.sortedBy { it != current }.take(4)
    val more = unique.size - shown.size
    return shown.joinToString(", ").ifEmpty { "?" } + if (more > 0) "  (+$more)" else ""
}

/** Pin this client first when available, then offer an unfiltered view. */
internal fun versionOptions(versions: Collection<String>, current: String): List<String?> = buildList {
    if (current in versions) add(current)
    add(null)
    addAll(versions.filter { it.isNotBlank() && it != current }.distinct().sortedWith(::compareVersionDesc))
}

private fun compareVersionDesc(a: String, b: String): Int {
    val aParts = a.split(".", "-").mapNotNull { it.toIntOrNull() }
    val bParts = b.split(".", "-").mapNotNull { it.toIntOrNull() }
    val len = maxOf(aParts.size, bParts.size)
    for (i in 0 until len) {
        val av = aParts.getOrNull(i) ?: 0
        val bv = bParts.getOrNull(i) ?: 0
        if (av != bv) return bv.compareTo(av)
    }
    return b.compareTo(a)
}

internal fun formatFileSize(bytes: Long?): String? {
    if (bytes == null || bytes < 0) return null
    val units = arrayOf("B", "KiB", "MiB", "GiB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) "${bytes} B" else String.format(Locale.ROOT, "%.1f %s", value, units[unit])
}

internal fun releaseSummary(channel: String, size: Long?, compatibility: String? = null): String =
    listOfNotNull(compatibility, channel, formatFileSize(size)).joinToString(" · ")

/** Show the same release number as the row even when the provider gives the file another name. */
internal fun releaseTitle(name: String, number: String?): String = when {
    number.isNullOrBlank() || name.contains(number, ignoreCase = true) -> name
    name.isBlank() -> number
    else -> "$name ($number)"
}
