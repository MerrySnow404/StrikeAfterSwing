package cc.sighs.strikeafterswing.mixin;

import cc.sighs.strikeafterswing.WindupAttribute;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在内置注册表被冻结之前把攻击前摇属性注册进去。
 *
 * <p>Fabric 没有属性注册事件，而 {@code BuiltInRegistries} 的静态初始化本身就要求 bootstrap 已经跑过，
 * 所以能注册的窗口只有「原版 {@code BuiltInRegistries#bootStrap} 跑完、{@code freeze} 之前」：
 * {@code preLaunch} 入口点会抛 {@code Not bootstrapped}，{@code main} 入口点会抛
 * {@code Registry is already frozen}，两者都实测过。注入 {@code freeze} 的开头是最后一个还没冻结的时刻，
 * 属性因此排在原版属性之后；客户端与服务端都走这条路径，插入顺序一致，不影响同步。
 */
@Mixin(BuiltInRegistries.class)
public abstract class BuiltInRegistriesMixin {
    @Inject(method = "freeze", at = @At("HEAD"))
    private static void strikeafterswing$registerWindupAttribute(CallbackInfo ci) {
        WindupAttribute.bootstrap();
    }
}
