package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.vintageresourcify.util.LocalIndex
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class LocalIndexRenameTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun legacyEntriesFollowRunningMinecraftWithoutChangingExistingTracks() {
        val root = temporary.newFolder()
        val registry = File(root, LocalIndex.INDEX_FILENAME)
        registry.writeText("""{"entries":[
            {"fileName":"Faithful 32x - 1.7.10.zip","platform":"modrinth","projectId":"w0TnApzs","sha1":"hash","allowPrereleases":false},
            {"fileName":"shader.zip","platform":"curseforge","projectId":"2","sha1":"other","ignoredVersion":"skip"},
            {"fileName":"pinned.zip","platform":"modrinth","projectId":"3","updateTrack":"1.12"},
            {"fileName":"any.zip","platform":"modrinth","projectId":"4","updateTrack":null},
            {"fileName":"old-any.zip","platform":"modrinth","projectId":"5","installedVersion":"v1","minecraftVersions":["1.7.10"]}
        ]}""")
        val index = LocalIndex.forFolder(root)
        val entries = index.listEntries()
        assertEquals(listOf("1.7.10", "1.7.10", "1.12", null, null), entries.map { it.updateTrack })
        assertEquals("skip", entries[1].ignoredVersion)

        index.setUpdateTrack(entries[0].fileName, null)
        // Read the persisted data through a fresh index, bypassing the per-folder cache.
        val reopened = temporary.newFolder()
        registry.copyTo(File(reopened, LocalIndex.INDEX_FILENAME))
        val saved = LocalIndex.forFolder(reopened).listEntries()
        assertEquals(entries[0].copy(updateTrack = null), saved[0])
        assertEquals(entries.drop(1), saved.drop(1))
    }

    @Test fun recordingWithoutVersionMetadataDefaultsToRunningMinecraftAndKeepsSubsequentAny() {
        val root = temporary.newFolder()
        val file = File(root, "pack.zip").apply { writeText("fixture") }
        val index = LocalIndex.forFolder(root)
        index.record(file, "modrinth", "project")
        assertEquals("1.7.10", index.lookupByFileName(file)?.updateTrack)
        index.setUpdateTrack(file, null)
        index.record(file, "modrinth", "project", previous = index.lookupByFileName(file))
        assertNull(index.lookupByFileName(file)!!.updateTrack)
    }

    @Test fun deletingNestedPackPreservesTheSameNamedRootCopy() {
        val root = temporary.newFolder()
        val original = File(root, "same.zip").apply { writeText("original") }
        val nested = File(root, "folder/same.zip").apply { parentFile.mkdirs(); writeText("other") }
        val index = LocalIndex.forFolder(root)
        index.record(original, "modrinth", "root")
        assertNull(index.lookupByFileName(nested))
        index.record(nested, "modrinth", "nested")
        assertEquals(2, index.listEntries().size)
        assertTrue(nested.delete())
        index.remove(nested)
        assertEquals("root", index.listEntries().single().projectId)
        assertEquals("original", original.readText())
    }

    @Test fun renameKeepsEveryUpdatePreferenceAndIdentity() {
        val root = temporary.newFolder("packs")
        val folder = File(root, "Folder").apply { mkdir() }
        val old = File(folder, "old.zip").apply { writeText("fixture") }
        File(root, ".resourcify-index.json").writeText("""{"entries":[{
            "fileName":"Folder/old.zip", "sha1":"fixture-hash", "platform":"modrinth",
            "projectId":"project", "installedVersion":"v1", "minecraftVersions":["1.7.10"],
            "updateTrack":"1.7.10", "installedReleaseDate":"2025-01-01", "ignoredVersion":"v2",
            "ignoredUpdates":[], "remoteFileId":"remote-file"
        }]}""")
        val index = LocalIndex.forFolder(root)
        val before = index.lookupByFileName(old)!!
        val next = File(folder, "renamed.zip")
        Files.move(old.toPath(), next.toPath())
        index.rename(old, next)
        assertNull(index.lookupByFileName(old))
        assertEquals(before.copy(fileName = "Folder/renamed.zip"), index.lookupByFileName(next))
        val saved = File(root, ".resourcify-index.json").readText()
        assertTrue(saved.contains("Folder/renamed.zip"))
        assertFalse(saved.contains("Folder/old.zip"))
        assertEquals("v2", index.lookupByFileName(next)?.ignoredVersion)
    }

    @Test fun identicalCopiesAreNotRenamesUntilThereIsOnlyOneUnclaimedMatch() {
        val root = temporary.newFolder()
        val first = File(root, "first.zip").apply { writeText("identical") }
        val claimed = first.copyTo(File(root, "second.zip"))
        val other = first.copyTo(File(root, "other.zip"))
        val index = LocalIndex.forFolder(root)
        index.record(first, "modrinth", "first")
        index.record(claimed, "modrinth", "second")
        assertNull(index.lookupByFile(other))
        val moved = File(root, "Folder/first.zip").apply { parentFile.mkdir() }
        Files.move(first.toPath(), moved.toPath())
        val candidates = listOf(moved, other, claimed)
        index.reconcileFiles(candidates)
        assertNull(index.lookupByFileName(moved))
        assertNull(index.lookupByFileName(other))
        assertTrue(other.delete())
        index.reconcileFiles(candidates + moved)
        assertEquals("first", index.lookupByFileName(moved)?.projectId)
        assertEquals("second", index.lookupByFileName(claimed)?.projectId)
    }

    @Test fun twoMissingIdenticalRecordsCannotBothMigrateToOneFile() {
        val root = temporary.newFolder()
        val index = LocalIndex.forFolder(root)
        for (name in listOf("one.zip", "two.zip")) {
            val file = File(root, name).apply { writeText("same") }
            index.record(file, "example", name)
            assertTrue(file.delete())
        }
        val candidate = File(root, "three.zip").apply { writeText("same") }
        index.reconcileFiles(listOf(candidate))
        assertNull(index.lookupByFileName(candidate))
        assertNull(index.lookupByFile(candidate))
    }
}
