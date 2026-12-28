package industries.angelic.vintageresourcify.util

import industries.angelic.vintageresourcify.VintageResourcify
import industries.angelic.vintageresourcify.config.Config
import industries.angelic.vintageresourcify.mixins.early.minecraft.SoundHandlerAccessor
import industries.angelic.vintageresourcify.mixins.early.minecraft.SoundManagerAccessor
import net.minecraft.client.Minecraft
import net.minecraft.client.audio.ISound
import net.minecraft.client.audio.PositionedSoundRecord
import net.minecraft.util.ResourceLocation

object ResourcifySounds {
    private val downloadChime = ResourceLocation(VintageResourcify.MODID, "download_chime")

    internal fun downloadComplete() = playWhenReady(downloadChime)


    @JvmStatic
    fun play(sound: ResourceLocation, pitch: Float = 1.0f) {
        playTracked(sound, pitch)
    }

    // Minecraft restarts audio asynchronously during a resource reload. Its delayed
    // sound queue also pauses in menus, so wait on the client tick instead.
    internal fun playWhenReady(sound: ResourceLocation, ticksLeft: Int = 60) {
        if (!Config.instance.enableSounds) return
        val handler = Minecraft.getMinecraft().soundHandler as SoundHandlerAccessor
        val manager = handler.`resourcify$getSoundManager`() as SoundManagerAccessor
        if (manager.`resourcify$isLoaded`()) play(sound)
        else if (ticksLeft > 0) ClientGuiTasks.runNextClientTick { playWhenReady(sound, ticksLeft - 1) }
    }

    internal fun playTracked(sound: ResourceLocation, pitch: Float = 1.0f): ISound? {
        if (!Config.instance.enableSounds) return null
        val record = PositionedSoundRecord.func_147674_a(sound, pitch)
        Minecraft.getMinecraft().soundHandler.playSound(record)
        return record
    }
}
