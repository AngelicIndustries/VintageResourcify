package industries.angelic.vintageresourcify.mixins.early.angelica;

import java.util.List;

import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.element.ShaderPackSelectionList;
import net.coderbot.iris.gui.element.shaderselection.BaseEntry;
import net.coderbot.iris.gui.element.shaderselection.DownloadEntry;
import net.coderbot.iris.gui.element.shaderselection.ShaderPackEntry;
import net.coderbot.iris.gui.screen.ShaderPackScreen;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import industries.angelic.vintageresourcify.gui.pack.PackOverlayRenderer;
import industries.angelic.vintageresourcify.gui.pack.PackScreensAddition;
import industries.angelic.vintageresourcify.services.ProjectType;
import industries.angelic.vintageresourcify.util.IrisHelper;

@Mixin(ShaderPackSelectionList.class)
public class MixinIrisShaderPackSelectionList {

    @Shadow(remap = false)
    @Final
    private List<BaseEntry> entries;

    @Shadow(remap = false)
    @Final
    private ShaderPackScreen screen;

    @Inject(method = "elementClicked(IZIII)Z", at = @At("HEAD"), remap = false, cancellable = true)
    private void resourcify$onEntryClick(int index, boolean doubleClick, int mouseX, int mouseY, int mouseButton,
        CallbackInfoReturnable<Boolean> cir) {
        if (mouseButton != 0 || index < 0 || index >= this.entries.size()) return;
        BaseEntry entry = this.entries.get(index);
        if (entry instanceof DownloadEntry) {
            GuiUtil.playButtonClickSound();
            PackScreensAddition.INSTANCE
                .openBrowser(ProjectType.IRIS_SHADER, IrisHelper.INSTANCE.getShaderpacksFolder(), this.screen);
            cir.setReturnValue(true);
        } else if (entry instanceof ShaderPackEntry) {
            PackOverlayRenderer.INSTANCE.playEntrySelectSound();
        }
    }
}
