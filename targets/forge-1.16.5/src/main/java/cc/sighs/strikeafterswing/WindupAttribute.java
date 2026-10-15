package cc.sighs.strikeafterswing;

import cc.sighs.strikeafterswing.common.WindupMultipliers;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifierMap;
import net.minecraft.entity.ai.attributes.ModifiableAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 攻击前摇属性 {@code strikeafterswing:attack_windup}：单位 tick，默认
 * {@link WindupMultipliers#VANILLA_BASE_TICKS}（等于原版写死的基数），用它替代原版
 * {@code LivingEntity#getCurrentSwingDuration} 里的那个固定值。
 *
 * <p>属性由入口的 {@link #register(IEventBus)} 注册，每个 mob 的默认属性表由 {@code MobAttributeMixin}
 * 在 {@code MobEntity#createMobAttributes} 里补上；客户端要按同一个值播挥击动画，所以属性是 syncable 的。
 * 玩家与盔甲架不走 {@code createMobAttributes}，不会拿到这个属性（本模组也不接管玩家挥击）。
 */
public final class WindupAttribute {
    /** 注册名；命令里写全 id：{@code /attribute <目标> strikeafterswing:attack_windup base set 20}。 */
    public static final String NAME = "attack_windup";
    private static final double DEFAULT_TICKS = WindupMultipliers.VANILLA_BASE_TICKS;
    private static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.ATTRIBUTES, StrikeAfterSwingForge.MODID);
    private static final RegistryObject<Attribute> ATTACK_WINDUP = ATTRIBUTES.register(NAME,
            () -> new RangedAttribute("attribute.name." + StrikeAfterSwingForge.MODID + "." + NAME,
                    DEFAULT_TICKS, 0.0D, 1024.0D).setSyncable(true));

    private WindupAttribute() {
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }

    /** 该生物现在的前摇基数（tick）；没有这个属性就退回原版基数。 */
    public static double windupTicks(LivingEntity entity) {
        // 必须用 getAttribute 判空：实体没有该属性时 getAttributeValue 会抛 IllegalArgumentException。
        ModifiableAttributeInstance instance = entity.getAttribute(ATTACK_WINDUP.get());
        return instance == null ? DEFAULT_TICKS : instance.getValue();
    }

    /** 把属性补进 mob 的默认属性表；由 {@code MobAttributeMixin} 在 {@code MobEntity#createMobAttributes} 返回时调用。 */
    public static void addDefault(AttributeModifierMap.MutableAttribute builder) {
        if (!ForgeRegistries.ATTRIBUTES.containsKey(ATTACK_WINDUP.getId())) {
            // 属性还没注册就跳过：把未注册的属性塞进实体属性表会污染客户端同步，宁可不加（那时按原版基数走）。
            return;
        }
        builder.add(ATTACK_WINDUP.get(), DEFAULT_TICKS);
    }
}
