package cc.sighs.strikeafterswing.mixin;

import cc.sighs.strikeafterswing.WindupAttribute;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.ai.attributes.AttributeModifierMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 给每个 mob 的默认属性表补上攻击前摇属性。
 *
 * <p>{@code DefaultAttributes} 里每个 mob 的 {@code create*Attributes()} 最终都链到
 * {@code MobEntity#createMobAttributes()}，而 builder 一旦 {@code build()} 就会冻结、之后 {@code add}
 * 会抛异常，所以这是唯一能给生物补默认值的时机。玩家与盔甲架走
 * {@code LivingEntity#createLivingAttributes()}，因此不会拿到这个属性。
 */
@Mixin(MobEntity.class)
public abstract class MobAttributeMixin {
    @Inject(method = "createMobAttributes", at = @At("RETURN"))
    private static void strikeafterswing$addWindupAttribute(CallbackInfoReturnable<AttributeModifierMap.MutableAttribute> cir) {
        WindupAttribute.addDefault(cir.getReturnValue());
    }
}
