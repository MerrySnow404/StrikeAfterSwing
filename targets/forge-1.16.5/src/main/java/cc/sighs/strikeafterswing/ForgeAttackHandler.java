package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.AttackBridge;
import cc.sighs.strikeafterswing.common.AttackReach;
import cc.sighs.strikeafterswing.common.PendingAttackManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MobEntity;

public final class ForgeAttackHandler {
    private static final PendingAttackManager<MobEntity, Entity> PENDING_ATTACKS = new PendingAttackManager<>(
            new AttackBridge<MobEntity, Entity>() {
                @Override
                public boolean isAttackerUsable(MobEntity attacker) {
                    return attacker.isAlive() && !attacker.removed;
                }

                @Override
                public boolean isTargetUsable(Entity target) {
                    return !target.removed;
                }

                @Override
                public double horizontalDistanceSq(MobEntity attacker, Entity target) {
                    return AttackReach.horizontalDistanceSq(attacker.getX(), attacker.getZ(), target.getX(), target.getZ());
                }

                @Override
                public boolean isTargetInReach(MobEntity attacker, Entity target, double committedDistanceSq) {
                    // 先按原版 MeleeAttackGoal#getAttackReachSqr 的固定范围放行。
                    // 只比水平距离：distanceToSqr 含 Y 分量，挥击期间被击飞、被抬起或跳起来的目标会被
                    // 误判成"跑出范围"而整次命中作废，横向真的跑掉的目标依旧打空。
                    double currentDistanceSq = horizontalDistanceSq(attacker, target);
                    double vanillaReachSq = attacker.getBbWidth() * 2.0D * attacker.getBbWidth() * 2.0D
                            + target.getBbWidth();
                    if (currentDistanceSq <= vanillaReachSq) {
                        return true;
                    }
                    // 模组武器（Better Combat、百年战争等）会把 AI 的攻击距离扩到 2.5–4.5 格，
                    // 士兵也停在那里攻击；原版公式只覆盖固定范围，不能把 AI 已经确认过的命中丢掉。
                    return AttackReach.withinCommittedReach(currentDistanceSq, committedDistanceSq);
                }

                @Override
                public void performAttack(MobEntity attacker, Entity target) {
                    attacker.doHurtTarget(target);
                }
            });

    private ForgeAttackHandler() {
    }

    public static boolean delayAttack(MobEntity attacker, Entity target, int delayTicks) {
        return PENDING_ATTACKS.delayAttack(attacker, target, delayTicks);
    }

    public static void tick() {
        PENDING_ATTACKS.tick();
    }
}
