/*
 * This file is part of Resourcify
 * Copyright (C) 2026
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License Version 3 as published by the Free Software Foundation.
 */

package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.platform.Platform
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import java.io.File

/** Looks up managed installs across the primary and configured additional folders. */
object InstalledPackLookup {

    @Volatile internal var revision = 0
    data class Install(val folder: File, val file: File, val entry: LocalIndex.Entry)

    fun enabled(type: ProjectType, file: File): Boolean = when (type) {
        ProjectType.IRIS_SHADER, ProjectType.OPTIFINE_SHADER -> ShaderGuiHelper.isShaderPackEnabled(file)
        else -> Platform.isResourcePackEnabled(file)
    }

    fun status(type: ProjectType, files: List<Install>): String = when {
        files.isEmpty() -> ""
        files.any { enabled(type, it.file) } -> localize("resourcify.download.enabled")
        else -> localize("resourcify.version.downloaded")
    }

    /** Build once per result page so card rendering does not rescan the same pack directories. */
    fun projects(type: ProjectType, primaryFolder: File, platform: String): Map<String, List<Install>> =
        installs(PackHostCompat.roots(type, primaryFolder), platform).groupBy { it.entry.projectId }

    fun projectFiles(type: ProjectType, primaryFolder: File, platform: String, projectId: String): List<Install> =
        installs(PackHostCompat.roots(type, primaryFolder), platform, projectId)

    internal fun installs(folders: List<File>, platform: String, projectId: String? = null): List<Install> =
        folders.flatMap { folder ->
            LocalIndex.forFolder(folder).listEntries().mapNotNull { entry ->
                if (entry.platform != platform || projectId != null && entry.projectId != projectId) return@mapNotNull null
                val file = File(folder, entry.fileName)
                if (file.isFile) Install(folder, file, entry) else null
            }
        }.distinctBy { it.file.absoluteFile.normalize() }

    @JvmStatic
    fun projectEntries(
        type: ProjectType,
        primaryFolder: File,
        platform: String,
        projectId: String,
    ): List<LocalIndex.Entry> = projectFiles(type, primaryFolder, platform, projectId).map { it.entry }

    fun matching(files: List<Install>, platform: String, version: IVersion): List<Install> {
        if (files.isEmpty()) return emptyList()
        val signature = LocalIndex.versionSignature(platform, version)
        return files.filter { matches(it.entry, platform, version, signature) }
    }

    @JvmStatic
    fun isVersionInstalled(entries: Collection<LocalIndex.Entry>, platform: String, version: IVersion): Boolean {
        val signature = LocalIndex.versionSignature(platform, version)
        return entries.any { matches(it, platform, version, signature) }
    }

    private fun matches(entry: LocalIndex.Entry, platform: String, version: IVersion, signature: String): Boolean {
        if (entry.platform != platform || entry.projectId != version.getProjectId()) return false
        if (entry.installedVersion != null) return entry.installedVersion == signature
        // Legacy entries may be renamed, nested, or share a filename across releases.
        val sha = version.getSha1()
        if (!entry.sha1.isNullOrBlank() && sha.isNotBlank()) return entry.sha1.equals(sha, ignoreCase = true)
        return File(entry.fileName).name == version.getFileName()
    }
}
