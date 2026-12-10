# StrikeAfterSwing 开发与迁移规范

本仓库使用 SighsTemple 的 `common + targets/<loader>-<minecraft-version>` 结构维护多个 Minecraft 加载器和版本。任何开发者或自动化代理在修改前都必须遵守本文件；更完整的协作、评审和 CI 规则见 [docs/MAINTENANCE_WORKFLOW.md](docs/MAINTENANCE_WORKFLOW.md)。

## 架构边界

```text
common/                         无确证版本差异的共享源码树与共享资源
targets/<loader>-<mc-version>/  一个独立的加载器 + Minecraft 版本工程
gradle/target-conventions/      所有 target 共用的构建约定与发布/热调试脚本
idea-workspace/                 IDEA 全版本工作区
```

- `common` 放所有没有确证版本差异的代码，包括引用 Minecraft 与 loader 类型的那部分；依赖平台类型不是拆分理由，Java 版本也不是。本模组当前的 `common` 仍是纯 Java 8 逻辑，可以继续这样，但不再是硬性限制。
- `targets/*` 只放该 target 的入口、注册、事件、Minecraft API、Mixin、网络、渲染和 metadata。
- 每个 target 通过 source-set sharing 直接编译 `../../common/src/main/java` 原文件（`shared.gradle` 的 `commonJava`），target 的 `settings.gradle` 不再 `include 'common'`，也不使用 `project(':common')` 或 common jar。
- 所有 target 在加载插件后应用 `gradle/target-conventions/shared.gradle`；发布和 AutoJS 热调试分别由同一目录的 `publish.gradle`、`hot-debug.gradle` 管理。
- 版本差异的登记点是各 target 的 `commonJava { exclude '<路径>' }` 块，只过滤 common 来源的文件，不影响 target 自己的源码。只有经阅读实际源码/API 确证存在差异时才拆分。
- 一个发布 jar 只对应一个 loader 与一个 Minecraft 版本，禁止 universal jar。
- `forge-1.16.5` 是唯一例外：`ci.enabled=false`，保留 ForgeGradle 4.1 + Gradle 6.9.4 与旧 MixinGradle 链，只应用 `shared.gradle`，不应用 `hot-debug.gradle` 和 `publish.gradle`。


## 文件与配置约定

| 内容 | 位置 | 规则 |
| --- | --- | --- |
| 共享 Java 代码 | `common/src/main/java/` | 放所有没有确证版本差异的代码，可直接引用 Minecraft 与 loader 类型；本模组当前仍保持纯 Java 8。以源码并入每个 target 编译。 |
| 共享资源 | `common/src/main/resources/` | 会自动合并到所有 target 的最终 jar。 |
| 目标专属资源 | `targets/<name>/src/main/resources/` | 仅放该版本/loader 专属资源。 |
| Loader metadata | target 的 `src/main/resources/` | 保留在 target；Fabric、Forge、NeoForge 格式不可共用。 |
| 版本/loader 参数 | `targets/<name>/gradle.properties` | 不放在仓库根 `gradle.properties`。 |
| 共享模组信息 | 根 `gradle.properties` | 仅 `mod_*` 和 Gradle 运行参数。 |
| 本地 jar 依赖 | `targets/<name>/libs/` | 自动作为 `implementation` 依赖读取；不需要逐条声明。 |
| Target 构建约定 | `gradle/target-conventions/shared.gradle` | 所有 target 共用；只放构建约定，target 不复制。 |
| 发布配置 | `gradle/target-conventions/publish.gradle` | 每个 target 自己应用；发布该 loader/版本的 jar。 |
| AutoJS 热调试 | `gradle/target-conventions/hot-debug.gradle` | 每个 target 自己应用；调试依赖只进入开发运行配置。 |
| IDEA 工作区 | `idea-workspace/gradle.properties` | `workspace_main_target` 选择唯一完整导入的主 target。 |
| CI 描述符 | `targets/<name>/ci.properties` | 每个 target 必需；决定 CI 是否构建与使用哪个 JDK。 |
| 运行时配置 | 游戏目录的 `config/strikeafterswing/windup.json`、`config/strikeafterswing/blacklist.json`、`config/strikeafterswing/limits.json` | 由各 target 的 `WindupConfig` 读写；路径、文件名与 JSON 结构在 9 个 target 中必须一致，不入库。 |
| 运行时属性 | 实体属性 `strikeafterswing:attack_windup` | 由各 target 的 `WindupAttribute` 用加载器的注册 API 注册，**不是**配置文件；名字、默认值（6.0 tick）与语义在 9 个 target 中必须一致。 |

`libs/` 中的普通 jar 不会自动带来传递依赖；依赖的其他 jar 也必须放入同一个 `libs/`，或改用正常的 Maven 依赖声明。不要把 `*-sources.jar`、`*-javadoc.jar` 或构建产物误放入此目录。

共享资源与 target 资源若有同路径文件，必须明确选择唯一归属；不要依赖覆盖顺序。加载器 metadata、Mixin 配置、access widener/access transformer 和版本专属语言文件一律归 target。

`common` 的 Java 源码由 `shared.gradle` 的 `commonJava` SourceDirectorySet 直接接入每个 target 的 main 源码集，产物和 dev 运行期看到的是同一份 class。不要改回复制到 `build/` 目录、`sourceSets.main.output.dir(...)`、`implementation project(':common')` 或 target settings 里的 `include 'common'`：这些写法会产生重复源码根、IDE 跳转到 build 副本，或让 dev 运行期看不到共享 class。共享源码修改不需要同步任务；修改 `commonJava` 排除规则或构建配置后需重新加载 Gradle。

## Target 实现规范

9 个 target 的实现逐行等价，只有类型名和平台调用签名不同。新增或修改 target 时必须保持一致：

- `cc.sighs.strikeafterswing.<Loader>AttackHandler`：静态 `PendingAttackManager<Mob, Entity>` + 匿名 `AttackBridge`，只暴露 `delayAttack` 与 `tick`；不要版本后缀，不要 `Legacy` 前缀。`AttackBridge#horizontalDistanceSq` 在入队时记录攻击者与目标的水平距离平方；`AttackBridge#isTargetInReach` 先用该版本 AI 自己的原版近战范围判定，并且**只看水平方向**：1.21+（`fabric-1.21.1`、`neoforge-1.21.1`）先用 `Mob#isWithinMeleeAttackRange`，失败时用 `MobAccessor` 取原版算好的攻击盒（`getAttackBoundingBox`）沿 Y 平移到目标脚下再判一次；26.1.2（`fabric-26.1`、`neoforge-26.1`）同样处理，只是攻击盒的外扩量要先照 `Mob#isWithinMeleeAttackRange` 的取法从 `ATTACK_RANGE` 组件或 `MobAccessor` 的 `DEFAULT_ATTACK_REACH` 得到；1.20.1 及更早用 `MeleeAttackGoal#getAttackReachSqr` 的公式 `(bbWidth * 2)^2 + target.getBbWidth()` 比**水平**平方距离。**原版范围只是下限，不能单独作为判据**：Better Combat、百年战争这类模组会把 AI 的攻击距离扩到 2.5–4.5 格，士兵也停在那里攻击；原版判定失败后必须再接受 `AttackReach.withinCommittedReach(currentDistanceSq, committedDistanceSq)`（入队距离 + 0.5 格容差），否则 AI 已经确认过的命中会被整条丢掉。各 target 负责取坐标（`horizontalDistanceSq`）与版本范围判定；`common` 的 `AttackReach` 只放不依赖平台 API 的平方距离与容差数学；也**不要**省掉这一步：`Mob#doHurtTarget` 自身不做任何距离检查，少了它就会出现"目标撤出攻击范围仍然挨打"的隔空命中。**垂直方向必须放过**：原版近战盒（`Mob#getAttackBoundingBox` 里的 `inflate(..., 0.0, ...)`）垂直零容差，而这次复检发生在整个挥击时长之后，目标被击飞、被抬起或跳起来就会让一次已经入队的命中整条作废（`vertical` 场景盯的就是这个）。
- `mixin/MobAttackMixin`：`@Mixin(Mob.class)` + `@Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)`，方法体只做「命中黑名单则直接返回（不读时长、不入队，按原版立即结算）→ 读挥击时长 → `delayAttack` → 已推迟则 `cir.setReturnValue(false)`」。**必须是 `false`，不要改成 `true`**：原版覆写类（`Husk`、`Zombie`、`CaveSpider`、`WitherSkeleton`、`Warden`、`Ravager`、`Panda`、`PolarBear`、`Hoglin`）用 `super.doHurtTarget(...)` 的返回值门控附加效果，伪造 `true` 会让饥饿/中毒/点燃在延迟命中之前就生效，并在延迟命中时再触发一次；返回 `false` 时这些效果由延迟命中那次调用正常触发，只发生一次。调用方（`MeleeAttackGoal`、`MeleeAttack` 行为等）都忽略该返回值。
- `mixin/MinecraftServerTickMixin`：只注入一个点，`@Inject(method = "tickServer", at = @At("TAIL"))`。
- `mixin/LivingEntityAccessor`：用 `@Invoker("getCurrentSwingDuration")` 访问器，不要反射。
- `mixin/MobAccessor`：只有 1.21+ 的四个 target 需要，用 `@Invoker` 读 protected 的 `getAttackBoundingBox`（26.1.2 还要一个 `@Accessor` 读私有的 `DEFAULT_ATTACK_REACH`），让范围复检复用原版自己算出的攻击盒，而不是在 target 里抄一份会漂移的常量。不要反射。
- `mixin/SwingDurationMixin`：模组里**唯一**合成挥击时长的地方，`@Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)`，对非 `Mob`（即玩家等）直接返回原值，其余调用 `WindupConfig.scaleSwingDuration`（内部 = 属性基数 + 原版附加量，再乘配置倍率）。原版用这个返回值同时驱动挥击动画（`updateSwingTime`）和挥击节奏，所以动画与延迟命中必然同步；`MobAttackMixin` 读到的也就是这个合成值，**不要在那里再算第二次**。黑名单生物在 `scaleSwingDuration` 里直接返回原值（属性与倍率都不参与），动画同样保持原版。
- `WindupConfig`：每个 target 一份，负责定位该加载器的配置目录（Forge/NeoForge 用 `FMLPaths.CONFIGDIR`，Fabric 用 `FabricLoader#getConfigDir`）、按需写入默认文件、解析 `strikeafterswing/windup.json`（实体 id → 前摇倍率）、`strikeafterswing/blacklist.json`（不接管的实体 id 数组）与 `strikeafterswing/limits.json`（`minWindupTicks`：最终挥击时长的下限，0 = 不设），并把实体类型转成字符串 id 后交给 `common` 的 `WindupMultipliers`、`WindupBlacklist` 和 `WindupLimits`。三份文件用同一个内部类按 mtime/大小节流热重载（查询路径只读一个 volatile 时间戳，检查间隔 2 秒；删除文件退回默认且不重建，解析失败保留上一次的值），因此查询路径必须保持无锁、无 IO。倍率与黑名单语义、默认值和时长合成只在 `common`（`WindupMultipliers.resolve(entityId, attributeTicks, vanillaTicks)`，其中 `vanillaTicks` 是原版 `getCurrentSwingDuration` 的返回值，用来取出原版在基数之上的加减；乘完倍率后再过 `WindupLimits.minTicks()` 这个下界，默认 0 表示不设下限）；target 里不要重复这些逻辑，也不要用平台 config API（ForgeConfigSpec/ModConfigSpec/ClothConfig）另开一套配置格式。黑名单**优先于**属性与倍率（同一个 id 同时出现在两份配置里时按黑名单处理），它的默认文件必须是空数组 `[]`：写成带示例条目的数组会让升级后的首次运行静默排除掉那类生物。`limits.json` 的默认文件同样必须是 `{"minWindupTicks": 0}`（不设下限），否则升级后的首次运行会悄悄拉长所有生物的挥击。下限作用在**最终时长**上（乘完倍率之后），是下界而不是覆盖：长挥击不受影响。1.16.5 自带的 Gson 没有静态的 `JsonParser.parseString`，那两个 target 用 `new JsonParser().parse(...)`。
- `WindupAttribute`：每个 target 一份，注册实体属性 `strikeafterswing:attack_windup`（`RangedAttribute(descriptionId, WindupMultipliers.VANILLA_BASE_TICKS, 0.0, 1024.0).setSyncable(true)`，descriptionId 是 `attribute.name.strikeafterswing.attack_windup`，语言文件在 `common/src/main/resources/assets/strikeafterswing/lang/`）。注册方式按加载器：Forge 1.16.5/1.18.2/1.19.2/1.20.1 用 `DeferredRegister.create(ForgeRegistries.ATTRIBUTES, MODID)` + `RegistryObject`（1.16.5 的在 `net.minecraftforge.fml`，其余在 `net.minecraftforge.registries`），入口 `@Mod` 构造里把 `FMLJavaModLoadingContext.get().getModEventBus()` 传进来；NeoForge 用 `DeferredRegister.create(Registries.ATTRIBUTE, MODID)` + `DeferredHolder`（本身就是 `Holder<Attribute>`），入口构造注入 `IEventBus`；Fabric 没有属性注册事件，直接在 `WindupAttribute` 的静态初始化里 `Registry.register`/`registerForHolder`（1.20.1 是裸 `Attribute`，1.21.1/26.1.2 必须用 `registerForHolder` 拿 `Holder.Reference<Attribute>`，因为这两版的 `AttributeSupplier.Builder#add` 与 `LivingEntity#getAttribute` 只收 `Holder`；26.1.2 的 id 类是 `Identifier`），注册时机由该 target 的 `mixin/BuiltInRegistriesMixin` 注入 `BuiltInRegistries#freeze` 的开头驱动（它只调 `WindupAttribute.bootstrap()` 触发类加载，别删）；Fabric **没有**可用的入口点：`PreLaunchEntrypoint` 太早（`BuiltInRegistries` 的静态初始化本身就要求 bootstrap 已经跑过，抛 `Not bootstrapped`），`ModInitializer`/`main` 太晚（那时内置注册表已冻结，抛 `Registry is already frozen`），两者都实测过，所以 `fabric.mod.json` 里不要再声明 `entrypoints`。`windupTicks(entity)` 必须用 `getAttribute(...)` 判空（**不要**用 `getAttributeValue(...)`：实体没有该属性时它会抛 `IllegalArgumentException`），缺省返回 `WindupMultipliers.VANILLA_BASE_TICKS`。属性必须 `setSyncable(true)`：客户端要用同一个值播挥击动画，否则客户端按自己的默认值播、动作与命中时机对不上。玩家与盔甲架不走 `Mob#createMobAttributes`，所以拿不到这个属性（本模组也不接管玩家挥击），这是设计而不是缺陷。
- `mixin/MobAttributeMixin`：`@Inject(method = "createMobAttributes", at = @At("RETURN"))`，把属性以默认值补进 mob 的默认属性表（1.16.5 的目标类是 `MobEntity`、返回 `AttributeModifierMap$MutableAttribute`，其余是 `Mob` + `AttributeSupplier$Builder`）。`DefaultAttributes` 里每个 mob 的 `create*Attributes()` 最终都链到它，而 builder 一旦 `build()` 就冻结、之后再 `add` 会抛异常，所以这是唯一的注入点。`addDefault` 必须先用注册表查一次"(属性) 已注册"（Forge 用 `ForgeRegistries.ATTRIBUTES.containsKey(ATTACK_WINDUP.getId())`，NeoForge 用 `BuiltInRegistries.ATTRIBUTE.containsKey(ATTACK_WINDUP.getKey())`，Fabric 用 `BuiltInRegistries.ATTRIBUTE.containsKey(ID/KEY)`）：某些引导顺序下属性可能还没注册，那时宁可跳过（该生物按原版基数走）也不能把未注册的属性塞进实体属性表，否则会污染属性同步。
- 禁止 `remap = false`、`@Pseudo`、`@Coerce`、`require = 0`、SRG/混淆名（`func_*`、`field_*`、`method_*`）、反射和重复的 tick 注入点。注入点写运行时真实名称，跨命名空间映射交给 refmap。
- Mixin 配置：`required: true`、`injectors.defaultRequire: 1`、`compatibilityLevel` 与该 target 的 JDK 一致；写 `"refmap": "<mod_id>.<loader><version>.refmap.json"` 时必须与 `build.gradle` 中的 refmap 声明一致。**需要 refmap 的平台**：Forge 全部（1.16.5/1.18.2/1.19.2/1.20.1，运行期是 SRG）以及 Fabric 1.20.x/1.21.x（运行期是 intermediary）。**不需要 refmap**：NeoForge 1.20.5 及以后（`neoforge-1.21.1`、`neoforge-26.1`）与 Fabric 26.x（`fabric-26.1`，运行期即官方名）。
- 只有平台 API 真的不同（如 26.1.2 的 `doHurtTarget(ServerLevel, Entity)`、挥击基数取自手持物品的 `SwingAnimation`、`Identifier` 取代 `ResourceLocation`，1.16.5 的 `removed` 字段与 `ModifiableAttributeInstance`）才允许出现差异，且差异只写在对应 target 里，不得引入运行时版本判断。

## 日常开发

1. 先判断改动是 `common`、单个 target、多个 target，还是构建/发布配置。
2. 单 target 改动只修改对应 `targets/<name>/`；不因方便而改动其他版本。
3. 修改 `common` 前先定义不含 Minecraft 类型的语义与接口，再为所有受影响 target 实现桥接。
4. 改动资源、metadata、Mixin、注册、事件、网络或渲染时，除构建外必须做相应的运行验证。
5. 不提交 token、账号、密码、私有仓库凭据、IDE 运行缓存或 `build/` 输出。

### 构建命令

每个 target 是独立 Gradle 根工程，应在它自己的目录中构建：

```powershell
cd targets\forge-1.20.1
.\gradlew.bat clean build
```

| Target | Gradle JVM |
| --- | --- |
| `forge-1.16.5` | JDK 8 |
| `forge-1.18.2` | JDK 21 |
| `forge-1.19.2` | JDK 21 |
| `forge-1.20.1` | JDK 21 |
| `fabric-1.20.1` | JDK 17 |
| `fabric-1.21.1` | JDK 21 |
| `neoforge-1.21.1` | JDK 21 |
| `fabric-26.1` | JDK 25 |
| `neoforge-26.1` | JDK 25 |

根项目 `-Ptarget=<name>` / `-PallTargets=true` 自动扫描 `targets/*/ci.properties`，不维护固定版本列表。`-PallTargets=true` 只选择 `ci.java` 不高于当前 Gradle JVM 的已启用 target，并打印因 JDK 要求被跳过的目标；它不能替代各 target 用自己 JDK 的独立构建。`-Ptarget` 与 `-PallTargets=true` 不可同时使用。

`forge-1.16.5` 的 `ci.properties` 是 `ci.enabled=false`：ForgeGradle 4.1 依赖 `net.minecraft:mappings_official:1.16.5`，该工件已从 Forge 的 maven 下架，冷缓存（CI）构建必然在 `createMcpToSrg` 失败；MCP snapshot 通道的映射虽仍可下载，但会触发 FG 4.1 自身 `MinecraftUserRepo.findSrgToMcp` 写目录失败。这属于上游问题，**不要**为了绕过而改回反射、SRG 名或 `remap = false`。本机存在既有 ForgeGradle MCP 缓存时该 target 仍能正常构建；等上游修复后再把 `ci.enabled` 打开。

### AutoJS 热调试

- 除 `forge-1.16.5` 外，每个 target 在加载器配置完成后应用 `gradle/target-conventions/hot-debug.gradle`。AutoJS 来自 Sighs Maven，Rhino 必需，有对应发布物时加载 KubeJS；坐标只放 target 的 `debug_*` 属性，不维护中央版本名单。
- `debug_autojs_version` 与 `debug_rhino` 必须写在该 target 的 `gradle.properties`；`debug_kubejs`、`debug_support_mods`、`debug_libraries` 按加载器和版本可选。Fabric 26.1 与 NeoForge 26.1 当前是 Rhino/KubeJS 的 26.1 发布物，不要伪造 26.1.2 后缀的坐标。
- 调试依赖只进入开发游戏运行配置，不得写成 common 的编译依赖、嵌入最终 jar、写入玩家端必需 metadata 或发布依赖。
- 启动前执行 `.\gradlew.bat verifyHotDebug`，再用该 target 的 `runClient` / `runServer` 启动。默认探活 `http://127.0.0.1:25585/health`，MCP 地址为 `/mcp`；多实例用 `AUTOJS_PORT` 分配不同端口。
- 游戏运行时调试与行为验证必须通过 AutoJS MCP 的热执行/热调试完成：先 `status` 确认可用 side 与引擎，再用 `eval_js` 注入短脚本、触发行为、回读真实状态并形成可重复断言。禁止只凭构建成功、源码推测或临时日志宣称运行行为正确。
- 每次热执行检查 `isError`、`ok` 与 `diagnostics`，成功后还须回读状态。改变权威世界数据使用 server side；界面、输入和后台调试使用 client side，可执行 `AutoJS.background(true)`，结束后恢复。
- 修改脚本用 `reload_scripts`；KubeJS 模式配合 `kubejs_log` 检查错误，Rhino 模式重建作用域后重新注入脚本。Java、Mixin 和启动期注册内容不支持靠脚本重载替换，仍需构建重启后用 AutoJS 验证。
- 端点默认有任意代码执行能力，只允许本机调试；不得暴露公网或用于玩家生产环境。共享环境配置认证 token，不提交凭据，不改动无关世界和文件。

### 发布

每个 target 自己应用 `gradle/target-conventions/publish.gradle`，在自己的目录发布该 loader/版本的 jar。脚本从 target 的 `gradle.properties` 读取唯一的 `<loader>_*_minecraft_version` 键，artifactId 为 `<mod_name>-<target 目录名>`；包含 `SNAPSHOT` 的版本发往 `maven-snapshots`，其余发往 `maven-releases`。

```powershell
cd targets\forge-1.20.1
.\gradlew.bat clean build
.\gradlew.bat publishMods      # CurseForge + Modrinth
.\gradlew.bat publish          # Sighs Maven 仓库
```

根 `gradle.properties` 中配置非敏感项目 ID；token 与 Maven 凭据只通过环境变量提供：

```powershell
$env:CURSEFORGE_TOKEN = '...'
$env:MODRINTH_TOKEN = '...'
$env:SIGHS_PUBLISH_USER = '...'
$env:SIGHS_PUBLISH_PASSWORD = '...'
$env:PUBLISH_CHANGELOG = '...'   # 可选
```

发布前必须确认要发布的 jar 是用正确 JDK、通过 `clean build` 产出的，并检查 jar 内的 metadata、共享 class、共享资源和版本范围。`targets/forge-1.16.5` 保留旧构建链且未应用 `publish.gradle`，因此不参与逐 target 发布。细节见 [docs/PUBLISHING.md](docs/PUBLISHING.md)。

## 将既有项目迁入本框架

迁移应以“先可构建、再抽取共享代码、最后验证行为”为顺序，禁止先删除旧工程再尝试恢复。

1. **盘点原项目**：记录 Minecraft 版本、loader、JDK、Gradle、mappings、入口、Mixin、资源、数据生成、依赖与运行配置。
2. **建立 target**：为每个 `(loader, Minecraft 版本)` 建立 `targets/<loader>-<mc-version>/` 独立工程，包含 wrapper、`settings.gradle`、本地 `gradle.properties`、`ci.properties`、`libs/`。加载自身插件后应用 `../../gradle/target-conventions/shared.gradle`；target settings 不再 `include 'common'`。
3. **复制专属层**：将入口、注册、事件、Mixin、渲染、网络、metadata 和版本专属资源放入对应 target；不要在一个 target 放多版本分支。
4. **抽取 common**：把没有确证版本差异的代码（包括引用 Minecraft 与 loader 类型的那部分）迁到 `common`；只有经源码确证存在版本差异的部分才留在 target，并在该 target 的 `commonJava` 里 `exclude` 对应路径。本模组当前的 `common` 仍保持纯 Java 8，可以继续这样。
5. **迁移资源**：所有 target 共用的 assets/data/lang 放到 `common/src/main/resources/`；将 Fabric/Forge/NeoForge metadata 与版本专属 Mixin 配置保留在 target。
6. **迁移依赖**：可从公开仓库解析的依赖写入对应 target 的 `build.gradle`；仅本地提供的 jar 放入该 target 的 `libs/`。`common` 只用 `common/build.gradle` 的一份固定 Forge 1.20.1 类路径独立编译，某个 target 专属的加载器依赖仍写在对应 target。
7. **迁移配置**：模组名称、ID、许可证、作者、描述等共享值放根 `gradle.properties`；Minecraft、loader、mappings、版本范围和 JDK 相关值放 target 本地属性。
8. **逐 target 验证**：使用要求的 JDK 运行 `clean build`，检查 jar 内容，并做最小 client 与 dedicated server 启动验证；涉及数据或资源时额外运行 data generation/reload 验证；启用热调试的 target 先运行 `verifyHotDebug`，再用 AutoJS 做运行期验证。
9. **记录差异**：不能立即统一的 API 或行为差异写入 `docs/version-differences/`，由 target 适配实现，并在该 target 的 `commonJava` 中 exclude common 对应文件；不能以 common 中的版本判断掩盖。
10. **清理旧结构**：只有所有迁入 target 均可构建且已验证后，才删除旧代码、旧资源与旧构建入口。

`legacy-build/` 保留为本仓库迁移前的构建脚本归档；它只供历史排查，不得作为日常构建入口。

## 提交前检查

- `common` 只放没有确证版本差异的代码；有确证差异的文件已在对应 target 的 `commonJava` 中 `exclude` 并为该 target 提供实现。
- 每个新增/修改的 target 使用正确 JDK 独立构建。
- 受影响 target 跑过行为测试（`.\scripts\behavior-test\behavior-test.ps1 -Target <name>`）：改动 `common` 的攻击语义、Mixin、加载器入口或 server tick 链路时必须 PASS；只有构建通过、行为测试未跑过时要在 PR 里说明原因。
- 启用热调试的 target 已运行 `verifyHotDebug`，并在 PR 中记录 target、引擎模式、AutoJS side、执行的脚本及返回断言。
- 新增 target 已包含 `ci.properties`、`gradlew.bat` 与 `libs/`，应用了 `shared.gradle`（以及 `hot-debug.gradle`、`publish.gradle`，`forge-1.16.5` 例外），并在 `.\scripts\discover-targets.ps1` 输出中出现。
- 最终 jar 含正确 metadata、目标专属资源与共享 class/resources。
- 本地 `libs/` 内容明确且没有误提交的旧 jar。
- 发布改动落在 `gradle/target-conventions/publish.gradle` 与 target 的应用声明中；没有把发布逻辑复制到各个 target。
- 发布相关改动不包含 token；项目 ID、版本类型、依赖关系和 changelog 已确认。
- README、AGENTS、版本差异文档和支持矩阵与实际 target 一致。
