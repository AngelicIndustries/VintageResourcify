package industries.angelic.vintageresourcify.core;

import com.gtnewhorizon.gtnhmixins.builders.ITargetMod;
import com.gtnewhorizon.gtnhmixins.builders.TargetModBuilder;

/** Optional targets, found by coremod or by class, as the early mixins load before mods are known. */
public enum TargetMod implements ITargetMod {

    /** Angelica ships Iris's shader pack screen. */
    ANGELICA(new TargetModBuilder().setModId("angelica")
        .setCoreModClass("com.gtnewhorizons.angelica.loading.AngelicaTweaker")
        .setTargetClass("net.coderbot.iris.gui.screen.ShaderPackScreen")),
    SWANSONG(new TargetModBuilder().setModId("swansong")
        .setCoreModClass("com.ventooth.swansong.asm.CoreLoadingPlugin")
        .setTargetClass("com.ventooth.swansong.gui.GuiShaders"));

    private final TargetModBuilder builder;

    TargetMod(TargetModBuilder builder) {
        this.builder = builder;
    }

    @Override
    public TargetModBuilder getBuilder() {
        return builder;
    }
}
