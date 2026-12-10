package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.AttackBridge;
import cc.sighs.strikeafterswing.common.AttackReach;
import cc.sighs.strikeafterswing.common.PendingAttackManager;
import cc.sighs.strikeafterswing.mixin.MobAccessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.AABB;

public final class NeoForgeAttackHandler {
    private static final PendingAttackManager<Mob, Entity> PENDING_ATTACKS = new PendingAttackManager<>(
            new AttackBridge<Mob, Entity>() {
                @Override
                public boolean isAttackerUsable(Mob attacker) {
                    return attacker.isAlive() && !attacker.isRemoved();
                }

                @Override
                public boolean isTargetUsable(Entity target) {
                    return !target.isRemoved();
                }

                @Override
                public double horizontalDistanceSq(Mob attacker, Entity target) {
                    return AttackReach.horizontalDistanceSq(attacker.getX(), attacker.getZ(), target.getX(), target.getZ());
                }

                @Override
                public boolean isTargetInReach(Mob attacker, Entity target, double committedDistanceSq) {
                    // 用原版自己的近战范围判定（1.21+ 是攻击盒相交，26.1.2 还会算上 ATTACK_RANGE 组件）。
                    if (!(target instanceof LivingEntity)) {
                        return true;
                    }
                    LivingEntity living = (LivingEntity) target;
                    if (attacker.isWithinMeleeAttackRange(living)) {
                        return true;
                    }
                    // 原版近战盒只在水平方向外扩（Mob#getAttackBoundingBox 里的 inflate(..., 0.0, ...)），
                    // 垂直方向零容差，而这次复检发生在整个挥击时长之后：挥击期间被击飞、被抬起或跳起来的
                    // 目标会被误判成"跑出范围"，整次已经入队的命中作废。这里照 Mob#isWithinMeleeAttackRange
                    // 的取法拿到同一个攻击盒，沿 Y 平移到目标脚下再判一次，等于只看水平位移——横向真的跑掉的
                    // 目标依旧打空。
                    // 用 getBoundingBox 而不是原版的 getHitbox：后者是 protected，用前者四个 1.21+ 的
                    // target 才能共用同一份实现（乘客的 hitbox 会抬高，这里不需要那个细节）。
                    AttackRange attackRange = attacker.getActiveItem().get(DataComponents.ATTACK_RANGE);
                    double maxRange = attackRange == null
                            ? MobAccessor.strikeafterswing$getDefaultAttackReach()
                            : attackRange.effectiveMaxRange(attacker);
                    double minRange = attackRange == null ? 0.0 : attackRange.effectiveMinRange(attacker);
                    MobAccessor accessor = (MobAccessor) attacker;
                    AABB hitbox = living.getBoundingBox();
                    AABB maxBox = accessor.strikeafterswing$getAttackBoundingBox(maxRange);
                    double dy = hitbox.minY - maxBox.minY;
                    if (maxBox.move(0.0, dy, 0.0).intersects(hitbox)
                            && (minRange <= 0.0
                                    || !accessor.strikeafterswing$getAttackBoundingBox(minRange)
                                            .move(0.0, dy, 0.0).intersects(hitbox))) {
                        return true;
                    }
                    // 原版攻击盒只覆盖原版固定范围；模组武器（Better Combat、百年战争等）会把
                    // AI 的攻击距离扩到 2.5–4.5 格，士兵也停在那里。入队时 AI 已经确认过可达，
                    // 允许目标在入队距离附近小幅移动，避免把整次命中误判成跑出范围。
                    return AttackReach.withinCommittedReach(horizontalDistanceSq(attacker, target), committedDistanceSq);
                }

                @Override
                public void performAttack(Mob attacker, Entity target) {
                    if (attacker.level() instanceof ServerLevel serverLevel) {
                        attacker.doHurtTarget(serverLevel, target);
                    }
                }
            });

    private NeoForgeAttackHandler() {
    }

    public static boolean delayAttack(Mob attacker, Entity target, int delayTicks) {
        return PENDING_ATTACKS.delayAttack(attacker, target, delayTicks);
    }

    public static void tick() {
        PENDING_ATTACKS.tick();
    }
}
