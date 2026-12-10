package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.WindupBlacklist;
import cc.sighs.strikeafterswing.common.WindupLimits;
import cc.sighs.strikeafterswing.common.WindupMultipliers;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.util.registry.Registry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 读取 {@code config/strikeafterswing/} 下的三份配置：{@code windup.json}
 * （实体类型 id 到攻击前摇倍率的扁平映射，文件缺失或某个实体没有条目都表示 1.0）、
 * {@code blacklist.json}（完全不接管的实体类型 id 数组）和 {@code limits.json}
 * （{@code minWindupTicks}：最终挥击时长的下限，0 表示不设下限）。
 *
 * <p>三份文件都按 mtime 或大小变化在最多两秒后的下一次查询时自动重载，不需要重启；文件被删除则退回
 * 默认值（倍率清空、黑名单清空、下限 0）且不重建。客户端与服务端都会各自读取自己实例的那份配置。
 *
 * <p>倍率作用在 {@link WindupAttribute} 给出的前摇基数上（属性缺省等于原版基数），两者独立乘算；
 * 合成公式在 {@code common} 的 {@code WindupMultipliers#resolve}，下限在乘完之后作为下界生效。
 */
public final class WindupConfig {
    private static final Logger LOGGER = LogManager.getLogger("strikeafterswing");
    private static final Path DIR = FMLPaths.CONFIGDIR.get().resolve("strikeafterswing");
    private static final Path MULTIPLIER_FILE = DIR.resolve("windup.json");
    private static final Path BLACKLIST_FILE = DIR.resolve("blacklist.json");
    private static final Path LIMITS_FILE = DIR.resolve("limits.json");
    /** 首次运行时写出来的示例内容；黑名单与下限的示例必须是"不生效"的，否则更新后的首次运行就会改变行为。 */
    private static final String DEFAULT_MULTIPLIERS = "{\n  \"minecraft:zombie\": 1.0\n}\n";
    private static final String DEFAULT_BLACKLIST = "[]\n";
    private static final String DEFAULT_LIMITS = "{\n  \"minWindupTicks\": 0\n}\n";
    /** 两次文件检查之间的最小间隔：足够快，又不至于每 tick 都去 stat 文件。 */
    private static final long CHECK_INTERVAL_NANOS = 2_000_000_000L;

    /** 下一次允许检查文件的时间；查询路径只读这一个 volatile 字段。 */
    private static volatile long nextCheck;

    private static final WatchedConfig MULTIPLIERS = new WatchedConfig(MULTIPLIER_FILE, DEFAULT_MULTIPLIERS) {
        @Override
        void apply(String json) {
            WindupMultipliers.replaceAll(json == null ? null : parseMultipliers(json));
        }
    };
    private static final WatchedConfig BLACKLIST = new WatchedConfig(BLACKLIST_FILE, DEFAULT_BLACKLIST) {
        @Override
        void apply(String json) {
            WindupBlacklist.replaceAll(json == null ? null : parseBlacklist(json));
        }
    };
    private static final WatchedConfig LIMITS = new WatchedConfig(LIMITS_FILE, DEFAULT_LIMITS) {
        @Override
        void apply(String json) {
            WindupLimits.replaceMin(json == null ? WindupLimits.DEFAULT_MIN_TICKS : parseMinTicks(json));
        }
    };

    private WindupConfig() {
    }

    public static int scaleSwingDuration(LivingEntity entity, int vanillaTicks) {
        reloadIfDue();
        String id = entityId(entity);
        if (WindupBlacklist.isBlacklisted(id)) {
            // 黑名单生物完全不接管：属性与倍率都不生效，挥击动画保持原版时长。
            return vanillaTicks;
        }
        // 属性给前摇基数（缺省等于原版基数），配置文件给倍率，两者独立乘算。
        return WindupMultipliers.resolve(id, WindupAttribute.windupTicks(entity), vanillaTicks);
    }

    /** 黑名单生物：本模组不延后它的攻击，直接走原版。 */
    public static boolean isBlacklisted(Entity entity) {
        reloadIfDue();
        return WindupBlacklist.isBlacklisted(entityId(entity));
    }

    private static void reloadIfDue() {
        if (System.nanoTime() >= nextCheck) {
            refresh();
        }
    }

    // 只把 id 的字符串形式传入 common（26.1.2 把 ResourceLocation 改名为 Identifier）。
    private static String entityId(Entity entity) {
        Object id = Registry.ENTITY_TYPE.getKey(entity.getType());
        return id == null ? null : id.toString();
    }

    private static synchronized void refresh() {
        long now = System.nanoTime();
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + CHECK_INTERVAL_NANOS;
        MULTIPLIERS.reload();
        BLACKLIST.reload();
        LIMITS.reload();
    }

    private static Map<String, Double> parseMultipliers(String json) {
        Map<String, Double> multipliers = new HashMap<String, Double>();
        // 1.16.5 自带的 Gson 还没有静态的 JsonParser.parseString。
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonObject()) {
            LOGGER.warn("Attack windup config {} must be a JSON object of \"entity id\": multiplier", MULTIPLIER_FILE);
            return multipliers;
        }
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                LOGGER.warn("Ignoring attack windup multiplier for {}: not a number", entry.getKey());
                continue;
            }
            double multiplier = value.getAsDouble();
            // 写成取反比较，这样 NaN 也会被拒绝。
            if (!(multiplier >= 0.0D) || Double.isInfinite(multiplier)) {
                LOGGER.warn("Ignoring attack windup multiplier for {}: {}", entry.getKey(), multiplier);
                continue;
            }
            multipliers.put(entry.getKey(), multiplier);
        }
        return multipliers;
    }

    private static Set<String> parseBlacklist(String json) {
        Set<String> blacklist = new HashSet<String>();
        // 1.16.5 自带的 Gson 还没有静态的 JsonParser.parseString。
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonArray()) {
            LOGGER.warn("Mob blacklist {} must be a JSON array of entity ids", BLACKLIST_FILE);
            return blacklist;
        }
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                LOGGER.warn("Ignoring mob blacklist entry {}: not an entity id", element);
                continue;
            }
            blacklist.add(element.getAsString());
        }
        return blacklist;
    }

    /** 只认 {@code minWindupTicks}；不是对象、不是数字或为负时退回 0（不设下限），其它键不关心。 */
    private static int parseMinTicks(String json) {
        // 1.16.5 自带的 Gson 还没有静态的 JsonParser.parseString。
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonObject()) {
            LOGGER.warn("Windup limits {} must be a JSON object with \"minWindupTicks\": ticks", LIMITS_FILE);
            return WindupLimits.DEFAULT_MIN_TICKS;
        }
        JsonElement value = root.getAsJsonObject().get("minWindupTicks");
        if (value == null) {
            return WindupLimits.DEFAULT_MIN_TICKS;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            LOGGER.warn("Ignoring minWindupTicks {}: not a number", value);
            return WindupLimits.DEFAULT_MIN_TICKS;
        }
        double ticks = value.getAsDouble();
        // 写成取反比较，这样 NaN 也会被拒绝。
        if (!(ticks >= 0.0D) || Double.isInfinite(ticks)) {
            LOGGER.warn("Ignoring minWindupTicks {}: must be a non-negative number of ticks", ticks);
            return WindupLimits.DEFAULT_MIN_TICKS;
        }
        return (int) Math.round(ticks);
    }

    /** 一份按 mtime/大小节流热重载的 JSON 配置文件；解析与生效方式由各自的子类实现。 */
    private abstract static class WatchedConfig {
        private final Path path;
        private final String defaultJson;
        private boolean seeded;
        private boolean missing;
        private FileTime loadedTime;
        private long loadedSize = -1L;

        private WatchedConfig(Path path, String defaultJson) {
            this.path = path;
            this.defaultJson = defaultJson;
        }

        /** {@code json} 为 null 表示文件已被删除，此时要退回该配置的默认值。 */
        abstract void apply(String json);

        private void reload() {
            try {
                if (!Files.exists(path)) {
                    if (!seeded) {
                        // 首次运行：写一份默认文件，然后按正常流程读取它。
                        Files.createDirectories(path.getParent());
                        Files.write(path, defaultJson.getBytes(StandardCharsets.UTF_8));
                        seeded = true;
                        LOGGER.info("Wrote default config to {}", path);
                    } else if (!missing) {
                        // 文件被删除：退回默认值，并且不重新生成，否则用户删不掉它。
                        missing = true;
                        loadedTime = null;
                        loadedSize = -1L;
                        apply(null);
                        LOGGER.info("Config {} is gone; using defaults", path);
                        return;
                    } else {
                        return;
                    }
                } else {
                    missing = false;
                }

                FileTime time = Files.getLastModifiedTime(path);
                long size = Files.size(path);
                if (time.equals(loadedTime) && size == loadedSize) {
                    return;
                }

                // 先记下文件状态再解析：同一份坏文件只警告一次，不会每两秒重新解析刷日志。
                loadedTime = time;
                loadedSize = size;
                try {
                    apply(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
                    LOGGER.info("Loaded config from {}", path);
                } catch (IOException | RuntimeException e) {
                    // 读坏一次不该把已经生效的值丢掉，也不该让游戏崩掉。
                    LOGGER.warn("Could not read config {}; keeping the previous values: {}", path, e.toString());
                }
            } catch (IOException e) {
                LOGGER.warn("Could not check config {}: {}", path, e.toString());
            }
        }
    }
}
