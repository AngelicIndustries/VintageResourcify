package industries.angelic.vintageresourcify.mixins.early.minecraft;

import net.minecraft.client.audio.SoundManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SoundManager.class)
public interface SoundManagerAccessor {

    @Accessor("loaded")
    boolean resourcify$isLoaded();
}
