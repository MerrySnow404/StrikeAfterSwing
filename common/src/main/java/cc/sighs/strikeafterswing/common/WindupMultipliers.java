package cc.sighs.strikeafterswing.common;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 把实体属性给出的前摇基数与 JSON 配置里的倍率合成最终挥击时长。
 *
 * <p>各 target 把攻击者的实体 id、属性 {@code strikeafterswing:attack_windup} 的值和原版
 * {@code getCurrentSwingDuration} 的返回值传入：属性替代原版写死的基数（{@link #VANILLA_BASE_TICKS}），
 * 原版自己在基数之上的加减（急迫/挖掘疲劳；26.1.2 还包括手持物品的挥击动画时长）以差值形式保留，
 * 再乘上配置文件里该实体的倍率——属性与倍率是**独立乘算**关系。没有倍率条目时用
 * {@link #DEFAULT_MULTIPLIER}，所以配置缺失或为空时得到的就是属性值；属性本身默认等于原版基数，
 * 因此什么都不配时与本模组改造前逐 tick 一致。
 *
 * <p>最后再过一次 {@link WindupLimits} 的下限：短挥击被抬高到配置的最小值，长挥击不受影响。
 */
public final class WindupMultipliers {
    public static final double DEFAULT_MULTIPLIER = 1.0D;
    /**
     * 原版 {@code getCurrentSwingDuration} 的固定基数，也是属性 {@code strikeafterswing:attack_windup}
     * 的默认值与取值范围下限的参照：1.16.5–1.21.1 是写死的 6，26.1.2 是物品 {@code SwingAnimation} 的默认时长。
     */
    public static final double VANILLA_BASE_TICKS = 6.0D;
    /** 防止写错的倍率把前摇变成一个永不结束的等待。 */
    public static final int MAX_SWING_DURATION_TICKS = 72000;

    /** 客户端渲染线程与服务端 tick 线程都会读它（单人游戏里是同一个 JVM），所以要 volatile。 */
    private static volatile Map<String, Double> multipliers = Collections.emptyMap();

    private WindupMultipliers() {
    }

    public static void replaceAll(Map<String, Double> loaded) {
        multipliers = loaded == null || loaded.isEmpty()
                ? Collections.<String, Double>emptyMap()
                : Collections.unmodifiableMap(new HashMap<String, Double>(loaded));
    }

    public static double multiplierFor(String entityId) {
        Double multiplier = entityId == null ? null : multipliers.get(entityId);
        return multiplier == null ? DEFAULT_MULTIPLIER : multiplier.doubleValue();
    }

    /**
     * 最终挥击时长 = 四舍五入(（属性基数 + 原版在基数之上的加减）× 配置倍率)，再过一次
     * {@link WindupLimits} 的下限，最后夹到 [1, {@link #MAX_SWING_DURATION_TICKS}]。
     *
     * @param attributeTicks 属性给出的前摇基数（tick），生物没有该属性时传 {@link #VANILLA_BASE_TICKS}
     * @param vanillaTicks   原版 {@code getCurrentSwingDuration} 的返回值，用来取出原版自己的加减量
     */
    public static int resolve(String entityId, double attributeTicks, int vanillaTicks) {
        double windup = attributeTicks + (vanillaTicks - VANILLA_BASE_TICKS);
        long scaled = Math.round(windup * multiplierFor(entityId));
        // 下限作用在最终时长上：只抬高过短的挥击，本来就更长的挥击原样保留。
        if (scaled < WindupLimits.minTicks()) {
            scaled = WindupLimits.minTicks();
        }
        if (scaled < 1L) {
            return 1;
        }
        return scaled > MAX_SWING_DURATION_TICKS ? MAX_SWING_DURATION_TICKS : (int) scaled;
    }
}
