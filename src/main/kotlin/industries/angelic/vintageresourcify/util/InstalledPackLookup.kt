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

    fun projectFiles(type: ProjectType, primaryFolder: File, platform: String, projectId: String): List<Install> =
        packFolders(type, primaryFolder).flatMap { folder ->
            LocalIndex.forFolder(folder).listEntries().mapNotNull { entry ->
                if (entry.platform != platform || entry.projectId != projectId) return@mapNotNull null
                val file = File(folder, entry.fileName)
                if (file.isFile) Install(folder, file, entry) else null
            }
        }

    @JvmStatic
    fun projectEntries(
        type: ProjectType,
        primaryFolder: File,
        platform: String,
        projectId: String,
    ): List<LocalIndex.Entry> = projectFiles(type, primaryFolder, platform, projectId).map { it.entry }

    @JvmStatic
    fun isVersionInstalled(entries: Collection<LocalIndex.Entry>, platform: String, version: IVersion): Boolean {
        val signature = LocalIndex.versionSignature(platform, version)
        return entries.any { entry ->
            entry.installedVersion == signature ||
                (entry.installedVersion == null && entry.fileName == version.getFileName())
        }
    }

    private fun packFolders(type: ProjectType, primaryFolder: File): List<File> {
        return PackHostCompat.roots(type, primaryFolder)
    }
}
