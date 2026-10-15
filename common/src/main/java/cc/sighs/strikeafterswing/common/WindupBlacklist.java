package cc.sighs.strikeafterswing.common;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 完全不接管的实体类型 id 黑名单：名单上的生物既能保持原版挥击动画，也能保持原版命中时机。
 *
 * <p>各 target 把攻击者的实体 id 传入。名单为空时任何生物都不受影响，所以配置缺失或为空都与原版
 * 时序完全一致。黑名单优先于 {@link WindupMultipliers}：同一个 id 同时出现在两份配置里时，
 * 按黑名单处理（倍率对它不生效）。
 */
public final class WindupBlacklist {
    /** 客户端渲染线程与服务端 tick 线程都会读它（单人游戏里是同一个 JVM），所以要 volatile。 */
    private static volatile Set<String> blacklist = Collections.emptySet();

    private WindupBlacklist() {
    }

    public static void replaceAll(Collection<String> loaded) {
        blacklist = loaded == null || loaded.isEmpty()
                ? Collections.<String>emptySet()
                : Collections.unmodifiableSet(new HashSet<String>(loaded));
    }

    public static boolean isBlacklisted(String entityId) {
        return entityId != null && blacklist.contains(entityId);
    }
}
