package cc.sighs.strikeafterswing.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mob.class)
public interface MobAccessor {
    /**
     * 26.1.2 的 {@code Mob#getAttackBoundingBox(double)} 是 protected，用访问器读原版自己算出来的
     * 攻击盒，而不是在 target 里重算它的外扩量。
     */
    @Invoker("getAttackBoundingBox")
    AABB strikeafterswing$getAttackBoundingBox(double horizontalExpansion);

    /**
     * 武器上没有 ATTACK_RANGE 组件时，{@code Mob#isWithinMeleeAttackRange} 用的就是 Mob 里这个私有
     * 常量，同样用访问器读，避免在 target 里抄一份会漂移的数值。
     */
    @Accessor("DEFAULT_ATTACK_REACH")
    static double strikeafterswing$getDefaultAttackReach() {
        throw new AssertionError();
    }
}
