package industries.angelic.vintageresourcify.mixins.early.minecraft;

import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SoundHandler.class)
public interface SoundHandlerAccessor {

    @Accessor("sndManager")
    SoundManager resourcify$getSoundManager();
}
