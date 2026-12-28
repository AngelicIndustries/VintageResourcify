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

import industries.angelic.vintageresourcify.ModInfo
import industries.angelic.vintageresourcify.VintageResourcify

import java.awt.image.BufferedImage
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.net.URLConnection
import java.net.URLEncoder
import java.security.KeyStore
import java.util.concurrent.CompletableFuture
import java.util.zip.InflaterInputStream
import java.util.zip.GZIPInputStream
import com.google.common.io.ByteStreams
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

object NetworkUtil {
    private const val MAX_CACHE_SIZE = 100_000_000
    private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
    private val cache = ResponseCache(MAX_CACHE_SIZE)

    private var sslContext: SSLContext? = null

    // In case of MC 1.16.5 or lower, we need to load a custom keystore since the java version bundled with the Minecraft Launcher doesn't have the Let's Encrypt CA
    init {
        try {
            val keyStore = KeyStore.getInstance("JKS")
            keyStore.load(
                this::class.java.getResourceAsStream("/ssl/resourcify-keystore.jks"),
                "Resourcify".toCharArray()
            )
            val keyManager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            val trustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            keyManager.init(keyStore, null)
            trustManager.init(keyStore)
            sslContext = SSLContext.getInstance("TLS").apply {
                init(keyManager.keyManagers, trustManager.trustManagers, null)
            }
        } catch (e: Exception) {
            println("Failed to load Resourcify keystore, api requests may not work properly.")
            e.printStackTrace()
        }
    }

    fun setupConnection(url: URL): HttpsURLConnection {
        val con = url.openConnection() as HttpsURLConnection
        sslContext?.let { con.sslSocketFactory = it.socketFactory }
        con.setRequestProperty("User-Agent", "${ModInfo.NAME}/${ModInfo.VERSION}")
        con.setRequestProperty("Accept-Encoding", "gzip, deflate")
        con.connectTimeout = 5000
        con.readTimeout = 5000
        return con
    }

    fun getOrFetch(url: URL, attempts: Int = 1, headers: Map<String, String> = emptyMap()): ByteArray? {
        return getOrFetchAsync(url, attempts, headers).get()
    }

    fun getOrFetchAsync(
        url: URL, attempts: Int = 1,
        headers: Map<String, String> = emptyMap()
    ): CompletableFuture<ByteArray?> {
        // URL.hashCode can synchronously resolve a hostname on the GUI thread.
        return cache.get(url.toExternalForm()) { fetch(url, attempts, headers) }
    }

    internal fun imageBytes(url: URL, attempts: Int, useCache: Boolean): ByteArray? {
        fun load() = fetch(url, attempts, emptyMap(), MAX_IMAGE_BYTES)
        if (!useCache) return load()
        return cache.get("image:" + url.toExternalForm(), ::load).get()
    }

    private fun fetch(
        url: URL, attempts: Int, headers: Map<String, String>, limit: Int? = null,
    ): ByteArray? {
        for (i in 0 until attempts) {
            try {
                url.setupConnection().apply {
                    headers.forEach { (key, value) -> setRequestProperty(key, value) }
                }.getEncodedInputStream()?.use { input ->
                    if (limit == null) return input.readBytes()
                    return ByteStreams.limit(input, limit + 1L).readBytes().takeIf { it.size <= limit }
                }
            } catch (_: Exception) {
            }
            if (i + 1 < attempts) Thread.sleep(250)
        }
        return null
    }

    fun clearCache() = cache.clear()
}

fun URL.setupConnection(): HttpsURLConnection = NetworkUtil.setupConnection(this)

fun URLConnection.getEncodedInputStream(): InputStream? {
    return try {
        val inputStream = this.inputStream
        when (this.contentEncoding) {
            "gzip" -> GZIPInputStream(inputStream)
            "deflate" -> InflaterInputStream(inputStream)
            else -> inputStream
        }
    } catch (e: Exception) {
        val status = try {
            (this as? HttpsURLConnection)?.responseCode
        } catch (_: Exception) {
            null
        }
        if (status != null && status >= 400) {
            VintageResourcify.LOG.warn("HTTP {} while fetching {}", status, this.url)
        } else {
            VintageResourcify.LOG.warn("Failed to fetch {}", this.url, e)
        }
        null
    }
}

fun URL.getEncodedInputStream(): InputStream? = this.setupConnection().getEncodedInputStream()

fun URL.getString(useCache: Boolean = true, attempts: Int = 3, headers: Map<String, String> = emptyMap()): String? {
    if (useCache) return NetworkUtil.getOrFetch(this, attempts, headers)?.decodeToString()
    for (i in 0 until attempts) {
        try {
            val result = this.setupConnection()
                .apply { headers.forEach { (key, value) -> this.setRequestProperty(key, value) } }
                .getEncodedInputStream()?.bufferedReader()?.use { it.readText() }
            if (result != null) {
                return result
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        // Wait a bit before trying again
        Thread.sleep(250)
    }
    return null
}

fun URL.getStringAsync(
    useCache: Boolean = true, attempts: Int = 3,
    headers: Map<String, String> = emptyMap()
): CompletableFuture<String?> {
    if (useCache) return NetworkUtil.getOrFetchAsync(this, attempts, headers).thenApply { it?.decodeToString() }
    return supplyAsync { this.getString(false, attempts, headers) }
}

inline fun <reified T> URL.getJson(
    useCache: Boolean = true, attempts: Int = 3,
    headers: Map<String, String> = emptyMap()
): T? {
    return this.getString(useCache, attempts, headers)?.fromJson()
}

inline fun <reified T> URL.getJsonAsync(
    useCache: Boolean = true, attempts: Int = 3,
    headers: Map<String, String> = emptyMap()
): CompletableFuture<T?> {
    return this.getStringAsync(useCache, attempts, headers).thenApply { it?.fromJson() }
}

fun URL.getImage(
    useCache: Boolean = true,
    width: Float? = null,
    height: Float? = null,
    fit: ImageURLUtils.Fit = ImageURLUtils.Fit.INSIDE,
    attempts: Int = 1
): BufferedImage? {
    val url = ImageURLUtils.getTransformedImageUrl(this.toURI(), width, height, fit).toURL()
    return NetworkUtil.imageBytes(url, attempts, useCache)?.inputStream()?.use { decodeImage(it, ImageSize.GALLERY) }
}

fun URL.getImageAsync(
    useCache: Boolean = true,
    width: Float? = null,
    height: Float? = null,
    fit: ImageURLUtils.Fit = ImageURLUtils.Fit.INSIDE,
    attempts: Int = 1
): CompletableFuture<BufferedImage?> = loadImage(ImageSize.GALLERY, useCache, width, height, fit, attempts)

inline fun <reified S> URL.postAndGetString(
    data: S, attempts: Int = 3,
    headers: Map<String, String> = emptyMap()
): String? {
    for (i in 0 until attempts) {
        try {
            val con = this.setupConnection()
            val output = data.toJson()
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("Content-Length", output.length.toString())
            headers.forEach { (key, value) -> con.setRequestProperty(key, value) }
            con.doOutput = true
            con.outputStream.bufferedWriter().use { it.write(output) }
            val result = con.getEncodedInputStream()?.bufferedReader()?.use { it.readText() }
            if (result != null) {
                return result
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        // Wait a bit before trying again
        Thread.sleep(250)
    }
    return null
}

inline fun <reified T, reified S> URL.postAndGetJson(
    data: S, attempts: Int = 3,
    headers: Map<String, String> = emptyMap()
): T? {
    return postAndGetString(data, attempts, headers)?.fromJson()
}

// Ideally this wouldn't be necessary, but CurseForge doesn't encode their URLs properly
fun String.encodeUrl(): String {
    val protocol = this.substringBefore("://", "")
    val path = this.substringAfter("://")
    val host = path.substringBefore("/")
    val query = path.substringAfterLast("?", "")
    val parts = path.substringAfter("/").substringBeforeLast("?").split("/").toMutableList()
    return "${if (protocol.isNotEmpty()) "$protocol://" else ""}$host/${
        parts.joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }${if (query.isNotEmpty()) "?$query" else ""}"
}

fun String.toURI(): URI = try {
    URI(this)
} catch (_: Exception) {
    URI(this.encodeUrl())
}

fun String.toURIOrNull(): URI? = try {
    this.toURI()
} catch (_: Exception) {
    null
}

fun String.toURL(): URL? = try {
    this.toURI().toURL()
} catch (_: Exception) {
    null
}
