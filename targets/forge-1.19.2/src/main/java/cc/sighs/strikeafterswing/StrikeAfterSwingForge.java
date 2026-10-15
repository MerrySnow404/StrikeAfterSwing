package cc.sighs.strikeafterswing;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(StrikeAfterSwingForge.MODID)
public final class StrikeAfterSwingForge {
    public static final String MODID = "strikeafterswing";

    public StrikeAfterSwingForge() {
        WindupAttribute.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
