package industries.angelic.vintageresourcify.gui

import org.junit.Assert.*
import org.junit.Test

class ReleaseInfoTest {
    @Test fun datesPreservePublishedDayAndRejectBadMetadata() {
        assertEquals("2026-01-01", releaseDay("2026-01-01T00:10:00+02:00"))
        assertEquals("2024-02-29", releaseDay("2024-02-29T15:30:00.341Z"))
        assertEquals("2023-05-01", releaseDay("2023-05-01"))
        assertNull(releaseDay("2025-02-29"))
        assertNull(releaseDay("unknown"))
        assertNull(releaseDay(null))
    }

    @Test fun compactTagsPrioritizeRealMatchesAndCountUniqueOmissions() {
        val tags = (1..100).map { "1.$it" } + listOf("", "1.7.10", "1.7.10")
        assertEquals("1.7.10, 1.1, 1.2, 1.3  (+97)", compactTags(tags, "1.7.10"))
        assertEquals("1.6, 1.8", compactTags(listOf("1.6", "1.8"), "1.7.10"))
        assertEquals("?", compactTags(emptyList(), "1.7.10"))
    }

    @Test fun versionMenusPinOnlyAvailableVersionsAndSortNumerically() {
        val versions = listOf("1.9", "1.10", "", "1.9", "1.7.10", "1.7.2")
        assertEquals(listOf("1.7.10", null, "1.10", "1.9", "1.7.2"), versionOptions(versions, "1.7.10"))
        assertEquals(listOf(null, "1.10", "1.9"), versionOptions(versions.take(3), "1.7.10"))
        assertEquals(listOf<String?>(null), versionOptions(emptyList(), "1.7.10"))
    }

    @Test fun releaseMetadataUsesBinaryUnitsAndOmitsMissingFields() {
        assertEquals("Minecraft: 1.7.10 · Release · 553.4 KiB", releaseSummary("Release", 566668, "Minecraft: 1.7.10"))
        assertEquals("Beta · 1.0 MiB", releaseSummary("Beta", 1048576))
        assertEquals("Beta", releaseSummary("Beta", -1))
        assertEquals("Release", releaseSummary("Release", null))
        assertEquals("0 B", formatFileSize(0))
    }
}
