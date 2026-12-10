package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.WindupMultipliers;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

/**
 * 攻击前摇属性 {@code strikeafterswing:attack_windup}：单位 tick，默认
 * {@link WindupMultipliers#VANILLA_BASE_TICKS}（等于原版基数；26.1.2 的基数取自手持物品的
 * {@code SwingAnimation#duration()}，默认同样是 6），用它替代原版
 * {@code LivingEntity#getCurrentSwingDuration} 里的那个基数。
 *
 * <p>属性由 {@code mixin/BuiltInRegistriesMixin} 注入 {@code BuiltInRegistries#freeze} 的开头时静态注册：
 * {@code preLaunch} 入口点太早（{@code BuiltInRegistries} 的静态初始化本身就要求 bootstrap 跑过，会抛
 * {@code Not bootstrapped}），{@code main} 入口点太晚（内置注册表已冻结，会抛
 * {@code Registry is already frozen}），两者都实测过。
 * 每个 mob 的默认属性表由 {@code MobAttributeMixin} 在 {@code Mob#createMobAttributes} 里补上；
 * 客户端要按同一个值播挥击动画，所以属性是 syncable 的。玩家与盔甲架不走 {@code createMobAttributes}，
 * 不会拿到这个属性（本模组也不接管玩家挥击）。
 */
public final class WindupAttribute {
    /** 注册名；命令里写全 id：{@code /attribute <目标> strikeafterswing:attack_windup base set 20}。 */
    public static final String NAME = "attack_windup";
    /** 模组 id；属性注册名与 descriptionId 都从这里来。 */
    public static final String MODID = "strikeafterswing";
    private static final double DEFAULT_TICKS = WindupMultipliers.VANILLA_BASE_TICKS;
    /** 26.1.2 里 {@code ResourceLocation} 已改名为 {@code Identifier}，注册 id 用 {@code fromNamespaceAndPath} 造。 */
    private static final ResourceKey<Attribute> KEY = ResourceKey.create(Registries.ATTRIBUTE,
            Identifier.fromNamespaceAndPath(MODID, NAME));
    /** 26.1.2 的 {@code AttributeSupplier.Builder#add} 与 {@code LivingEntity#getAttribute} 只接受 {@code Holder}。 */
    private static final Holder.Reference<Attribute> ATTACK_WINDUP = Registry.registerForHolder(
            BuiltInRegistries.ATTRIBUTE, KEY,
            new RangedAttribute("attribute.name." + MODID + "." + NAME,
                    DEFAULT_TICKS, 0.0D, 1024.0D).setSyncable(true));

    private WindupAttribute() {
    }

    /** {@code BuiltInRegistriesMixin} 调用它，触发本类的静态初始化即完成注册；注册必须发生在内置注册表被冻结之前。 */
    public static void bootstrap() {
    }

    /** 该生物现在的前摇基数（tick）；没有这个属性就退回原版基数。 */
    public static double windupTicks(LivingEntity entity) {
        // 必须用 getAttribute 判空：实体没有该属性时 getAttributeValue 会抛 IllegalArgumentException。
        AttributeInstance instance = entity.getAttribute(ATTACK_WINDUP);
        return instance == null ? DEFAULT_TICKS : instance.getValue();
    }

    /** 把属性补进 mob 的默认属性表；由 {@code MobAttributeMixin} 在 {@code Mob#createMobAttributes} 返回时调用。 */
    public static void addDefault(AttributeSupplier.Builder builder) {
        if (!BuiltInRegistries.ATTRIBUTE.containsKey(KEY)) {
            // 属性还没注册就跳过：把未注册的属性塞进实体属性表会污染客户端同步，宁可不加（那时按原版基数走）。
            return;
        }
        builder.add(ATTACK_WINDUP, DEFAULT_TICKS);
    }
}
