package industries.angelic.vintageresourcify.gui.projectpage

import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.util.InstalledPackLookup
import industries.angelic.vintageresourcify.util.LocalIndex
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Proxy

class CopySelectionTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun version(sha: String = "") = Proxy.newProxyInstance(
        IVersion::class.java.classLoader, arrayOf(IVersion::class.java)
    ) { _, method, _ ->
        when (method.name) {
            "getProjectId" -> "project"
            "getVersionNumber", "getName" -> "2"
            "getFileName" -> "same.zip"
            "getSha1" -> sha
            else -> error(method.name)
        }
    } as IVersion

    @Test fun sameNameCopiesHaveDistinctPathsAndIndependentState() {
        val roots = listOf("A", "B").map { temporary.newFolder(it, "packs") }
        val paths = roots.map { File(it, "same.zip").apply { writeText("same bytes") } }
        for (file in paths) LocalIndex.forFolder(file.parentFile).record(file, "modrinth", "project")
        val nested = File(roots.first(), "sub/same.zip").apply { parentFile.mkdir(); writeText("other bytes") }
        LocalIndex.forFolder(roots.first()).record(nested, "modrinth", "project")

        val installs = InstalledPackLookup.installs(roots + roots.first(), "modrinth")
        assertEquals(3, installs.size)
        assertTrue(InstalledPackLookup.installs(roots, "modrinth", "unrelated").isEmpty())
        assertTrue(InstalledPackLookup.installs(roots, "other").isEmpty())

        val same = InstalledPackLookup.matching(installs, "modrinth", version(installs.first().entry.sha1!!))
        assertEquals(paths, same.map { it.file })
        val selection = CopySelection(same, same.last())
        assertEquals(paths.last(), selection.selected!!.file)
        assertEquals(listOf("A/packs/same.zip", "B/packs/same.zip"), selection.labels)
        selection.select(same.first())
        val selected = selection.selected!!
        assertEquals(paths.first(), selected.file)
        selected.file.delete()
        LocalIndex.forFolder(selected.folder).remove(selected.file)
        assertEquals(listOf(nested, paths.last()), InstalledPackLookup.installs(roots, "modrinth").map { it.file })
    }

    @Test fun nestedLegacyCopiesUseBasenameOnlyIfHashCannotIdentifyTheFile() {
        val entry = LocalIndex.Entry("folder/same.zip", "abc", "modrinth", "project")
        fun matches(file: LocalIndex.Entry, sha: String) =
            InstalledPackLookup.isVersionInstalled(listOf(file), "modrinth", version(sha))
        assertTrue(matches(entry, ""))
        assertFalse(matches(entry, "different"))
        assertTrue(matches(entry.copy(fileName = "other.zip"), "ABC"))
        assertFalse(matches(entry.copy(installedVersion = "another release"), "ABC"))
        assertFalse(matches(entry.copy(projectId = "another project"), "abc"))
        assertFalse(matches(entry.copy(platform = "another platform"), "abc"))
    }

    @Test fun changingCopiesNeverSelectsAnUnrelatedInstall() {
        val root = temporary.newFolder()
        val entry = LocalIndex.Entry("pack.zip", "a", "modrinth", "project")
        val install = InstalledPackLookup.Install(root, File(root, entry.fileName), entry)
        val copies = CopySelection(listOf(install))
        assertThrows(IllegalArgumentException::class.java) {
            copies.select(install.copy(entry = entry.copy(sha1 = "changed")))
        }
        assertEquals(install, copies.selected)
        assertEquals("pack.zip", copies.label(install))
        assertNull(CopySelection(emptyList()).selected)
    }
}
