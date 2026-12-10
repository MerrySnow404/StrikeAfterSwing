package cc.sighs.strikeafterswing.common;

public interface AttackBridge<M, E> {
    boolean isAttackerUsable(M attacker);

    boolean isTargetUsable(E target);

    /**
     * 入队时攻击者与目标的水平距离平方。
     *
     * <p>AI 调用 {@code doHurtTarget} 的那一刻已经用**它自己的**近战范围确认过目标可达，而这个范围
     * 可能被模组武器扩大（Better Combat、百年战争等会让士兵停在 2.5–4.5 格外攻击）。入队距离因此
     * 比原版固定公式更接近"AI 认为能打到的位置"，结算复检时用它作为基准。
     */
    double horizontalDistanceSq(M attacker, E target);

    /**
     * 延迟结束、真正结算这次命中之前，攻击者是否还够得到目标。
     *
     * <p>原版是"能不能打到"和"造成伤害"发生在同一刻：AI 先确认目标在近战范围内，随后立刻调用
     * {@code doHurtTarget}。本模组把后半步推到了挥击之后，所以必须在这里重新确认一次，否则目标在
     * 挥击期间跑开也会挨打。
     *
     * <p>先用该版本自己的原版近战范围判定放行；超出后还要接受 {@link AttackReach#withinCommittedReach}
     * ——AI 可能用的是被模组扩大的武器攻击距离，不能用原版固定范围把它已经确认过的命中丢掉。
     *
     * <p>这个复检**只看水平方向**：原版近战判定（1.21+ 的攻击盒）垂直方向零容差，而目标在挥击期间
     * 被击飞、被抬起或跳起来是常有的事，按原样复检会把一次已经入队的命中整条丢掉。判定写法留在各
     * target（平台 API 不同），语义在这里定。
     *
     * @param committedDistanceSq 入队时的水平距离平方，见 {@link #horizontalDistanceSq}
     */
    boolean isTargetInReach(M attacker, E target, double committedDistanceSq);

    void performAttack(M attacker, E target);
}
