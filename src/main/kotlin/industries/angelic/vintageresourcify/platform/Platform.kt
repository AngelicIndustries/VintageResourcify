/*
 * This file is part of Resourcify
 * Copyright (C) 2023 DeDiamondPro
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

package industries.angelic.vintageresourcify.platform

import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.mixins.early.minecraft.AbstractResourcePackAccessor
import industries.angelic.vintageresourcify.mixins.early.minecraft.ResourcePackEntryAccessor
import industries.angelic.vintageresourcify.util.PackHostCompat
import industries.angelic.vintageresourcify.util.PackReplacement
import industries.angelic.vintageresourcify.util.ShaderGuiHelper
import java.io.File
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.AbstractResourcePack

object Platform {

    // The mod targets exactly one MC version. 1.7.10's ForgeVersion has no
    // mcVersion field, and looking it up at runtime would just yield the same
    // string anyway.
    fun getMcVersion(): String = "1.7.10"

    fun reloadResources() {
        Minecraft.getMinecraft().refreshResources()
    }

    // Find the repository entry whose backing pack file matches `file` and
    // close its IResourcePack so its open ZipFile handle is released. Used
    // before overwriting a pack on disk so Windows can replace the file and
    // so MC's in-memory cache of the old pack is dropped.
    fun closeResourcePack(file: File) {
        val repo = Minecraft.getMinecraft().resourcePackRepository
        repo.updateRepositoryEntriesAll()
        for (entry in repo.repositoryEntriesAll) {
            val pack = entry.resourcePack as? AbstractResourcePack ?: continue
            if (sameFile((pack as AbstractResourcePackAccessor).resourcePackFile, file)) {
                entry.closeResourcePack()
            }
        }
    }

    // After downloading a replacement zip, force the matching entry to reload
    // its IResourcePack from disk. Without this, MC keeps using the cached
    // FileResourcePack instance, which has its own pre-existing ZipFile view.
    fun reloadResourcePack(file: File) {
        val repo = Minecraft.getMinecraft().resourcePackRepository
        repo.updateRepositoryEntriesAll()
        for (entry in repo.repositoryEntriesAll) {
            val pack = entry.resourcePack as? AbstractResourcePack ?: continue
            if (sameFile((pack as AbstractResourcePackAccessor).resourcePackFile, file)) {
                try {
                    entry.updateResourcePack()
                    // Null the cached ResourceLocation so bindTexturePackIcon
                    // rebuilds a fresh DynamicTexture from the new pack image
                    // (the BufferedImage in `texturePackIcon` was already
                    // refreshed by updateResourcePack).
                    (entry as ResourcePackEntryAccessor).setLocationTexturePackIcon(null)
                } catch (e: Exception) {
                    VintageResourcify.LOG.warn("Failed to reload pack {}", file.name, e)
                }
            }
        }
    }

    fun isResourcePackEnabled(file: File): Boolean {
        val repo = Minecraft.getMinecraft().resourcePackRepository
        return repo.repositoryEntries.any { entry ->
            val pack = entry.resourcePack as? AbstractResourcePack ?: return@any false
            sameFile((pack as AbstractResourcePackAccessor).resourcePackFile, file)
        }
    }

    /** Called once per batch, on the render thread. The host screen keeps its pending selection and scroll. */
    fun applyReplacements(batch: List<PackReplacement>, shader: Boolean) {
        val mc = Minecraft.getMinecraft()
        val repo = mc.resourcePackRepository
        val selected = repo.repositoryEntries.toList()
        val savedNames = mc.gameSettings.resourcePacks.toList()
        val files = batch.map { it.file.canonicalFile }.toSet()
        val activeShader = if (shader) files.firstOrNull { ShaderGuiHelper.isShaderPackEnabled(it) } else null
        val affected = repo.repositoryEntriesAll.filter { entry ->
            val pack = entry.resourcePack as? AbstractResourcePack ?: return@filter false
            (pack as AbstractResourcePackAccessor).resourcePackFile.canonicalFile in files
        }

        fun refresh() {
            if (shader) {
                if (activeShader != null) check(ShaderGuiHelper.enableShaderPack(activeShader))
                return
            }
            affected.forEach {
                it.updateResourcePack()
                (it as ResourcePackEntryAccessor).setLocationTexturePackIcon(null)
            }
            if (!PackHostCompat.refreshCurrent()) repo.updateRepositoryEntriesAll()
            if (selected.any { it in affected }) {
                reloadResources()
                // Minecraft silently deselects every pack if texture stitching fails.
                check(repo.repositoryEntries == selected)
            }
        }

        try {
            affected.forEach { it.closeResourcePack() }
            batch.forEach { it.publish() }
            refresh()
        } catch (failure: Throwable) {
            affected.forEach { runCatching { it.closeResourcePack() } }
            batch.asReversed().forEach { replacement ->
                runCatching { replacement.rollback() }.onFailure { failure.addSuppressed(it) }
            }
            if (!shader && repo.repositoryEntries != selected) {
                repo.func_148527_a(selected)
                mc.gameSettings.resourcePacks.clear()
                mc.gameSettings.resourcePacks.addAll(savedNames)
                mc.gameSettings.saveOptions()
            }
            runCatching { refresh() }.onFailure { failure.addSuppressed(it) }
            throw failure
        }
        batch.forEach { it.finish() }
    }

    fun enableResourcePack(file: File): Boolean {
        val mc = Minecraft.getMinecraft()
        val repo = mc.resourcePackRepository
        repo.updateRepositoryEntriesAll()
        val targetEntry = repo.repositoryEntriesAll.firstOrNull { entry ->
            val pack = entry.resourcePack as? AbstractResourcePack ?: return@firstOrNull false
            sameFile((pack as AbstractResourcePackAccessor).resourcePackFile, file)
        } ?: return false
        val selected = repo.repositoryEntries.toMutableList()
        if (!selected.contains(targetEntry)) {
            selected.add(targetEntry)
            repo.func_148527_a(selected)
            mc.gameSettings.resourcePacks.clear()
            selected.forEach { mc.gameSettings.resourcePacks.add(it.resourcePackName) }
            mc.gameSettings.saveOptions()
        }
        reloadResourcePack(file)
        reloadResources()
        return true
    }

    private fun sameFile(a: File, b: File): Boolean {
        return try {
            a.canonicalFile == b.canonicalFile
        } catch (_: Throwable) {
            a.absoluteFile == b.absoluteFile
        }
    }
}
