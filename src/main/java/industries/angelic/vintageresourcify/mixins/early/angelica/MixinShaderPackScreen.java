package industries.angelic.vintageresourcify.mixins.early.angelica;

import java.util.Objects;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gui.NavigationController;
import net.coderbot.iris.gui.element.ShaderPackSelectionList;
import net.coderbot.iris.gui.element.shaderselection.ShaderPackEntry;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.gui.GuiScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import industries.angelic.vintageresourcify.gui.pack.PackOverlayRenderer;
import industries.angelic.vintageresourcify.gui.pack.PackScreensAddition;
import industries.angelic.vintageresourcify.gui.pack.ShaderPackPreview;
import industries.angelic.vintageresourcify.services.ProjectType;
import industries.angelic.vintageresourcify.util.IrisHelper;

/**
 * Adds the Resourcify "+" overlay button to Angelica's Iris shader pack
 * selection screen. Registered only when Angelica is loaded.
 */
@Mixin(ShaderPackScreen.class)
public class MixinShaderPackScreen extends GuiScreen implements ShaderPackPreview {

    @Shadow(remap = false)
    private boolean guiHidden;

    @Shadow(remap = false)
    private ShaderPackSelectionList shaderPackList;

    @Shadow(remap = false)
    private NavigationController navigation;

    @Unique
    private ShaderPackSelectionList resourcify$previousList;

    @Unique
    private String resourcify$appliedName;

    @Unique
    private Boolean resourcify$appliedEnabled;

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void resourcify$rememberApplied(CallbackInfo ci) {
        this.resourcify$appliedName = Iris.getIrisConfig()
            .getShaderPackName()
            .orElse(null);
        this.resourcify$appliedEnabled = Iris.getIrisConfig()
            .areShadersEnabled();
    }

    @Inject(method = "initGui", at = @At("HEAD"))
    private void resourcify$saveList(CallbackInfo ci) {
        this.resourcify$previousList = this.shaderPackList;
        // A browser action can switch shaders while this screen is closed. Don't reuse the old settings tree.
        if (this.resourcify$appliedEnabled != null && (this.resourcify$appliedEnabled != Iris.getIrisConfig()
            .areShadersEnabled()
            || !Objects.equals(
                this.resourcify$appliedName,
                Iris.getIrisConfig()
                    .getShaderPackName()
                    .orElse(null)))) {
            this.navigation = null;
        } else {
            this.resourcify$appliedEnabled = null;
        }
    }

    @Inject(method = "initGui", at = @At("TAIL"))
    private void resourcify$restoreList(CallbackInfo ci) {
        ShaderPackSelectionList previous = this.resourcify$previousList;
        this.resourcify$previousList = null;
        if (previous == null) return;
        this.shaderPackList.scrollBy(previous.getAmountScrolled() - this.shaderPackList.getAmountScrolled());
        if (this.resourcify$appliedEnabled != null) {
            this.resourcify$appliedEnabled = null;
            ((ShaderPackScreen) (Object) this).refreshForChangedPack();
            if (this.shaderPackList.getApplied() != null) return;
        }
        ShaderPackEntry selected = previous.getSelected();
        if (selected == null) return;
        this.shaderPackList.select(selected.getPackName());
        ShaderPackEntry restored = this.shaderPackList.getSelected();
        if (restored != null && selected.getPackName()
            .equals(restored.getPackName())) {
            this.shaderPackList.getTopButtonRow()
                .setShadersEnabled(previous.getTopButtonRow().shadersEnabled);
        }
    }

    @Override
    public boolean resourcify$isPreviewActive() {
        return this.guiHidden;
    }

    @Inject(method = "drawScreen", at = @At("HEAD"))
    private void resourcify$resetDeleteRegions(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        PackOverlayRenderer.INSTANCE.beginFrame();
    }

    @Inject(method = "drawScreen", at = @At("TAIL"))
    private void resourcify$drawAddButton(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (!this.guiHidden) {
            PackScreensAddition.INSTANCE.onRender(
                ProjectType.IRIS_SHADER,
                IrisHelper.INSTANCE.getShaderpacksFolder(),
                (GuiScreen) (Object) this,
                mouseX,
                mouseY);
        }
        PackOverlayRenderer.INSTANCE.endFrame();
    }

    @ModifyVariable(method = "drawScreen", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int resourcify$maskMouseXWhenUpdatePanelOpen(int mouseX) {
        return this.resourcify$shouldMaskParentMouse() ? 0 : mouseX;
    }

    @ModifyVariable(method = "drawScreen", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int resourcify$maskMouseYWhenUpdatePanelOpen(int mouseY) {
        return this.resourcify$shouldMaskParentMouse() ? 0 : mouseY;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void resourcify$clickAddOrDelete(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        if (this.guiHidden) return;
        GuiScreen self = (GuiScreen) (Object) this;
        if (PackOverlayRenderer.INSTANCE.handleDeleteClick(mouseX, mouseY, mouseButton, self)) {
            ci.cancel();
            return;
        }
        if (PackScreensAddition.INSTANCE.onMouseClick(
            mouseX,
            mouseY,
            mouseButton,
            ProjectType.IRIS_SHADER,
            IrisHelper.INSTANCE.getShaderpacksFolder(),
            self)) {
            ci.cancel();
        }
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void resourcify$keyTyped(char typedChar, int keyCode, CallbackInfo ci) {
        if (!this.guiHidden && PackScreensAddition.INSTANCE.onKeyTyped(keyCode)) {
            ci.cancel();
        }
    }

    private boolean resourcify$shouldMaskParentMouse() {
        return !this.guiHidden && PackScreensAddition.INSTANCE
            .shouldMaskParentMouse(ProjectType.IRIS_SHADER, IrisHelper.INSTANCE.getShaderpacksFolder());
    }
}
