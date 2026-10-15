package cc.sighs.strikeafterswing.common;

public interface AttackBridge<M, E> {
    boolean isAttackerUsable(M attacker);

    boolean isTargetUsable(E target);

    /**
     * 延迟结束、真正结算这次命中之前，攻击者是否还够得到目标。
     *
     * <p>原版是"能不能打到"和"造成伤害"发生在同一刻：AI 先确认目标在近战范围内，随后立刻调用
     * {@code doHurtTarget}。本模组把后半步推到了挥击之后，所以必须在这里用该版本自己的范围判定重新
     * 确认一次，否则目标在挥击期间跑开也会挨打。
     *
     * <p>这个复检**只看水平方向**：原版近战判定（1.21+ 的攻击盒）垂直方向零容差，而目标在挥击期间
     * 被击飞、被抬起或跳起来是常有的事，按原样复检会把一次已经入队的命中整条丢掉。判定写法留在各
     * target（平台 API 不同），语义在这里定。
     */
    boolean isTargetInReach(M attacker, E target);

    void performAttack(M attacker, E target);
}
