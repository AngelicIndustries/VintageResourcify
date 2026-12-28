package industries.angelic.vintageresourcify.core;

import com.gtnewhorizon.gtnhmixins.builders.IBaseTransformer.Phase;
import com.gtnewhorizon.gtnhmixins.builders.IMixins;
import com.gtnewhorizon.gtnhmixins.builders.MixinBuilder;

public enum Mixins implements IMixins {

    RESOURCE_PACK_SCREEN(new MixinBuilder("The resource pack screen").setPhase(Phase.EARLY)
        .addClientMixins(
            "minecraft.AbstractResourcePackAccessor",
            "minecraft.GuiMainMenuAccessor",
            "minecraft.PackScreenAccessor",
            "minecraft.SoundHandlerAccessor",
            "minecraft.SoundManagerAccessor",
            "minecraft.MixinGuiScreen",
            "minecraft.MixinGuiScreenResourcePacks",
            "minecraft.ResourcePackEntryAccessor",
            "minecraft.ResourcePackRepositoryEntryAccessor",
            "minecraft.MixinResourcePackListEntry")),
    ANGELICA_SHADER_SCREEN(new MixinBuilder("Angelica's shader pack screen").setPhase(Phase.EARLY)
        .addRequiredMod(TargetMod.ANGELICA)
        .addClientMixins(
            "angelica.MixinShaderPackScreen",
            "angelica.MixinIrisGuiSlot",
            "angelica.MixinIrisShaderPackEntry",
            "angelica.MixinIrisShaderPackSelectionList")),
    SWANSONG_SHADER_SCREEN(new MixinBuilder("SwanSong's shader pack screen").setPhase(Phase.EARLY)
        .addRequiredMod(TargetMod.SWANSONG)
        .addClientMixins("swansong.MixinSwanSongGuiShaders", "swansong.MixinSwanSongGuiSlotShaders"));

    private final MixinBuilder builder;

    Mixins(MixinBuilder builder) {
        this.builder = builder;
    }

    @Override
    public MixinBuilder getBuilder() {
        return builder;
    }
}
