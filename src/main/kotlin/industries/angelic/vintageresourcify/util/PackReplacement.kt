package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.api.IdentifiedVersion
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Prepare on a worker, publish on the client while the host's ZIP handles are closed.
 * Retain the local name so enabled lists, shader options and user renames stay valid.
 */
class PackReplacement private constructor(
    val file: File,
    private val root: File,
    private val staged: File,
    private val saved: File,
    private val before: LocalIndex.Entry,
    private val after: LocalIndex.Entry,
    private val modified: Long,
    private val size: Long,
) {
    private val index = LocalIndex.forFolder(root)
    private var replaced = false
    private var recorded = false

    fun publish() {
        check(index.lookupByFileName(file) == before && file.lastModified() == modified && file.length() == size)
        replace(staged, file)
        replaced = true
        index.commit(before, after)
        recorded = true
    }

    fun rollback() {
        if (replaced) replace(saved, file)
        if (recorded) index.commit(after, before)
        discard()
    }

    fun finish() {
        before.backup?.let { backupFile(root, it.id).delete() }
        if (after.backup == null) saved.delete()
    }

    fun discard() {
        staged.delete()
        if (!replaced) saved.delete()
    }

    companion object {
        private fun replace(source: File, target: File) {
            try {
                Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        private fun backupFile(root: File, id: String) = File(root, ".vr-backups/${UUID.fromString(id)}.bak")

        /** A null version requests Undo. The caller owns the staging file until this returns. */
        fun prepare(root: File, file: File, before: LocalIndex.Entry, staged: File, type: ProjectType,
                    version: IVersion?): PackReplacement {
            require(file.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()) && !Files.isSymbolicLink(file.toPath()))
            check(file.isFile && LocalIndex.forFolder(root).lookupByFileName(file) == before)
            val modified = file.lastModified()
            val size = file.length()
            val id = UUID.randomUUID().toString()
            val saved = backupFile(root, id)
            saved.parentFile.mkdirs()
            try {
                Files.copy(file.toPath(), saved.toPath())
                val previousHash = checkNotNull(Utils.getSha1(saved))
                if (before.sha1 != null && !previousHash.equals(before.sha1, true)) throw PackFiles.Invalid("resourcify.pack.changed")
                if (version == null) {
                    backupFile(root, checkNotNull(before.backup).id).copyTo(staged, overwrite = true)
                }
                PackFiles.validate(staged, type)
                val sha = checkNotNull(Utils.getSha1(staged))
                val after = if (version == null) {
                    val previous = checkNotNull(before.backup).previous
                    check(previous.sha1 == sha)
                    previous.copy(fileName = before.fileName, updateTrack = before.updateTrack,
                        allowPrereleases = before.allowPrereleases, ignoredUpdates = before.ignoredUpdates, backup = null)
                } else {
                    require(version.getProjectId() == before.projectId)
                    before.copy(sha1 = sha, installedVersion = LocalIndex.versionSignature(before.platform, version),
                        versionLabel = version.getVersionNumber() ?: version.getName(),
                        installedReleaseDate = version.getReleaseDate(), minecraftVersions = version.getMinecraftVersions(),
                        remoteFileId = (version as? IdentifiedVersion)?.getFileId(), ignoredVersion = null,
                        backup = LocalIndex.Backup(id, before.copy(backup = null, sha1 = previousHash)))
                }
                return PackReplacement(file, root, staged, saved, before, after, modified, size)
            } catch (e: Exception) {
                saved.delete()
                throw e
            }
        }
    }
}
