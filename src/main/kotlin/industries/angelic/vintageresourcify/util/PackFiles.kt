package industries.angelic.vintageresourcify.util

import com.google.gson.JsonParser
import industries.angelic.vintageresourcify.services.IVersion
import industries.angelic.vintageresourcify.services.ProjectType
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Only publish a complete, readable pack. Never replace a file during import or install. */
object PackFiles {
    class Invalid(val reason: String) : IOException(reason)
    data class Install(val file: File, val duplicate: Boolean)

    fun stage(folder: File): File {
        folder.mkdirs()
        return File.createTempFile(".vr-", ".part", folder)
    }

    fun copyDownloadedZip(source: File, stage: File, version: IVersion) {
        val expected = version.getSha1()
        if (expected.isBlank()) throw Invalid("resourcify.download.no_hash")
        if (!source.isFile || !source.extension.equals("zip", true) ||
            version.getFileSize()?.let { it > 0 && it != source.length() } == true)
            throw Invalid("resourcify.download.mismatch")
        source.copyTo(stage, overwrite = true)
        if (!expected.equals(Utils.getSha1(stage), true)) throw Invalid("resourcify.download.mismatch")
    }

    fun validate(file: File, type: ProjectType) {
        try {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
                when (type) {
                    ProjectType.IRIS_SHADER, ProjectType.OPTIFINE_SHADER -> {
                        // Resource packs can also contain assets/minecraft/shaders/.
                        val shaderFolder = entries.any {
                            val path = "/${it.name}"
                            "/shaders/" in path && "/assets/" !in path.substringBefore("/shaders/") + "/"
                        }
                        if (!shaderFolder) throw Invalid("resourcify.pack.no_shader")
                    }
                    ProjectType.RESOURCE_PACK, ProjectType.AYCY_RESOURCE_PACK -> {
                        val metadata = zip.getEntry("pack.mcmeta") ?: throw Invalid("resourcify.pack.no_metadata")
                        zip.getInputStream(metadata).bufferedReader().use { reader ->
                            val pack = JsonParser().parse(reader).asJsonObject.getAsJsonObject("pack")
                            require(pack.get("pack_format").asInt > 0 && pack.has("description") && !pack.get("description").isJsonNull)
                        }
                    }
                    else -> return
                }
                // ZipFile alone only reads the directory. Check the payload before replacing a working pack.
                val buffer = ByteArray(65536)
                for (entry in entries) {
                    val crc = CRC32()
                    zip.getInputStream(entry).use { input ->
                        while (true) {
                            val size = input.read(buffer)
                            if (size < 0) break
                            crc.update(buffer, 0, size)
                        }
                    }
                    require(crc.value == entry.crc)
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: Exception) {
            throw Invalid("resourcify.pack.invalid_zip").apply { initCause(e) }
        }
    }

    @Synchronized
    fun install(stage: File, requested: File, sha: String? = null): Install {
        val folder = requested.parentFile
        val digest by lazy { sha ?: checkNotNull(Utils.getSha1(stage)) }
        folder.listFiles()?.firstOrNull {
            it.isFile && it.extension.equals("zip", true) && it.length() == stage.length() && Utils.getSha1(it) == digest
        }?.let { return Install(it, true) }
        var target = requested
        var suffix = 2
        while (target.exists()) {
            target = File(folder, "${requested.nameWithoutExtension} (${suffix++}).${requested.extension}")
        }
        Files.move(stage.toPath(), target.toPath())
        return Install(target, false)
    }
}
