/*
 * This file is part of Resourcify
 * Copyright (C) 2024-2025 DeDiamondPro
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License Version 3 as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package industries.angelic.vintageresourcify.services.modrinth

import industries.angelic.vintageresourcify.services.*
import industries.angelic.vintageresourcify.util.*
import org.apache.http.client.utils.URIBuilder
import java.io.File
import java.net.URI
import java.net.URL
import java.time.Instant
import java.util.concurrent.CompletableFuture

/** The Any track follows publication time across all Minecraft versions. */
internal fun latestModrinthUpdate(
    versions: List<ModrinthVersion>, installed: ModrinthVersion, installedHash: String,
): ModrinthVersion? {
    fun date(file: ModrinthVersion) = runCatching { Instant.parse(file.getReleaseDate()) }.getOrDefault(Instant.EPOCH)

    val latest = versions.maxByOrNull(::date) ?: return null
    return latest.takeIf { it.getSha1() != installedHash && date(it).isAfter(date(installed)) }
}

open class ModrinthApiService(
    private val serviceName: String,
    internal val apiUrl: String,
    internal val browserBaseUrl: String,
    private val stablePlatformId: String = serviceName.lowercase(),
) : IService, ExactFileLookup {
    private var minecraftVersions: CompletableFuture<List<ModrinthMinecraftVersion>>? = null
    private var categories: CompletableFuture<List<ModrinthCategory>>? = null

    override fun getName(): String = serviceName
    override fun getPlatformId(): String = stablePlatformId
    override fun isProjectTypeSupported(type: ProjectType) = type.getProjectType() != null

    override fun search(
        query: String,
        sortBy: String,
        minecraftVersions: List<String>,
        categories: List<String>,
        offset: Int,
        type: ProjectType
    ): ISearchData? {
        return URIBuilder("${apiUrl}/search")
            .setParameter("query", query)
            .setParameter("facets", buildFacets(type, minecraftVersions, categories))
            .setParameter("limit", "20")
            .setParameter("offset", offset.toString())
            .setParameter("index", sortBy)
            .build().toURL().getJson<ModrinthSearchData>()
            ?.also { result -> result.projects.forEach { it.bindService(this) } }
    }

    private fun buildFacets(type: ProjectType, minecraftVersions: List<String>, categories: List<String>): String =
        buildString {
            append("[")
            append(
                when (type) {
                    ProjectType.DATA_PACK -> "[\"project_type:datapack\"]"
                    ProjectType.OPTIFINE_SHADER -> "[\"project_type:shader\"],[\"categories=optifine\"]"
                    else -> "[\"project_type:${type.getProjectType()}\"]"
                }
            )
            if (categories.isNotEmpty()) {
                append(",")
                append(categories.joinToString(",") { "[\"categories:'${it}'\"]" })
            }
            if (minecraftVersions.isNotEmpty()) {
                append(",[")
                append(minecraftVersions.joinToString(separator = ",") { version -> "\"versions:$version\"" })
                append("]")
            }
            append("]")
        }

    override fun getMinecraftVersions(): CompletableFuture<Map<String, String>> {
        fetchMinecraftVersions()
        return minecraftVersions?.thenApply {
            it.filter { version -> version.versionType == "release" }
                .associate { version -> version.version to version.version }
        } ?: supply { emptyMap() }
    }

    private fun fetchMinecraftVersions() {
        if (minecraftVersions != null && minecraftVersions?.isDone == true && minecraftVersions?.isCompletedExceptionally == false) return
        minecraftVersions = supplyAsync {
            URL("$apiUrl/tag/game_version")
                .getJson<List<ModrinthMinecraftVersion>>(useCache = false)
                ?: error("Failed to fetch Minecraft versions.")
        }
    }

    override fun getCategories(type: ProjectType): CompletableFuture<Map<String, Map<String, String>>> {
        fetchCategories()
        return categories?.thenApply {
            it.filter { category -> category.projectType == type.getProjectType() }
                .groupBy { category -> localizeCategory(category.header) }
                .mapValues { (_, categories) ->
                    categories.associate { category ->
                        category.name to localizeCategory(category.name)
                    }
                }
        } ?: supply { emptyMap() }
    }

    private fun localizeCategory(category: String): String =
        "resourcify.categories.${category.lowercase().replace(" ", "_")}"
            .localizeOrDefault(category.capitalizeAll())

    private fun fetchCategories() {
        if (categories != null && categories?.isDone == true && categories?.isCompletedExceptionally == false) return
        categories = supplyAsync {
            URL("$apiUrl/tag/category")
                .getJson<List<ModrinthCategory>>(useCache = false)
                ?: error("Failed to fetch categories.")
        }.thenApply {
            (it ?: emptyList()).sortedBy { category ->
                category.header + if (!category.name.matches(Regex("^[0-9].*"))) "\uFFFF${category.name}"
                else category.name.replace(Regex("[^0-9]"), "").toInt().toChar()
            }
        }
    }

    override fun canFetchProjectUrl(uri: URI): Boolean {
        return uri.host == browserBaseUrl.toURIOrNull()?.host
    }

    override fun fetchProjectFromUrl(uri: URI): Pair<ProjectType, CompletableFuture<IProject?>>? {
        val path = uri.path.removePrefix("/").split("/")
        if (path.size < 2) {
            return null
        }
        val type = when (path[0]) {
            "resourcepack" -> ProjectType.RESOURCE_PACK
            "datapack" -> ProjectType.DATA_PACK
            "shader", "shaders" -> ProjectType.IRIS_SHADER // Whether its iris or optifine doesn't matter here
            "mod", "modpack", "plugin" -> ProjectType.UNKNOWN
            else -> return null // Probably not a project url
        }
        val url = "$apiUrl/project/${path[1]}".toURL() ?: return null
        return type to supplyAsync {
            url.getJson<FullModrinthProject>()?.bindService(this)
        }
    }

    override fun getProjectsFromIds(ids: List<String>): Map<String, IProject> {
        val idString = ids.joinToString(",", "[", "]") { "\"${it}\"" }
        return URIBuilder("${apiUrl}/projects").setParameter("ids", idString)
            .build().toURL().getJson<List<FullModrinthProject>>()!!
            .onEach { it.bindService(this) }
            .associateBy { project -> ids.first { project.getId() == it } }
    }

    private fun lookup(hashes: List<String>) = URL("$apiUrl/version_files")
        .postAndGetJson<Map<String, ModrinthVersion>, ModrinthHashLookupFormat>(ModrinthHashLookupFormat(hashes))
        ?: error("Failed to resolve installed versions")

    override fun findExactFile(file: File): IVersion? {
        val sha = checkNotNull(Utils.getSha1(file))
        return lookup(listOf(sha))[sha]?.bindService(this)
    }

    override fun getUpdates(
        files: List<File>,
        type: ProjectType,
        minecraftVersion: String?,
    ): CompletableFuture<Map<File, IVersion?>> = supplyAsync {
        val results = UpdateResults()
        val hashes = files.groupBy { Utils.getSha1(it) }.toMutableMap()
        hashes.remove(null)?.let { results.failed.addAll(it) }
        val keys = hashes.keys.filterNotNull()
        if (keys.isEmpty()) return@supplyAsync results
        val loader = when (type) {
            ProjectType.RESOURCE_PACK, ProjectType.AYCY_RESOURCE_PACK -> "minecraft"
            ProjectType.IRIS_SHADER -> "iris"
            ProjectType.OPTIFINE_SHADER -> "optifine"
            else -> error("$type is not supported in updates")
        }
        val updates = if (minecraftVersion == null) emptyMap() else {
            URL("$apiUrl/version_files/update").postAndGetJson<Map<String, ModrinthVersion>, ModrinthUpdateFormat>(
                ModrinthUpdateFormat(loaders = listOf(loader), hashes = keys, gameVersions = listOf(minecraftVersion))
            ) ?: error("Failed to fetch updates")
        }
        for ((hash, version) in updates) {
            hashes[hash]?.forEach { results[it] = version.bindService(this).takeUnless { it.getSha1() == hash } }
        }
        // A filtered response omits both unknown hashes and known files with no matching build.
        val missing = keys.filterNot(updates::containsKey)
        if (missing.isEmpty()) return@supplyAsync results
        val installed = try {
            lookup(missing)
        } catch (e: Exception) {
            if (updates.isEmpty()) throw e
            missing.forEach { results.failed.addAll(hashes.getValue(it)) }
            return@supplyAsync results
        }
        val projects = mutableMapOf<String, List<ModrinthVersion>?>()
        for (hash in missing) {
            val current = installed[hash] ?: continue
            val projectId = current.getProjectId()
            val copies = hashes.getValue(hash)
            if (minecraftVersion != null) {
                copies.forEach { results.unmatchedProjects[it] = projectId }
                continue
            }
            if (projectId !in projects) {
                projects[projectId] = runCatching {
                    URL("$apiUrl/project/$projectId/version").getJson<List<ModrinthVersion>>()
                        ?.filter { it.hasFile() && loader in it.getLoaders() }?.onEach { it.bindService(this) }
                }.getOrNull()
            }
            val versions = projects[projectId]
            for (file in copies) when {
                versions == null -> results.failed.add(file)
                versions.isEmpty() -> results.unmatchedProjects[file] = projectId
                else -> results[file] = latestModrinthUpdate(versions, current, hash)
            }
        }
        results
    }

    private fun ProjectType.getProjectType(): String? = when (this) {
        ProjectType.RESOURCE_PACK -> "resourcepack"
        ProjectType.AYCY_RESOURCE_PACK -> "resourcepack"
        ProjectType.DATA_PACK -> "mod"
        ProjectType.IRIS_SHADER -> "shader"
        ProjectType.OPTIFINE_SHADER -> "shader"
        else -> null
    }

    override fun getSortOptions(): Map<String, String> = mapOf(
        "relevance" to "resourcify.browse.sort.relevance",
        "downloads" to "resourcify.browse.sort.downloads",
        "follows" to "resourcify.browse.sort.follows",
        "newest" to "resourcify.browse.sort.newest",
        "updated" to "resourcify.browse.sort.updated",
    )
}

object ModrinthService : ModrinthApiService(
    "Modrinth",
    "https://api.modrinth.com/v2",
    "https://modrinth.com",
    "modrinth",
) {
    const val API = "https://api.modrinth.com/v2"
}
