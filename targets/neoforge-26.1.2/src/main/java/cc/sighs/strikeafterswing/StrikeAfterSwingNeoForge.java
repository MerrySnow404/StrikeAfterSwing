package cc.sighs.strikeafterswing;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(StrikeAfterSwingNeoForge.MODID)
public final class StrikeAfterSwingNeoForge {
    public static final String MODID = "strikeafterswing";

    public StrikeAfterSwingNeoForge(IEventBus modEventBus) {
        WindupAttribute.register(modEventBus);
    }
}
