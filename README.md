# StrikeAfterSwing

基于 SighsTemple 框架（`common + targets/<loader>-<minecraft-version>`）维护的多加载器、多版本 Minecraft 模组。

模组把落在攻击挥击动画期间的生物攻击延后到挥击结束后执行：`common` 持有延迟队列与队列语义，每个 target 提供自己的加载器入口、Mixin 与 `AttackBridge` 实现。

## 攻击前摇属性

前摇的基数是实体属性 `strikeafterswing:attack_windup`，单位 tick，默认 `6.0`（等于原版写死的那个基数），范围 `[0, 1024]`：

```
/attribute @e[type=minecraft:husk,limit=1] strikeafterswing:attack_windup base set 20
/attribute @e[type=minecraft:husk,limit=1] strikeafterswing:attack_windup modifier add sas:slow add_multiplied_total 0.5
```

- 属性**替代原版的固定基数**：原版 `LivingEntity#getCurrentSwingDuration` 里写死的那个 `6` 换成属性值；原版自己在基数之上的加减照旧保留——1.16.5–1.21.1 是急迫/挖掘疲劳，26.1.2 还有手持物品的挥击动画时长（默认 6，长矛更长）。
- 最终时长 = 四舍五入((属性值 + 原版在基数之上的加减) × `windup.json` 的倍率)：属性与配置文件是**独立乘算**关系。属性默认等于原版基数，所以不配属性时与本模组加入属性之前逐 tick 一致（挖掘疲劳 255 的尸壳仍然是 518 tick）。
- 原版用同一个返回值同时驱动挥击动画（`updateSwingTime`）和攻击节奏，所以改属性时**动画和命中时机一起变**，不会出现"手已经放下但伤害还没到"。
- 属性是 syncable 的：改属性会同步给客户端，多人游戏里客户端动画与服务端命中时机一致，不需要客户端另外配置。
- 属性挂在**所有 mob** 上（包括模组生物，只要它按常规用 `Mob#createMobAttributes` 搭默认属性表）；玩家与盔甲架拿不到它，玩家挥击仍由攻击冷却驱动、保持原版。自己从零拼属性表的模组生物身上没有这个属性，那时退回原版基数：`windup.json` 的倍率照常生效，但 `/attribute` 对它无效。
- `blacklist.json` 里的生物优先于属性：既不看属性也不看倍率，完全走原版。
- 属性只在代码里注册（各 target 用自己加载器的注册 API），没有对应的配置文件；`/attribute` 需要权限等级 2。

## 攻击前摇

被延后的攻击默认等一个原版挥击时长（`LivingEntity#getCurrentSwingDuration`）。`config/strikeafterswing/windup.json` 在上一节那个属性基数之上按实体类型再加一个倍率：

```json
{
  "minecraft:zombie": 1.5,
  "minecraft:husk": 0.5
}
```

- 键是实体类型 id（`minecraft:zombie`、`modid:custom_mob`），值是倍率。`1.0` 等于属性基数（默认即原版时长），小于 1 缩短前摇，大于 1 延长前摇。
- 倍率乘在「属性基数 + 原版附加量」上（属性与倍率**独立乘算**），结果就是 `getCurrentSwingDuration` 的返回值；原版用它同时驱动挥击动画（`updateSwingTime`）和攻击节奏，所以**动画和命中时机一起被缩放**，不会出现"手已经放下但伤害还没到"或反之。
- 实际时长 = 四舍五入((属性值 + 原版附加量) × 倍率)，下限 1 tick、上限 72000 tick。玩家不受影响，挥击保持原版。
- 结算前会复检一次，且只比水平位移：先按该版本的近战范围判定（1.21+ 用 `Mob#isWithinMeleeAttackRange`，更早版本用 `MeleeAttackGoal#getAttackReachSqr` 的距离公式）；超出原版范围后不会直接打空，而是允许目标相对**入队时**的水平距离移动最多 0.5 格——Better Combat、百年战争这类模组会让 AI 停在 2.5–4.5 格的武器攻击距离上，只按原版公式会把这类命中整条丢掉。目标明显跑远仍然打空，不会隔空命中。
- 挥击动画由客户端逐帧计算，所以客户端要有同样的配置才能看到缩放后的动作：单人游戏天然一致；多人游戏里若只在服务器调了倍率而客户端配置缺失，客户端会按原版时长播放动画（伤害时机仍按服务器缩放）。
- 文件不存在时首次加载会写入上面这份示例；没有列出的实体一律按 `1.0` 处理，所以空文件或缺失文件都等价于原版行为。
- 改完保存即生效，不需要重启：模组最多每 2 秒按文件的修改时间/大小检查一次。删除文件会退回原版时长且不再自动重建；重载时 JSON 坏掉则保留上一次生效的倍率并写日志警告。
- JSON 不是对象、某个值不是数字/为负/为 NaN 时，只有那条被忽略并写入日志警告，其余条目照常生效；整份文件解析失败时保留上一次生效的倍率并警告一次（首次加载就失败则等于全部 `1.0`）。

## 前摇下限

`config/strikeafterswing/limits.json` 可以把过短的挥击抬到一个下限，给玩家留出闪避/招架的反应时间：

```json
{
  "minWindupTicks": 12
}
```

- 单位 tick（20 tick = 1 秒），默认 `0` = 不设下限，所以不配置时行为与本模组之前完全一致；文件不存在时首次加载会写入这份 `0` 的默认内容。
- 下限作用在**最终时长**上（属性基数 × `windup.json` 倍率之后）：短于它的挥击被抬到它，本来就更长的挥击原样保留——它是下界而不是覆盖，所以挖掘疲劳、26.1.2 的长矛这类本来就慢的攻击不会被压短。
- 挥击动画与命中时机由同一个返回值驱动，所以**动画和命中时机一起被抬高**：反应窗口是真的变长了，而不只是伤害晚到。
- 与另外两份配置一样热重载（最多 2 秒）、删除文件退回默认且不重建；`minWindupTicks` 不是数字、为负或为 NaN 时忽略该值并写日志警告（退回 `0`），其它键不影响。
- 黑名单里的生物优先：它们完全走原版，不受下限影响；玩家挥击同样不受影响。
- 动画由客户端计算，所以多人游戏里客户端也要有同样的下限，否则客户端按自己的值播动画（伤害时机仍按服务器）。

## 生物黑名单

`config/strikeafterswing/blacklist.json` 里的生物完全不受本模组影响，一律走原版：

```json
[
  "minecraft:zombie",
  "modid:custom_mob"
]
```

- 是一个实体类型 id 的 JSON 数组，写法和 `windup.json` 的键一致（`minecraft:zombie`、`modid:custom_mob`）。
- 名单上的生物**既不延后攻击，也不缩放前摇**：命中时机和挥击动画都保持原版，`windup.json` 里给同一个实体写的倍率也一并失效——黑名单优先于倍率。
- 判定的是**攻击者**：列出的生物自己挥出的攻击不再被本模组接管；它作为挨打的一方的处理与原版一致，不受本模组影响，所以列进去也没有额外作用。
- 文件不存在时首次加载会写入空的 `[]`，所以不配就等于没有任何生物被排除，升级后行为不变。
- 与 `windup.json` 共用同一套热重载：最多每 2 秒按修改时间/大小检查一次，改完保存即生效；删除文件会清空名单且不再自动重建；重载时 JSON 坏掉则保留上一次生效的名单并写日志警告。
- JSON 不是数组时整份文件按空名单处理并写入日志警告；数组里某个元素不是字符串时只有那一条被忽略，其余条目照常生效。
- 客户端与服务端各读自己实例的那份配置；只影响生物攻击，玩家不受影响。

## IDEA

单版本开发直接打开 `targets/<loader>-<version>/`：IDEA 导入当前 target，并把 `../../common/src/main/java` 原目录作为该 target 的共享源码根，按当前 target 的 Minecraft / loader 类路径解析；不再导入独立 common 模块，也不索引 build 中的共享源码副本。从旧结构升级后执行一次 **Reload All Gradle Projects**。

全版本工作区打开 **`idea-workspace/`**，Gradle JVM 选 JDK 21，使用工作区自己的 wrapper。默认完整导入 `neoforge-1.21.1`；仓库根作为普通浏览内容根，可搜索和编辑 `docs/`、`scripts/`、`.github/`、公共 `gradle/` 与其他 target 文件。主版本在 `idea-workspace/gradle.properties` 的 `workspace_main_target` 配置，改动后重新加载 Gradle。

```powershell
cd idea-workspace
.\gradlew.bat workspaceInfo
.\gradlew.bat :main-neoforge-1.21.1:build
```

切换主版本后把任务路径中的 `main-neoforge-1.21.1` 换成 `main-<所选目录名>`；工作区共用同一套 Gradle/JVM，不会使用被包含 target 的 wrapper。

## Target

| Target | Gradle JVM | 构建命令 |
| --- | --- | --- |
| `forge-1.16.5` | JDK 8 | `targets\forge-1.16.5\.\gradlew.bat clean build` |
| `forge-1.18.2` | JDK 21 | `targets\forge-1.18.2\.\gradlew.bat clean build` |
| `forge-1.19.2` | JDK 21 | `targets\forge-1.19.2\.\gradlew.bat clean build` |
| `forge-1.20.1` | JDK 21 | `targets\forge-1.20.1\.\gradlew.bat clean build` |
| `fabric-1.20.1` | JDK 17 | `targets\fabric-1.20.1\.\gradlew.bat clean build` |
| `fabric-1.21.1` | JDK 21 | `targets\fabric-1.21.1\.\gradlew.bat clean build` |
| `neoforge-1.21.1` | JDK 21 | `targets\neoforge-1.21.1\.\gradlew.bat clean build` |
| `fabric-26.1` | JDK 25 | `targets\fabric-26.1\.\gradlew.bat clean build` |
| `neoforge-26.1` | JDK 25 | `targets\neoforge-26.1\.\gradlew.bat clean build` |

Forge 1.18.2/1.19.2/1.20.1 使用 NeoForge ModDevGradle 的 `legacyforge` 插件与 Gradle 8.14.4；Fabric 26.1 使用 Fabric Loom 1.18.2 与 Gradle 9.7.1；NeoForge 26.1 使用 Gradle 9.5.1；Forge 1.16.5 仍使用 ForgeGradle 4.1 与 Gradle 6.9.4。每个 target 都必须用自己 `ci.properties` 声明的 JDK 单独构建。

`forge-1.16.5` 目前 `ci.enabled=false`，不在 CI 矩阵中：ForgeGradle 4.1 需要 `net.minecraft:mappings_official:1.16.5`，该工件已从 Forge 的 maven 下架（zip 与 pom 均为 404），冷缓存构建会在 `createMcpToSrg` 失败。这属于上游问题；本机存在既有 ForgeGradle MCP 缓存时该 target 仍能正常构建。它保留旧构建链，因此不应用 `hot-debug.gradle` 与 `publish.gradle`。

根项目默认只同步 `common`。`-Ptarget` 和 `-PallTargets=true` 会扫描 `targets/` 的 `ci.properties`，不会维护固定版本列表：

```powershell
.\gradlew.bat '-Ptarget=forge-1.20.1' build
.\gradlew.bat '-Ptarget=fabric-1.20.1' build
.\gradlew.bat -PallTargets=true build
```

`-PallTargets=true` 只聚合 `ci.java` 不高于当前 Gradle JVM 的已启用 target，并打印因 JDK 要求被跳过的目标；它不能替代各 target 用自己 JDK 的独立构建。`forge-1.16.5`（JDK 8）、`fabric-26.1` 与 `neoforge-26.1`（JDK 25）通常需要在各自目录独立构建。

## 结构

- `common/`: 共享源码树，放所有没有确证版本差异的代码；它保留独立构建入口（`gradlew -p common build`），但不再作为 target 的子项目导入。
- `targets/*`: loader 和版本专属入口、metadata、资源及 API 适配；每个 target 自己构建可发布的 jar。
- `gradle/target-conventions/shared.gradle`: 所有 target 共用的属性加载、`common` 源码/资源接入、本地依赖与测试约定。
- `gradle/target-conventions/hot-debug.gradle`: AutoJS 热调试运行时依赖，仅进入开发运行配置。
- `gradle/target-conventions/publish.gradle`: 每个 target 自己的发布约定。
- `idea-workspace/`: IDEA 全版本工作区，默认完整导入主 target，其余目录只浏览。
- `scripts/`: CI 与本地的 target 发现、构建脚本，`init-project.ps1` 项目初始化，以及 `scripts/behavior-test/` 运行期行为测试。
- `legacy-build/`: 迁移前的混合构建脚本归档，只供历史排查。

## 共享资源

将所有加载器和版本共用的资源放在 `common/src/main/resources/`。构建任意 target 时，该目录会与 target 自己的 `src/main/resources/` 合并并写入最终 jar。

加载器 metadata 仍必须保留在 target 中：Fabric 使用 `fabric.mod.json`，Forge 使用 `META-INF/mods.toml`，NeoForge 使用 `META-INF/neoforge.mods.toml`。

## 本地依赖

每个 target 都会自动将自身 `libs/` 目录中的 `*.jar` 作为 `implementation` 依赖。将 jar 放入对应目录后不需要在 `build.gradle` 中逐条声明；`*-sources.jar` 和 `*-javadoc.jar` 会被忽略。

```text
targets/forge-1.16.5/libs/
targets/forge-1.18.2/libs/
targets/forge-1.19.2/libs/
targets/forge-1.20.1/libs/
targets/fabric-1.20.1/libs/
targets/fabric-1.21.1/libs/
targets/neoforge-1.21.1/libs/
targets/fabric-26.1/libs/
targets/neoforge-26.1/libs/
```

本地 jar 的传递依赖无法自动推导。若某个 jar 还依赖其他库，需要将这些库也放入同一个 `libs/` 目录，或按常规方式声明依赖。

## CI

`targets/<name>/ci.properties` 是 CI 的唯一真相来源，声明该 target 是否构建、使用哪个 JDK 和网络重试次数：

```properties
ci.enabled=true
ci.java=21
ci.attempts=3
```

`.github/workflows/verify-common.yml` 不硬编码版本矩阵，而是调用 `scripts/discover-targets.ps1` 扫描全部 target。本地可用同一组脚本：

```powershell
.\scripts\discover-targets.ps1                 # 输出 CI 将要使用的矩阵
.\scripts\build-target.ps1 -Target fabric-26.1   # 用声明的 JDK 构建单个 target
```

## 行为测试

`scripts/behavior-test/` 在真实专用服务器上验证运行期行为，而不是只检查 mixin 是否注入成功。一次运行按顺序跑 12 个场景，每个场景自己写一份 `windup.json` 配置（`blacklist` 与 `deleted-blacklist` 还会同时改 `blacklist.json`，`attribute` 还要用 `/attribute` 给攻击者设前摇属性，`minimum` 还会写 `limits.json`）并搭一组竞技场（一只当攻击者的怪物 + 一名紧贴它的 `NoAI` 村民，怪物获取目标后立即攻击）；所有时间戳都来自 `time query gametime`，量的是游戏 tick，不受服务器卡顿影响。

| 场景 | 做什么 | 断言 |
| --- | --- | --- |
| `deferral` | 基准尸壳（挥击 6 tick）对比灌满级挖掘疲劳的尸壳（挥击 `6 + (1 + 255) * 2 = 518` tick） | 两场都在窗口内首次掉血；延迟 ≥ 300 tick；基准场首击 ≤ 200 tick；疲劳场窗口内受击 ≤ 2 次、基准场 ≥ 2 次；两场的饥饿都不早于各自首次掉血（疲劳场容差 120 tick） |
| `multiplier` | 就地写入 `{"minecraft:husk": 20.0}`，与没有配置条目的僵尸在同一轮对比 | 尸壳首击 ≥ 100 tick（≈ 20 × 6）；僵尸 ≤ 90 tick（原版 6 tick + 索敌相位，历史实测 22–62）；两者相差 ≥ 40 tick |
| `broken-config` | 就地写入截断的 JSON | 保留上一场景的 x20 倍率（首击仍 ≥ 100 tick），而不是退回原版 |
| `deleted-config` | 删除配置文件 | 回退到原版时长（首击 ≤ 90 tick） |
| `reach` | 两只满级疲劳尸壳，其中一只的村民在 +200 tick 被传出攻击范围 | 对照场必须命中（证明这只尸壳确实挥了）；撤离场在对照场挨打之后再观察 60 tick 仍未掉血——那时它本该结算的那次命中已经过去 |
| `vertical` | 两只满级疲劳尸壳，其中一只的村民在 +200 tick 被抬到攻击者头顶上方 3 格的平台上（模拟攻击者自己把目标击飞/上抛） | 对照场必须命中；被抬起的村民也必须被这次已经入队的命中打中——原版一旦进入 `doHurtTarget` 就不再判范围，而范围复检只看水平位移。原版近战盒（`Mob#getAttackBoundingBox` 的 `inflate(..., 0.0, ...)`）垂直零容差，这次复检又发生在整个挥击时长之后，少了"忽略 Y"这一步目标被抬起 2 格以上整次命中就作废；抬 1 格仍在攻击者身高范围内，两种实现都命中，所以断言取 3 格 |
| `shorter-windup` | 就地写入 `{"minecraft:husk": 0.01}`，竞技场用灌满级疲劳的尸壳（原版挥击 518 tick，×0.01 后四舍五入为 5 tick） | 首击 ≤ 150 tick：倍率小于 1 时同样要缩短前摇（只放大不缩小的话这一场会落在 ~518） |
| `ignored-entry` | 就地写入 `{"minecraft:husk": "not a number", "minecraft:zombie": 20.0}` | 坏值只作废自己：僵尸仍按 x20 延后（首击 ≥ 100 tick，证明整份文件没有被那条坏值带崩），尸壳退回原版时长（首击 ≤ 90 tick） |
| `blacklist` | 就地写入 `{"minecraft:husk": 20.0, "minecraft:zombie": 20.0}` 和 `["minecraft:husk"]`，让 `windup.json` 的倍率和黑名单同时命中同一只尸壳 | 黑名单优先于倍率：被列入的尸壳必须按原版时长命中（首击 ≤ 90 tick，即连它自己的 x20 条目也不生效）；黑名单没点名的僵尸仍按 x20 延后（首击 ≥ 100 tick），证明黑名单只排除它写的那几类生物 |
| `deleted-blacklist` | 就地删除 `blacklist.json`（`windup.json` 保留 `{"minecraft:husk": 20.0}`） | 名单被清空：尸壳重新按 x20 延后（首击 ≥ 100 tick），而不是继续停在原版时长 |
| `attribute` | 就地写入 `{"minecraft:husk": 2.0}`，并用 `/attribute ... strikeafterswing:attack_windup base set 150` 把两只攻击者的前摇属性都设成 150 tick：一只带 x2 倍率条目的尸壳，一只没有条目的僵尸 | `/attribute` 命令本身必须成功（失败说明 mob 身上根本没有这个属性）；属性 150 的僵尸首击 ≥ 120 tick（只靠属性也要拉开距离）、属性 150 × 倍率 2 的尸壳 ≥ 260 tick 且比前者晚 ≥ 80 tick（证明属性与倍率是独立因子）。三条都是**下界**，所以场地区块启动慢（CI 上出现过）只会让首击更晚，不会误报；「属性默认值等于原版基数」由其余场景覆盖——那些场景全都用未配置的 mob 断言原版时序 |
| `minimum` | 就地写入 `windup.json` 的 `{"minecraft:zombie": 0.01}` 与 `limits.json` 的 `{"minWindupTicks": 200}`；三个场地分别是默认属性、无倍率条目的尸壳（6 tick），被 x0.01 压到不足 1 tick 的僵尸，以及灌满级挖掘疲劳的尸壳（518 tick） | 前两者首击都必须 ≥ 180 tick（下限 200 生效；没有下限时是 6 tick + 索敌相位，CI 上最高也没超过 ~110）；疲劳场首击 ≥ 300 tick，证明下限是**下界**而不是覆盖，不会把本来就长的挥击压短。三条同样都是下界，场地启动慢不会误报 |

`deferral` 用尸壳当攻击者是因为原版 `Husk#doHurtTarget` 会在命中时挂饥饿，而它拿 `super.doHurtTarget(...)` 的返回值当判据——这个场景因此顺带验证「附加效果不会早于命中」，正是取消攻击却谎报命中的老 bug 会踩到的点。疲劳场挥击 518 tick，谎报命中时 debuff 会早 500 tick 左右，正常则与掉血同 tick，两者不会混淆；基准场只有 6 tick，采样粒度不足以区分，所以对它只检查"饥饿出现过"。

`multiplier`、`broken-config`、`deleted-config`、`blacklist`、`deleted-blacklist` 都在**服务器运行中**改配置文件，因此同时验证配置热重载：改完不重启，最多 2 秒后生效（场景写文件后会先等 5 秒再搭场地，确保下一次挥击是在模组察觉之后才入队的）。

9 个 target 全部实测（最近一轮每个都跑满 12 个场景，全部 PASS），历次运行的数值范围：`deferral` 差值 511–519（理论 `518 − 6 = 512`，多出的几 tick 是尸壳首次索敌的相位）；`multiplier` 尸壳 120–141、无条目僵尸 6–54，两者相差 66–134 tick；`broken-config` 120–142；`deleted-config` 25–48；`shorter-windup` 首击 4–28（不缩放的话这一场会落在 ~518）；`ignored-entry` 坏条目尸壳 6–28 退回原版时长、同一份文件里的 x20 僵尸 139–180 照常延后；`reach` 对照场 518–557 命中、撤离场在整个观察时段内无伤；`vertical` 对照场 518–559 命中、被抬起的村民 517–557 命中（范围复检只看水平位移之前，它在 700 tick 窗口内完全不掉血，抬 2 格就已经如此）。`blacklist` 与 `deleted-blacklist` 是后加的两个场景，9 个 target 也各跑了一轮：被列入黑名单的尸壳首击 1–43 tick 落回原版（连它自己那条 x20 也不生效），同一份配置里没被点名的僵尸 140–143 tick 照常延后，删掉 `blacklist.json` 后尸壳重新落在 120–143 tick。`attribute` 也是本轮新加的（属性 150 tick、`windup.json` 只给尸壳 x2）：`windup-husk`（属性 150 × 倍率 2）首击 311–322、`windup-zombie`（属性 150、无倍率条目）152–203，相差 109–170 tick——属性与倍率确实是两个独立因子；CI 那次 fabric-1.20.1 上两个场地是 322/170。默认属性值等于原版基数由其余场景覆盖（它们都用未配置的 mob 断言原版时序，`deferral` 的 518 tick 基线就是证据）。`minimum` 是最后加的（下限 200 tick）：6 tick 的尸壳首击 200–223、被 x0.01 压到不足 1 tick 的僵尸 220–240（证明下限作用在乘完之后）、满疲劳的尸壳仍是 518–558（证明下限是下界而不是覆盖）。把 mixin 列表清空使模组失效后，`deferral` 的差值掉到个位数，测试 FAIL。

驱动器负责准备 `targets/<name>/run/`（写入 `eula=true`、开启 RCON 的 `server.properties`，并把 `pause-when-empty-seconds` 设为 0 —— 服务器默认在无人时自动暂停，会让 `gametime` 冻结、生物停止 tick）、启动专用服务器、运行 `behavior_test.py` 并在结束时停服。等所有测试生物能被 tag 选择器选中后才开始计时，避免刚召唤的实体在区块状态稳定前查不到。一个 target 约 3–5 分钟（首次要生成世界；只想跑其中几个场景时给 `behavior_test.py` 传 `--scenarios deferral,reach`）。`JAVA_HOME` 必须指向该 target 在 `ci.properties` 中声明的 JDK：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.x'
.\scripts\behavior-test\behavior-test.ps1 -Target forge-1.20.1
```

多个 target 同时跑时必须错开端口，在各自的 `targets/<name>/behavior-test.json` 中固定，例如 `{ "rconPort": 25581, "serverPort": 25571 }`（具体端口以各 target 的现状为准，不要照抄示例）：

```json
{ "rconPort": 25581, "serverPort": 25571 }
```

该文件也可覆盖命令模板，键为 `rconPort`、`serverPort`、`worldSetup`、`siteSetup`、`spawnTarget`、`spawnAttacker`、`longSwing`、`slowAttacker`、`setWindupAttribute`、`escapeTarget`、`liftPad`、`liftTarget`、`queryEffects`、`queryHealth`、`queryTargetEffects`、`queryTick` 以及可选的 `assertions`；默认模板见 `scripts/behavior-test/commands.json`，占位符有 `{x} {y} {z} {padY} {padX1} {padX2} {padZ1} {padZ2} {attackerX} {escapeX} {liftY} {liftPadY} {attacker} {windup} {targetTag} {attackerTag} {tag}`。`forceload` 的参数是方块坐标，模板用 `{padX1} {padZ1} {padX2} {padZ2}` 覆盖整个场地矩形——全新世界里漏掉其中任何一个区块，紧接着的 `fill` 就会报 `That position is not loaded`；`spawnAttacker` 里的 `{attacker}` 由场景指定（尸壳或僵尸），`setWindupAttribute` 里的 `{windup}` 由场地指定（前摇属性设成多少 tick，`attribute` 场景用）。场景定义和断言本身对所有 target 一致，版本间的命令语法差异只写在这个文件里。

失败时看命令输出和 `targets/<name>/run/behavior-test-server.log`。

### 排查别的模组的攻击者

默认场景只用原版尸壳和僵尸。要回答「本模组是否弄坏了某个模组生物的攻击」，用 `scripts/behavior-test/modded-attacker-probe.py`：它复用同一套 RCON 机制，搭一个小场地、按你给的 NBT 召唤一个模组攻击者和一名 `NoAI` 旁观者，然后报告旁观者第一次掉血的 tick。把模组 jar 放进 `targets/<name>/run/mods/`（NeoForge dev 会从这里加载）、启动 `runServer`，再用环境变量指定攻击者即可：

```powershell
$env:PROBE_ATTACKER = 'modulargolems:metal_golem'
$env:PROBE_ATTACKER_NBT = 'Tags:["{tag}"],PersistenceRequired:1b'
$env:PROBE_VICTIM = 'zombie'
python .\scripts\behavior-test\modded-attacker-probe.py
```

给攻击者灌满级挖掘疲劳（`PROBE_FATIGUE=1`）能把「伤害是否被本模组延后」量出来：延后的话首击落在 518 tick 附近，不延后则立刻掉血——生物自己覆写了 `Mob#doHurtTarget` 且不调 `super` 时就是后者。`PROBE_LIFT=<tick>:<格数>` 复现「目标在挥击期间被垂直位移」，也就是 `vertical` 场景的机制。

2026-09 在 `neoforge-1.21.1` 上实测过三种模组攻击者（满级疲劳，旁观者在 +200 tick 被抬 3 格）：

| 攻击者 | 正常首击 | 目标被抬 3 格 | 说明 |
| --- | --- | --- | --- |
| 车万女仆 `touhou_little_maid:maid`（持剑 + `touhou_little_maid:attack` 任务） | 520 tick（被延后） | 完全不掉血 | 走 `EntityMaid#doHurtTarget` → `super` → `Mob#doHurtTarget`，本模组正常接管；女仆自己重写的 `isWithinMeleeAttackRange` 是 3D 距离判定（`ENTITY_INTERACTION_RANGE` = 2），所以垂直方向有约 2 格容差，抬 3 格就超出 |
| 傀儡装配 `modulargolems:humanoid_golem` | 518 tick（被延后） | 完全不掉血 | 走 `AbstractGolemEntity#doHurtTarget` → `Mob#doHurtTarget` |
| 傀儡装配 `modulargolems:metal_golem`（大型金属傀儡） | 21 tick（**没有被延后**） | 不适用 | `MetalGolemEntity#doHurtTarget` 自己算伤害（`performRangedDamage` → `target.hurt(...)`），不调 `super`，本模组的 mixin 碰不到它 |

探针默认把攻击者与旁观者放在相邻 1 格，只验证 `doHurtTarget` 是否被接管；它不覆盖「模组 AI 用 2.5–4.5 格武器距离攻击」的场景——那种场景需要把两者拉开到武器距离，入队距离才会超过原版近战公式。

`.github/workflows/verify-common.yml` 的每个 target job 在 `clean build` 之后执行同一条命令，因此改动 `scripts/behavior-test/**` 或 `targets/*/behavior-test.json` 也会触发完整矩阵。

## 发布

每个 target 自己应用 `gradle/target-conventions/publish.gradle`，在自己的目录发布该 loader/版本的 jar。脚本从 target 的 `gradle.properties` 读取唯一的 `<loader>_*_minecraft_version` 键，artifactId 为 `<mod_name>-<target 目录名>`；包含 `SNAPSHOT` 的版本发往 `maven-snapshots`，其余发往 `maven-releases`。

先用对应 JDK 在 target 目录构建，再发布：

```powershell
cd targets\forge-1.20.1
.\gradlew.bat clean build
.\gradlew.bat publishMods        # CurseForge + Modrinth
.\gradlew.bat publish            # Sighs Maven 仓库
```

根 `gradle.properties` 中的两个项目 ID 是所有 target 共用的非敏感信息，token 和 Maven 凭据只从环境变量读取：

```properties
publish_curseforge_project_id=你的CurseForge项目ID
publish_modrinth_project_id=你的Modrinth项目ID
```

```powershell
$env:CURSEFORGE_TOKEN = '...'
$env:MODRINTH_TOKEN = '...'
$env:SIGHS_PUBLISH_USER = '...'
$env:SIGHS_PUBLISH_PASSWORD = '...'
$env:PUBLISH_CHANGELOG = '本次版本的更新说明' # 可选
```

发布前必须用每个 target 自己的 JDK 完成 `clean build`，并检查 jar 内的 metadata、共享 class/resources 与版本范围；一个发布 jar 只对应一个 loader 和一个 Minecraft 版本。`forge-1.16.5` 目前保留旧构建链，未应用 `publish.gradle`，因此不参与逐 target 发布。细节见 [docs/PUBLISHING.md](docs/PUBLISHING.md)。

## 版本参考

- [多版本日常维护工作流](docs/MAINTENANCE_WORKFLOW.md)
- [Target CI 自动发现](docs/CI_TARGET_DISCOVERY.md)
- [发布约定](docs/PUBLISHING.md)
- [Minecraft 版本迁移差异参考](docs/version-differences/README.md)
