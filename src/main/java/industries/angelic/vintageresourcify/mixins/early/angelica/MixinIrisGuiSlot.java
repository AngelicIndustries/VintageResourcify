package industries.angelic.vintageresourcify.mixins.early.angelica;

import net.coderbot.iris.gui.element.IrisGuiSlot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import industries.angelic.vintageresourcify.gui.pack.PackScreensAddition;

@Mixin(IrisGuiSlot.class)
public abstract class MixinIrisGuiSlot {

    // Iris dispatches handleMouseInput(), then reads the same wheel event again for its own list.
    @ModifyExpressionValue(
        method = "drawScreen",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I", remap = false),
        require = 0)
    private int resourcify$skipWheelBehindPopup(int delta) {
        return PackScreensAddition.INSTANCE.hasOpenPopup() ? 0 : delta;
    }
}
