package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.WindupMultipliers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 攻击前摇属性 {@code strikeafterswing:attack_windup}：单位 tick，默认
 * {@link WindupMultipliers#VANILLA_BASE_TICKS}（等于原版写死的基数），用它替代原版
 * {@code LivingEntity#getCurrentSwingDuration} 里的那个固定值。
 *
 * <p>属性由入口的 {@link #register(IEventBus)} 注册，每个 mob 的默认属性表由 {@code MobAttributeMixin}
 * 在 {@code Mob#createMobAttributes} 里补上；客户端要按同一个值播挥击动画，所以属性是 syncable 的。
 * 玩家与盔甲架不走 {@code createMobAttributes}，不会拿到这个属性（本模组也不接管玩家挥击）。
 */
public final class WindupAttribute {
    /** 注册名；命令里写全 id：{@code /attribute <目标> strikeafterswing:attack_windup base set 20}。 */
    public static final String NAME = "attack_windup";
    private static final double DEFAULT_TICKS = WindupMultipliers.VANILLA_BASE_TICKS;
    private static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, StrikeAfterSwingNeoForge.MODID);
    /** {@code DeferredHolder} 本身就是 {@code Holder}，可以直接交给 getAttribute 与 Builder#add。 */
    private static final DeferredHolder<Attribute, Attribute> ATTACK_WINDUP = ATTRIBUTES.register(NAME,
            () -> new RangedAttribute("attribute.name." + StrikeAfterSwingNeoForge.MODID + "." + NAME,
                    DEFAULT_TICKS, 0.0D, 1024.0D).setSyncable(true));

    private WindupAttribute() {
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }

    /** 该生物现在的前摇基数（tick）；没有这个属性就退回原版基数。 */
    public static double windupTicks(LivingEntity entity) {
        // 必须用 getAttribute 判空：实体没有该属性时 getAttributeValue 会抛 IllegalArgumentException。
        AttributeInstance instance = entity.getAttribute(ATTACK_WINDUP);
        return instance == null ? DEFAULT_TICKS : instance.getValue();
    }

    /** 把属性补进 mob 的默认属性表；由 {@code MobAttributeMixin} 在 {@code Mob#createMobAttributes} 返回时调用。 */
    public static void addDefault(AttributeSupplier.Builder builder) {
        if (!BuiltInRegistries.ATTRIBUTE.containsKey(ATTACK_WINDUP.getKey())) {
            // 属性还没注册就跳过：把未注册的属性塞进实体属性表会污染客户端同步，宁可不加（那时按原版基数走）。
            return;
        }
        builder.add(ATTACK_WINDUP, DEFAULT_TICKS);
    }
}
