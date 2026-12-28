package industries.angelic.vintageresourcify.util

import org.junit.Assert.*
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URLConnection
import java.net.URL
import java.util.zip.DeflaterOutputStream
import javax.imageio.ImageIO

class ImageLoaderTest {
    private fun png(width: Int, height: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, 0x80FF0080.toInt())
        ImageIO.write(image, "png", output)
        return output.toByteArray()
    }

    @Test fun sameScreenshotGetsDifferentBudgetsForIconsReadmesAndGallery() {
        val data = png(2048, 1024)
        val expected = mapOf(ImageSize.ICON to 256, ImageSize.MARKDOWN to 1024, ImageSize.GALLERY to 2048)
        for ((size, width) in expected) {
            val result = decodeImage(data.inputStream(), size)!!
            assertEquals(width, result.width)
            assertEquals(width / 2, result.height)
            assertEquals(0x80FF0080.toInt(), result.getRGB(0, 0))
        }
    }

    @Test fun rejectUnsupportedResponsesAndOversizedDimensions() {
        assertNull(decodeImage("<html>error</html>".byteInputStream(), ImageSize.ICON))
        assertNull(decodeImage(png(1, 16385).inputStream(), ImageSize.MARKDOWN))
        val narrow = decodeImage(png(1, 16384).inputStream(), ImageSize.MARKDOWN)!!
        assertEquals(1, narrow.width)
        assertEquals(2048, narrow.height)
    }

    @Test fun deflateResponsesDecodeAsImages() {
        val data = png(32, 16)
        val compressed = ByteArrayOutputStream()
        DeflaterOutputStream(compressed).use { it.write(data) }
        val con = object : URLConnection(URL("https://example.invalid/icon.png")) {
            override fun connect() = Unit
            override fun getContentEncoding() = "deflate"
            override fun getInputStream() = compressed.toByteArray().inputStream()
        }
        con.getEncodedInputStream()!!.use { assertArrayEquals(data, it.readBytes()) }
    }
}
