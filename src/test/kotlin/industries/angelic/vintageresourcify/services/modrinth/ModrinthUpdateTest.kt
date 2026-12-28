package industries.angelic.vintageresourcify.services.modrinth

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ModrinthUpdateTest {
    private fun build(number: String, minecraft: String, day: Int, channel: String = "release"): ModrinthVersion {
        val file = ModrinthVersion.File("", "pack.zip", ModrinthVersion.Hash("hash-$day"), true, null)
        return ModrinthVersion(number, number, listOf(file), "", channel, listOf("minecraft"),
            listOf(minecraft), 0, "2026-01-0${day}T01:00:00Z", "project", emptyList())
    }

    @Test fun anyTrackUsesPublicationTimeRegardlessOfVersionLabels() {
        val installed = build("v1.0", "1.7.10", 1)
        val matching = build("v2.0", "1.7.10", 2)
        for (label in listOf("v2.0", "v.2.0", "2.0", "other")) {
            val latest = build(label, "1.12", 3)
            assertSame(latest, latestModrinthUpdate(listOf(latest, installed, matching), installed, installed.getSha1()))
        }
    }

    @Test fun anyTrackLeavesCompatibilityAndChannelReviewToTheGui() {
        val installed = build("v2.0", "1.7.10", 1)
        val newer = build("v2.0", "1.12", 2, "beta")
        assertSame(newer, latestModrinthUpdate(listOf(installed, newer), installed, installed.getSha1()))
    }

    @Test fun anyTrackSkipsInstalledFilesAndDowngrades() {
        val installed = build("v1.0", "1.7.10", 2)
        val older = build("v3.0", "1.12", 1)
        val republished = build("v2.0", "1.12", 3)
        assertNull(latestModrinthUpdate(listOf(older), installed, installed.getSha1()))
        assertNull(latestModrinthUpdate(listOf(republished), installed, republished.getSha1()))
        assertNull(latestModrinthUpdate(emptyList(), installed, installed.getSha1()))
    }
}
