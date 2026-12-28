package industries.angelic.vintageresourcify.util

import java.awt.image.BufferedImage
import java.io.InputStream
import java.net.URL
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import javax.imageio.ImageIO

internal enum class ImageSize(val maxEdge: Int, val maxPixels: Int) {
    ICON(256, 256 * 256),
    MARKDOWN(2048, 1024 * 1024),
    GALLERY(4096, 3840 * 2160),
}

// Limit both concurrent fetches and decoded rasters, including on cache hits. A
// cancelled CompletableFuture skips its supplier when it reaches the queue.
private val imageWorkers = Executors.newFixedThreadPool(3) { task ->
    Thread(task, "VintageResourcify image").apply { isDaemon = true }
}

internal fun URL.loadImage(
    size: ImageSize,
    useCache: Boolean = true,
    width: Float? = null,
    height: Float? = null,
    fit: ImageURLUtils.Fit = ImageURLUtils.Fit.INSIDE,
    attempts: Int = 1,
): CompletableFuture<BufferedImage?> = CompletableFuture.supplyAsync({
    val url = ImageURLUtils.getTransformedImageUrl(toURI(), width, height, fit).toURL()
    NetworkUtil.imageBytes(url, attempts, useCache)?.inputStream()?.use { decodeImage(it, size) }
}, imageWorkers)

// Inspect the header before allocating the raster. Subsample at read time so
// an icon or inline screenshot doesn't keep a full-size texture per widget.
internal fun decodeImage(input: InputStream, size: ImageSize): BufferedImage? {
    val stream = ImageIO.createImageInputStream(input) ?: return null
    stream.use {
        val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return null
        try {
            reader.setInput(stream, true, true)
            val w = reader.getWidth(0)
            val h = reader.getHeight(0)
            if (w !in 1..16384 || h !in 1..16384 || w.toLong() * h > 64_000_000) return null
            var step = (maxOf(w, h) + size.maxEdge - 1) / size.maxEdge
            while (((w + step - 1) / step) * ((h + step - 1) / step) > size.maxPixels) step++
            val params = reader.defaultReadParam
            params.setSourceSubsampling(step, step, 0, 0)
            return reader.read(0, params)
        } finally {
            reader.dispose()
        }
    }
}
