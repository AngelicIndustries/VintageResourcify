/*
 * This file is part of Resourcify
 * Copyright (C) 2023-2024 DeDiamondPro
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

package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.api.DownloadChecksum
import industries.angelic.vintageresourcify.api.DownloadTarget
import industries.angelic.vintageresourcify.services.DistributionPolicy
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean

enum class DownloadResult {
    SUCCESS,
    CANCELLED,
    FAILED,
}

object DownloadManager {
    private val tempFolder = File("./resourcify-temp")

    // URL.hashCode/equals can resolve hostnames on the client thread.
    private val queuedDownloads = mutableMapOf<String, QueuedDownload>()

    private val downloadsInProgress = mutableMapOf<String, DownloadData>()

    fun download(
        file: File, sha512: String? = null, url: URL,
        extract: Boolean = false, callback: (() -> Unit)? = null,
    ): CompletableFuture<DownloadResult> {
        val checksum = sha512?.takeIf { it.isNotBlank() }
            ?.let { DownloadChecksum(DownloadChecksum.Algorithm.SHA1, it) }
        return enqueue(file, checksum, url, extract, callback)
    }

    fun downloadResolved(platformId: String, file: File, target: DownloadTarget): CompletableFuture<DownloadResult> {
        if (!DistributionPolicy.canDownloadFrom(platformId) || target.isBrowser) {
            return CompletableFuture.completedFuture(DownloadResult.FAILED)
        }
        return enqueue(file, target.checksum, target.url, false, null)
    }

    @Synchronized
    private fun enqueue(
        file: File, checksum: DownloadChecksum?, url: URL,
        extract: Boolean, callback: (() -> Unit)?,
    ): CompletableFuture<DownloadResult> {
        // Never replace an outstanding request and leave its caller waiting forever.
        val key = url.toExternalForm()
        if (key in queuedDownloads || key in downloadsInProgress) {
            return CompletableFuture.completedFuture(DownloadResult.FAILED)
        }
        val result = CompletableFuture<DownloadResult>()
        queuedDownloads[key] = QueuedDownload(url, file, checksum, extract, callback, result)
        downloadNext()
        return result
    }

    @Synchronized
    fun getProgress(url: URL): Float? {
        val key = url.toExternalForm()
        if (key in queuedDownloads) return 0f
        val download = downloadsInProgress[key] ?: return null
        val length = download.length ?: return 0f
        if (length <= 0) return 0f
        return download.file.length().toFloat() / length
    }

    /** A rejected duplicate or a late click must never cancel another caller's transfer. */
    @Synchronized
    fun cancelDownload(request: CompletableFuture<DownloadResult>) {
        val key = downloadsInProgress.entries.firstOrNull { it.value.result === request }?.key
            ?: queuedDownloads.entries.firstOrNull { it.value.result === request }?.key
            ?: return
        cancel(key)
    }

    @Synchronized
    fun cancelDownload(url: URL) = cancel(url.toExternalForm())

    private fun cancel(key: String) {
        queuedDownloads.remove(key)?.let {
            it.cancelled.set(true)
            it.result.complete(DownloadResult.CANCELLED)
            return
        }
        val download = downloadsInProgress.remove(key) ?: return
        download.cancelled.set(true)
        download.stream?.let { stream ->
            runAsync {
                try {
                    stream.close()
                } catch (_: Exception) {
                }
            }
        }
        download.result.complete(DownloadResult.CANCELLED)
        downloadNext()
    }

    @Synchronized
    private fun downloadNext() {
        if (downloadsInProgress.size >= 2) return
        val key = queuedDownloads.keys.firstOrNull() ?: return
        val queuedDownload = queuedDownloads.remove(key) ?: return
        val url = queuedDownload.url
        tempFolder.mkdirs()
        val tempFile = File(tempFolder, java.util.UUID.randomUUID().toString() + ".tmp")
        val downloadData = DownloadData(tempFile, queuedDownload.cancelled, queuedDownload.result)
        downloadsInProgress[key] = downloadData
        runAsync {
            checkNotCancelled(queuedDownload.cancelled)
            val con = url.setupConnection()
            downloadData.length = con.contentLength
            con.getEncodedInputStream().use { input ->
                if (input == null) error("No response body for $url")
                downloadData.stream = input
                FileOutputStream(tempFile).use { output ->
                    copyCancellable(input, output, queuedDownload.cancelled)
                }
            }
            checkNotCancelled(queuedDownload.cancelled)
            queuedDownload.checksum?.let {
                if (it.matches(tempFile)) return@let
                tempFile.delete()
                error("Downloaded file does not match the expected ${it.algorithm} checksum")
            }
            checkNotCancelled(queuedDownload.cancelled)
            if (queuedDownload.extract) {
                val targetFolder = queuedDownload.file
                targetFolder.mkdirs()
                ZipFile(tempFile).use { zip ->
                    // If all content is actually inside another folder inside the zip file, try to find this folder
                    // We do this by checking if there is only one folder at the root, and then take this folder
                    var prefixToRemove: String? = null
                    for (entry in zip.entries) {
                        val firstFolder = entry.name.substringBefore("/", "")
                        // Could be readme file, license file, ...
                        if (firstFolder.isEmpty()) {
                            continue
                        }
                        if (prefixToRemove == null) {
                            prefixToRemove = "$firstFolder/"
                        } else if (prefixToRemove != "$firstFolder/") {
                            prefixToRemove = null
                            break
                        }
                    }

                    zip.entries.asSequence().forEach { entry ->
                        checkNotCancelled(queuedDownload.cancelled)
                        // Remove prefix so when a zip contains a folder which contains the actual files,
                        // this will handle it
                        val entryName =
                            entry.name.let { if (prefixToRemove != null) it.removePrefix(prefixToRemove) else it }
                        val entryFile = File(targetFolder, entryName)
                        if (entryFile.startsWith("..") || entryFile.startsWith("/")) {
                            error("Safety measure tripped for $entryFile, it is trying to go to parent directory")
                        }
                        if (entry.isDirectory) {
                            entryFile.mkdirs()
                            return@forEach
                        } else {
                            entryFile.parentFile.mkdirs()
                        }

                        zip.getInputStream(entry).use {
                            Files.copy(it, entryFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                        }
                    }
                }
            } else {
                synchronized(this) {
                    checkNotCancelled(queuedDownload.cancelled)
                    Files.move(tempFile.toPath(), queuedDownload.file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    // Once published, a late cancellation must not change success into CANCELLED.
                    downloadsInProgress.remove(key, downloadData)
                }
            }
            tempFile.delete()
            queuedDownload.callback?.let { it() }
        }.whenComplete { _, throwable ->
            downloadData.stream = null
            synchronized(this) { downloadsInProgress.remove(key, downloadData) }
            if (queuedDownload.cancelled.get() || throwable is CancellationException) {
                tempFile.delete()
                queuedDownload.result.complete(DownloadResult.CANCELLED)
            } else if (throwable != null) {
                println("Download of $url failed:")
                throwable.printStackTrace()
                tempFile.delete()
                queuedDownload.result.complete(DownloadResult.FAILED)
            } else {
                queuedDownload.result.complete(DownloadResult.SUCCESS)
            }
            downloadNext()
        }
    }

    private fun copyCancellable(input: InputStream, output: FileOutputStream, cancelled: AtomicBoolean) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            checkNotCancelled(cancelled)
            val read = input.read(buffer)
            if (read < 0) return
            output.write(buffer, 0, read)
        }
    }

    private fun checkNotCancelled(cancelled: AtomicBoolean) {
        if (cancelled.get()) throw CancellationException("Download was cancelled")
    }
}

private data class QueuedDownload(
    val url: URL,
    val file: File,
    val checksum: DownloadChecksum?,
    val extract: Boolean,
    val callback: (() -> Unit)?,
    val result: CompletableFuture<DownloadResult>,
    val cancelled: AtomicBoolean = AtomicBoolean(false),
)

private data class DownloadData(
    val file: File,
    val cancelled: AtomicBoolean,
    val result: CompletableFuture<DownloadResult>,
    @Volatile var length: Int? = null,
    @Volatile var stream: InputStream? = null,
)
