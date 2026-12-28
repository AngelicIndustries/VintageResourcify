package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.services.DistributionPolicy
import industries.angelic.vintageresourcify.services.ExactFileLookup
import industries.angelic.vintageresourcify.services.IService
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import java.io.File

/** Explicit lookup only. A provider fingerprint is a hint until the exact file hash agrees. */
internal object PackSourceLookup {
    data class Match(val file: File, val root: File, val platform: String, val version: IVersion, val sha: String) {
        fun stillMatches() = file.isFile && Utils.getSha1(file) == sha
    }

    data class Result(val match: Match? = null, val failedProvider: String? = null)

    fun find(file: File, roots: List<File>, type: ProjectType, services: List<IService>): Result {
        val root = roots.firstOrNull { it == file.parentFile }
        if (root == null || !file.isFile || !file.extension.equals("zip", true) ||
            LocalIndex.forFolder(root).lookupByFileName(file) != null) {
            throw PackFiles.Invalid("resourcify.pack.choose_local")
        }
        PackFiles.validate(file, type)
        val sha = checkNotNull(Utils.getSha1(file))
        var failed: String? = null
        for (service in services) {
            if (service !is ExactFileLookup || !service.isProjectTypeSupported(type) ||
                !DistributionPolicy.canDownloadFrom(service.getPlatformId())) continue
            try {
                val version = service.findExactFile(file) ?: continue
                if (version.getSha1().equals(sha, true) && version.getProjectId().isNotBlank()) {
                    return Result(Match(file, root, service.getPlatformId(), version, sha))
                }
            } catch (_: Exception) {
                failed = service.getName()
            }
        }
        return Result(failedProvider = failed)
    }
}
