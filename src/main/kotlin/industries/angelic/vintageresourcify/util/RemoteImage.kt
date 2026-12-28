package industries.angelic.vintageresourcify.util

import com.cleanroommc.modularui.api.widget.IWidget
import industries.angelic.vintageresourcify.VintageResourcify
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.renderer.texture.TextureUtil
import org.lwjgl.opengl.GL11
import java.awt.image.BufferedImage
import java.net.URL
import java.util.concurrent.CompletableFuture

// These are immutable images. DynamicTexture retains a CPU copy for later
// edits, and 1.7.10's uploadTextureImage allocates 16 MiB even for tiny icons.
internal fun uploadStaticImage(image: BufferedImage): Int {
    val id = TextureUtil.glGenTextures()
    try {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        TextureUtil.allocateTexture(id, image.width, image.height)
        TextureUtil.uploadTexture(id, pixels, image.width, image.height)
        return id
    } catch (error: Throwable) {
        TextureUtil.deleteTexture(id)
        throw error
    }
}

/** One widget owns one texture. No registration in Minecraft's permanent texture map. */
internal class RemoteImage(private val owner: IWidget, private val size: ImageSize) {
    private var pending: CompletableFuture<BufferedImage?>? = null
    private var texture: Int? = null
    var width = 0
        private set
    var height = 0
        private set
    var failed = false
        private set

    fun request(url: URL, onComplete: () -> Unit = {}) {
        if (pending != null || texture != null || failed) return
        val request = url.loadImage(size)
        pending = request
        request.whenComplete { image, error ->
            if (request.isCancelled) return@whenComplete
            Minecraft.getMinecraft().func_152344_a {
                // The gallery can go A -> B -> A while A is still loading.
                if (pending !== request) return@func_152344_a
                pending = null
                if (!owner.isValid) return@func_152344_a
                if (image == null) {
                    VintageResourcify.LOG.warn("Failed to load image {}", url, error)
                    failed = true
                } else {
                    try {
                        texture = uploadStaticImage(image)
                        width = image.width
                        height = image.height
                    } catch (e: Exception) {
                        VintageResourcify.LOG.warn("Failed to upload image {}", url, e)
                        failed = true
                    }
                }
                onComplete()
            }
        }
    }

    fun draw(x: Int, y: Int, drawWidth: Int, drawHeight: Int) {
        val current = texture ?: return
        // The preceding widget may have left texturing or blending disabled.
        GL11.glEnable(GL11.GL_TEXTURE_2D)
        GL11.glEnable(GL11.GL_BLEND)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, current)
        GL11.glColor4f(1f, 1f, 1f, 1f)
        Gui.func_152125_a(x, y, 0f, 0f, width, height, drawWidth, drawHeight, width.toFloat(), height.toFloat())
    }

    fun clear() {
        pending?.cancel(false)
        pending = null
        texture?.let { TextureUtil.deleteTexture(it) }
        texture = null
        width = 0
        height = 0
        failed = false
    }
}
