package cc.sighs.strikeafterswing.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mob.class)
public interface MobAccessor {
    /**
     * 1.21.1 的 {@code Mob#getAttackBoundingBox()} 是 protected，用访问器读原版自己算出来的攻击盒，
     * 而不是在 target 里重算一遍它的外扩常量。
     */
    @Invoker("getAttackBoundingBox")
    AABB strikeafterswing$getAttackBoundingBox();
}
