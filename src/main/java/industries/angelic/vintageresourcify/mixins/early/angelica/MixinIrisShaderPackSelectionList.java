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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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

    @Unique
    private boolean resourcify$initialLoad;

    @Unique
    private String resourcify$pendingSelection;

    @Inject(method = "refresh", at = @At("HEAD"), remap = false)
    private void resourcify$rememberSelection(CallbackInfo ci) {
        ShaderPackSelectionList list = (ShaderPackSelectionList) (Object) this;
        this.resourcify$initialLoad = this.entries.isEmpty();
        ShaderPackEntry selected = list.getSelected();
        this.resourcify$pendingSelection = selected != null && selected != list.getApplied() ? selected.getPackName()
            : null;
    }

    // Only center the active pack when opening the screen. Folder events also call refresh().
    @Redirect(
        method = "refresh",
        at = @At(value = "INVOKE", target = "Lnet/coderbot/iris/gui/element/ShaderPackSelectionList;scrollToIndex(I)V"),
        remap = false,
        require = 0)
    private void resourcify$keepScroll(ShaderPackSelectionList list, int index) {
        if (this.resourcify$initialLoad) list.scrollToIndex(index);
    }

    @Inject(method = "refresh", at = @At("RETURN"), remap = false)
    private void resourcify$restoreSelection(CallbackInfo ci) {
        // Iris clears entries but retains the old references if a file disappeared during a watcher refresh.
        ShaderPackSelectionList list = (ShaderPackSelectionList) (Object) this;
        if (list.getApplied() != null && !this.entries.contains(list.getApplied())) list.setApplied(null);
        if (list.getSelected() != null && !this.entries.contains(list.getSelected())) list.setSelected(null);
        if (this.resourcify$pendingSelection == null) return;
        for (BaseEntry entry : this.entries) {
            if (entry instanceof ShaderPackEntry pack && this.resourcify$pendingSelection.equals(pack.getPackName())) {
                list.setSelected(pack);
                return;
            }
        }
    }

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
