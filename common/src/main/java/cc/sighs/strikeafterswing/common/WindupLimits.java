package cc.sighs.strikeafterswing.common;

/**
 * 攻击前摇的下限（tick）：短挥击也要至少持续这么久，给玩家留出闪避/招架的反应时间。
 *
 * <p>值来自模组的 JSON 配置，默认 {@link #DEFAULT_MIN_TICKS}（0 = 不设下限，行为与本模组之前完全一致）。
 * 下限作用在**最终时长**上（属性基数 × 配置倍率之后），所以它只抬高过短的挥击，本来就更长的挥击原样保留；
 * 挥击动画与命中时机由同一个返回值驱动，因此两者一起被抬高。
 *
 * <p>黑名单生物不经过这段逻辑（它们完全走原版）。
 */
public final class WindupLimits {
    /** 默认不设下限。 */
    public static final int DEFAULT_MIN_TICKS = 0;

    /** 客户端渲染线程与服务端 tick 线程都会读它（单人游戏里是同一个 JVM），所以要 volatile。 */
    private static volatile int minTicks = DEFAULT_MIN_TICKS;

    private WindupLimits() {
    }

    public static void replaceMin(int loadedMinTicks) {
        minTicks = Math.max(0, loadedMinTicks);
    }

    public static int minTicks() {
        return minTicks;
    }
}
