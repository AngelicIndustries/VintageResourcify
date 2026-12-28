package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.IService
import industries.angelic.vintageresourcify.services.ExactFileLookup
import industries.angelic.vintageresourcify.util.PackSourceLookup
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.services.VersionType
import industries.angelic.vintageresourcify.util.Utils
import industries.angelic.vintageresourcify.util.LocalIndex
import industries.angelic.vintageresourcify.util.PackCompatibility
import industries.angelic.vintageresourcify.util.PackFiles
import industries.angelic.vintageresourcify.util.PackReplacement
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Proxy
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackUpdateTest {
    @get:Rule val temporary = TemporaryFolder()
    private val shader = ProjectType.IRIS_SHADER

    private fun version(tags: List<String> = listOf("1.7.10"), channel: VersionType = VersionType.RELEASE,
                        loaders: List<String> = listOf("iris"), sha: String = "", size: Long? = null): IVersion {
        return Proxy.newProxyInstance(IVersion::class.java.classLoader, arrayOf(IVersion::class.java)) { _, method, _ ->
            when (method.name) {
                "getMinecraftVersions" -> tags
                "getLoaders" -> loaders
                "getVersionType" -> channel
                "getProjectId" -> "project"
                "getVersionNumber", "getName" -> "2"
                "getFileName" -> "remote.zip"
                "getSha1" -> sha
                "getFileSize" -> size
                "getReleaseDate" -> "2026-10-01T00:00:00Z"
                else -> error(method.name)
            }
        } as IVersion
    }

    private fun pack(file: File, text: String, name: String = "shaders/shaders.properties"): File {
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry(name))
            it.write(text.toByteArray())
            it.closeEntry()
        }
        return file
    }

    @Test fun tagsAndReleasePreferencesAreIndependent() {
        assertEquals(PackCompatibility.MATCH, PackCompatibility.assess(shader, version()))
        assertEquals(PackCompatibility.UNKNOWN, PackCompatibility.assess(shader, version(emptyList())))
        assertEquals(PackCompatibility.DIFFERENT_LOADER, PackCompatibility.assess(shader, version(loaders = listOf("optifine"))))
        val unknown = version(channel = VersionType.fromName("unlisted"))
        assertEquals(PackCompatibility.UNKNOWN, PackCompatibility.assess(shader, unknown, true))
        assertEquals(PackCompatibility.UNKNOWN, PackCompatibility.assess(shader, unknown))
        for (channel in listOf(VersionType.ALPHA, VersionType.BETA)) {
            assertEquals(PackCompatibility.PRERELEASE, PackCompatibility.assess(shader, version(channel = channel)))
            assertEquals(PackCompatibility.MATCH, PackCompatibility.assess(shader, version(channel = channel), true))
            assertEquals(PackCompatibility.DIFFERENT_VERSION,
                PackCompatibility.assess(shader, version(listOf("1.20.1"), channel), true))
        }
    }

    @Test fun rejectInvalidArchivesAndWrongContent() {
        val resource = pack(temporary.newFile(), """{"pack":{"description":"Example","pack_format":1}}""", "pack.mcmeta")
        PackFiles.validate(resource, ProjectType.RESOURCE_PACK)
        val wrong = pack(temporary.newFile(), "shader")
        PackFiles.validate(wrong, shader)
        fun rejected(file: File, type: ProjectType) {
            assertTrue(runCatching { PackFiles.validate(file, type) }.exceptionOrNull() is PackFiles.Invalid)
        }
        rejected(resource, shader)
        rejected(pack(temporary.newFile(), "texture", "assets/minecraft/shaders/core/a.vsh"), shader)
        PackFiles.validate(pack(temporary.newFile(), "shader", "MyPack/shaders/program.fsh"), shader)
        rejected(wrong, ProjectType.RESOURCE_PACK)
        rejected(pack(temporary.newFile(), "{}", "pack.mcmeta"), ProjectType.RESOURCE_PACK)
        rejected(temporary.newFile().apply { writeText("Not a ZIP") }, shader)
    }

    @Test fun duplicateAndCollisionLeaveExistingFileIntact() {
        val folder = temporary.newFolder()
        val original = pack(File(folder, "Example.zip"), "old")
        val old = original.readBytes()
        val added = PackFiles.install(pack(PackFiles.stage(folder), "new"), original)
        assertFalse(added.duplicate)
        assertEquals("Example (2).zip", added.file.name)
        val same = added.file.copyTo(PackFiles.stage(folder), overwrite = true)
        val duplicate = PackFiles.install(same, File(folder, "Other.zip"))
        assertTrue(duplicate.duplicate)
        assertEquals(added.file, duplicate.file)
        assertArrayEquals(old, original.readBytes())
    }

    @Test fun rollbackAndUndoRestoreBytesAndPreferences() {
        val root = temporary.newFolder()
        val file = pack(File(root, "custom.zip"), "old")
        val original = file.readBytes()
        val index = LocalIndex.forFolder(root)
        index.record(file, "test", "project", updateTrack = "1.7.10")
        val before = index.lookupByFileName(file)!!
        fun prepare() = PackReplacement.prepare(root, file, before, pack(PackFiles.stage(root), "new"), shader, version())
        val failed = prepare()
        failed.publish()
        failed.rollback()
        assertArrayEquals(original, file.readBytes())
        assertEquals(before, index.lookupByFileName(file))
        val update = prepare()
        update.publish()
        update.finish()
        index.setPrereleases(file, true)
        val updated = index.lookupByFileName(file)!!
        assertEquals("2", LocalIndex.installedVersionLabel(updated))
        assertNotNull(updated.backup)
        val undo = PackReplacement.prepare(root, file, updated, PackFiles.stage(root), shader, null)
        undo.publish()
        undo.finish()
        assertEquals(before.copy(allowPrereleases = true), index.lookupByFileName(file))
        assertArrayEquals(original, file.readBytes())
        assertTrue(File(root, ".vr-backups").listFiles()!!.isEmpty())
    }

    @Test fun manualMatchingRequiresExactBytesAndDoesNotTrackWithoutConfirmation() {
        val root = temporary.newFolder()
        val file = pack(File(root, "custom.zip"), "contents")
        val index = LocalIndex.forFolder(root)
        val hash = Utils.getSha1(file)!!
        fun provider(id: String, result: String?) = Proxy.newProxyInstance(IService::class.java.classLoader,
            arrayOf(IService::class.java, ExactFileLookup::class.java)) { _, method, _ ->
            when (method.name) {
                "isProjectTypeSupported" -> true
                "getName", "getPlatformId" -> id
                "findExactFile" -> version(sha = result ?: error("offline"))
                else -> error(method.name)
            }
        } as IService
        val services = listOf(provider("offline", null), provider("wrong", "incorrect"))
        val unknown = PackSourceLookup.find(file, listOf(root), shader, services)
        assertNull(unknown.match)
        assertEquals("offline", unknown.failedProvider)
        val match = PackSourceLookup.find(file, listOf(root), shader, services + provider("exact", hash)).match!!
        assertTrue(match.stillMatches())
        assertEquals("exact", match.platform)
        assertTrue(index.listEntries().isEmpty())
        pack(file, "contents changed after the lookup")
        assertFalse(match.stillMatches())
        assertThrows(PackFiles.Invalid::class.java) { PackSourceLookup.find(file, emptyList(), shader, services) }
        assertThrows(PackFiles.Invalid::class.java) {
            PackSourceLookup.find(file, listOf(root), ProjectType.RESOURCE_PACK, services)
        }
    }

    @Test fun pickedDownloadMustMatchReleaseAndRemainIntact() {
        val root = temporary.newFolder()
        val source = pack(File(root, "renamed.ZIP"), "selected")
        val original = source.readBytes()
        val hash = Utils.getSha1(source)!!
        val stage = PackFiles.stage(root)
        for (v in listOf(version(), version(sha = "incorrect", size = source.length()), version(sha = hash, size = 1))) {
            assertTrue(runCatching { PackFiles.copyDownloadedZip(source, stage, v) }.exceptionOrNull() is PackFiles.Invalid)
        }
        PackFiles.copyDownloadedZip(source, stage, version(sha = hash.uppercase(), size = source.length()))
        assertArrayEquals(original, stage.readBytes())
        assertArrayEquals(original, source.readBytes())
    }

    @Test fun concurrentCopiesAreDeduplicatedWithoutOverwritingTheOriginal() {
        val folder = temporary.newFolder()
        val original = pack(File(folder, "same.zip"), "original")
        val before = original.readBytes()
        val samples = List(6) { pack(temporary.newFile(), "content $it") }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
        try {
            val results = List(48) { n ->
                pool.submit<PackFiles.Install> {
                    val stage = samples[n % samples.size].copyTo(PackFiles.stage(folder), overwrite = true)
                    try { PackFiles.install(stage, original) } finally { stage.delete() }
                }
            }.map { it.get() }
            assertEquals(6, results.count { !it.duplicate })
            assertEquals(6, results.map { it.file }.toSet().size)
            assertEquals(7, folder.listFiles()!!.size)
            assertArrayEquals(before, original.readBytes())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun stalePreparationsCannotOverwriteANewerInstallOrItsBackup() {
        val folder = temporary.newFolder()
        val file = pack(File(folder, "custom.zip"), "original")
        val original = file.readBytes()
        val index = LocalIndex.forFolder(folder)
        index.record(file, "test", "project")
        val entry = index.lookupByFileName(file)!!
        val jobs = List(16) { i ->
            PackReplacement.prepare(folder, file, entry, pack(PackFiles.stage(folder), "update $i"), shader, version())
        }
        jobs.first().apply { publish(); finish() }
        val expected = file.readBytes()
        for (job in jobs.drop(1)) {
            assertTrue(runCatching { job.publish() }.isFailure)
            job.rollback()
        }
        assertArrayEquals(expected, file.readBytes())
        PackReplacement.prepare(folder, file, index.lookupByFileName(file)!!, PackFiles.stage(folder), shader, null)
            .apply { publish(); finish() }
        assertArrayEquals(original, file.readBytes())
        assertTrue(File(folder, ".vr-backups").listFiles()!!.isEmpty())
    }

    @Test fun externallyReplacedPackCannotBeOverwrittenByCachedUpdate() {
        val folder = temporary.newFolder()
        val file = pack(File(folder, "file.zip"), "original")
        val index = LocalIndex.forFolder(folder)
        index.record(file, "test", "project")
        pack(file, "unrelated")
        val current = file.readBytes()
        val result = runCatching {
            PackReplacement.prepare(folder, file, index.lookupByFileName(file)!!,
                pack(PackFiles.stage(folder), "new"), shader, version())
        }
        assertTrue(result.exceptionOrNull() is PackFiles.Invalid)
        assertArrayEquals(current, file.readBytes())
    }
}
