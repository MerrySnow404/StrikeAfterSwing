package cc.sighs.strikeafterswing.common;

/**
 * 延迟命中结算前的水平距离复检。
 *
 * <p>原版 AI 只在目标处于它自己的近战范围内时才会调用 {@code doHurtTarget}，本模组把伤害推到挥击
 * 之后结算，所以必须确认这段时间里目标没有跑掉。但"它自己的近战范围"不一定等于原版
 * {@code MeleeAttackGoal} 的那个固定值：Better Combat、百年战争这类模组会把武器攻击距离扩到
 * 2.5–4.5 格，士兵也会停在那样的距离上攻击。只用原版公式复检会把这类命中整条丢掉，因此入队时记下
 * 攻击者与目标的水平距离，结算时允许目标在这个距离附近移动；只要没有明显跑远，这次已经由 AI
 * 确认过的命中就照常结算。
 *
 * <p>垂直方向不参与：挥击期间目标被击飞、被抬起或跳起来都会改变 Y 距离，原版一旦进入
 * {@code doHurtTarget} 就不再复检，不能让这次命中因为 Y 变化作废。
 */
public final class AttackReach {
    /** 入队后目标可以继续移动的容差（格）；超过它才视为真正跑出范围。 */
    public static final double COMMIT_TOLERANCE_BLOCKS = 0.5D;

    private AttackReach() {
    }

    /** 两个实体中心之间的水平距离平方。 */
    public static double horizontalDistanceSq(double attackerX, double attackerZ, double targetX, double targetZ) {
        double dx = attackerX - targetX;
        double dz = attackerZ - targetZ;
        return dx * dx + dz * dz;
    }

    /**
     * 目标是否还在入队时的距离附近。
     *
     * <p>容差按距离叠加（{@code sqrt(committed) + tolerance}），不是按平方叠加：0.5 格容差必须
     * 在距离上成立，否则远距离入队时会被放大成一大截。
     */
    public static boolean withinCommittedReach(double currentDistanceSq, double committedDistanceSq) {
        double allowed = Math.sqrt(committedDistanceSq) + COMMIT_TOLERANCE_BLOCKS;
        return currentDistanceSq <= allowed * allowed;
    }
}
