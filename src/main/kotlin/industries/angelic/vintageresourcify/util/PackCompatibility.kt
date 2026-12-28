package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import industries.angelic.vintageresourcify.services.VersionType

/** Provider tags describe the file, they don't guarantee that it will run. */
enum class PackCompatibility(val label: String) {
    MATCH("resourcify.compat.match"),
    UNKNOWN("resourcify.compat.unknown"),
    DIFFERENT_VERSION("resourcify.compat.version"),
    DIFFERENT_LOADER("resourcify.compat.loader"),
    PRERELEASE("resourcify.compat.prerelease");

    companion object {
        fun assess(type: ProjectType, file: IVersion, allowPrereleases: Boolean = false): PackCompatibility {
            val versions = file.getMinecraftVersions().filter { it.isNotBlank() }
            val loaders = file.getLoaders().map { it.lowercase() }
            return when {
                versions.isEmpty() -> UNKNOWN
                Platform.getMcVersion() !in versions -> DIFFERENT_VERSION
                type == ProjectType.IRIS_SHADER && "optifine" in loaders && "iris" !in loaders -> DIFFERENT_LOADER
                type == ProjectType.OPTIFINE_SHADER && "iris" in loaders && "optifine" !in loaders -> DIFFERENT_LOADER
                file.getVersionType() == VersionType.UNKNOWN -> UNKNOWN
                !allowPrereleases && file.getVersionType() != VersionType.RELEASE -> PRERELEASE
                else -> MATCH
            }
        }
    }
}
