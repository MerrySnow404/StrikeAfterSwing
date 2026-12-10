# StrikeAfterSwing 多版本、多加载器重构路线图

## 完成状态

重构已完成。项目现在使用 SighsTemple 框架的“可编辑的共享核心源码 + 独立加载器/版本工程”结构，根目录不再保留会混合加载器和 Minecraft 版本的可构建源码。

```text
StrikeAfterSwing/
  common/                               共享源码树（本模组当前为纯 Java 8 逻辑）
  targets/
    forge-1.16.5/                       独立 Forge 1.16.5 Gradle 工程（ci.enabled=false）
    forge-1.18.2/                       独立 Forge 1.18.2 Gradle 工程
    forge-1.19.2/                       独立 Forge 1.19.2 Gradle 工程
    forge-1.20.1/                       独立 Forge 1.20.1 Gradle 工程
    fabric-1.20.1/                      独立 Fabric 1.20.1 Gradle 工程
    fabric-1.21.1/                      独立 Fabric 1.21.1 Gradle 工程
    neoforge-1.21.1/                    独立 NeoForge 1.21.1 Gradle 工程
    fabric-26.1/                        独立 Fabric 26.1 Gradle 工程（Minecraft 26.1.2）
    neoforge-26.1/                      独立 NeoForge 26.1 Gradle 工程（Minecraft 26.1.2）
  gradle/target-conventions/            shared / hot-debug / publish 构建约定
  idea-workspace/                       IDEA 全版本工作区
  scripts/                              target 发现、构建、初始化脚本（CI 与本地共用）
  .github/workflows/                    由 ci.properties 驱动的 common 验证工作流
  docs/                                 维护工作流、CI 说明、发布与版本差异参考
  AGENTS.md                             开发与迁移规范
  legacy-build/                         迁移前构建脚本归档
  build.gradle                          自动扫描 targets/ 的聚合入口
  settings.gradle                       根项目通过 includeBuild('common') 导入共享构建
```

## 设计约束

1. 每个 `targets/<loader>-<mc-version>/` 都是可直接由 IDEA 打开的 Gradle 根工程。
2. target 仅同步自己的加载器、映射和 Minecraft 依赖；不会隐式下载其他 target 的依赖。
3. `common` 通过 `shared.gradle` 的 `commonJava` SourceDirectorySet 直接接入每个 target 的 main 源码集，因此可以在 IDEA 中直接编辑、重构和调试，不需要复制或同步任务。
4. `common` 可以引用 Minecraft 与 loader 类型；本模组当前的共享代码仍保持纯 Java 8。只有经源码确证存在版本差异的内容才留在 target，并在该 target 的 `commonJava` 中 `exclude`。
5. target 自己维护入口、Mixin、accessor、metadata、资源和 Minecraft API 适配。
6. 每个发布 jar 对应一个加载器和一个 Minecraft 版本，并包含所需的 `common` class。
7. 共享模组信息只放根 `gradle.properties`；Minecraft、加载器、映射与版本范围只放该 target 自己的 `gradle.properties`。
8. 每个 target 都必须提供 `ci.properties` 与 `gradlew.bat`，`scripts/discover-targets.ps1` 才能把它纳入 CI 矩阵。

target 的 `settings.gradle` 不再 `include 'common'`；加载自身插件后应用 `../../gradle/target-conventions/shared.gradle` 即可获得共享源码与资源。全版本 IDEA 工作区在 `idea-workspace/`，默认完整导入 `neoforge-1.21.1`。

## 模块边界

### common

共享核心只包含稳定的业务逻辑：

- `PendingAttackManager`：延迟攻击队列、tick、去重和防递归执行。
- `AttackBridge`：将实体可用性和实际攻击调用交给 target 实现。

禁止放入 `common` 的内容：

- Minecraft 实体、世界、服务器或映射方法名。
- Forge、NeoForge、Fabric API、Mixin 注解及 accessor。
- 特定 loader、特定大版本或运行时版本分支。

### targets

每个 target 负责：

- 加载器、Minecraft、映射、Gradle 和 JDK 版本。
- 该版本的 `AttackBridge` 实现和 Minecraft API 调用。
- 加载器入口、Mixin、资源和 metadata。
- 将共享核心 class 纳入 remap/reobf 后的最终 jar。

不同版本由不同维护者维护时，应只打开并修改自己的 target。涉及共享行为时修改 `common`，再由受影响 target 以各自 JDK 独立验证。

## 已验证构建矩阵

| Target | 独立构建命令 | 运行 JDK | 验证结果 |
| --- | --- | --- | --- |
| `forge-1.16.5` | `targets\forge-1.16.5\.\gradlew.bat clean build` | JDK 8 | 通过（本机已有 FG 映射缓存）；`ci.enabled=false` |
| `forge-1.18.2` | `targets\forge-1.18.2\.\gradlew.bat clean build` | JDK 21 | 通过（legacyforge + Mixin refmap） |
| `forge-1.19.2` | `targets\forge-1.19.2\.\gradlew.bat clean build` | JDK 21 | 通过（legacyforge + Mixin refmap） |
| `forge-1.20.1` | `targets\forge-1.20.1\.\gradlew.bat clean build` | JDK 21 | 通过（legacyforge + Mixin refmap） |
| `fabric-1.20.1` | `targets\fabric-1.20.1\.\gradlew.bat clean build` | JDK 17 | 通过（含 common class/resources） |
| `fabric-1.21.1` | `targets\fabric-1.21.1\.\gradlew.bat clean build` | JDK 21 | 通过（含 common class/resources） |
| `neoforge-1.21.1` | `targets\neoforge-1.21.1\.\gradlew.bat clean build` | JDK 21 | 通过（含 common class/resources） |
| `fabric-26.1` | `targets\fabric-26.1\.\gradlew.bat clean build` | JDK 25 | 通过（Loom 1.18.2 + Gradle 9.7.1，含 common class/resources） |
| `neoforge-26.1` | `targets\neoforge-26.1\.\gradlew.bat clean build` | JDK 25 | 通过（Gradle 9.5.1，含 common class/resources） |

Fabric 26.1 使用 Fabric Loom `1.18.2` 与 Gradle 9.7.1，Minecraft 版本仍为 26.1.2；NeoForge 26.1 使用 Gradle 9.5.1。Forge 1.18.2/1.19.2/1.20.1 使用 NeoForge ModDevGradle `legacyforge 2.0.91` 与 Gradle 8.14.4。

## 根项目聚合

根项目通过 `includeBuild('common')` 导入共享构建，默认只构建 `common`。`-Ptarget` 与 `-PallTargets=true` 自动扫描 `targets/*/ci.properties`，不再维护固定版本列表：

```powershell
.\gradlew.bat '-Ptarget=forge-1.20.1' build
.\gradlew.bat '-Ptarget=fabric-1.20.1' build
.\gradlew.bat -PallTargets=true clean build
```

`-PallTargets=true` 只聚合 `ci.java` 不高于当前 Gradle JVM 的已启用 target，并打印因 JDK 要求被跳过的目标。Forge 1.16.5（JDK 8）、Fabric 26.1 与 NeoForge 26.1（JDK 25）通常需要在各自目录用自己的 wrapper 独立构建；根聚合不能替代这些独立验证。

## 已完成清理

- [x] 旧的根 `src/` 混合源码树已删除。
- [x] 旧的根 `build-fabric.gradle` 和 `build-neoforge.gradle` 已删除。
- [x] 迁移前构建脚本保留在 `legacy-build/` 作为归档参考。
- [x] README 已更新为当前 target 目录、JDK 要求和实际构建命令。

## 框架约定套用

- [x] 版本、加载器、映射与版本范围参数已从根 `gradle.properties` 下沉到各 target 自己的 `gradle.properties`。
- [x] 每个 target 新增 `ci.properties`、`libs/`，并统一应用 `gradle/target-conventions/shared.gradle`；target settings 不再 `include 'common'`。
- [x] 根 `settings.gradle` 改为 `includeBuild('common')`，`common` 保留独立的 `gradlew -p common build` 入口。
- [x] CI 改为由 `ci.properties` 驱动的自动发现矩阵，不再硬编码 target 列表。
- [x] 补齐 `AGENTS.md`、`docs/`、`scripts/`、`.github/`、`.gitattributes`、`idea-workspace/` 与 `scripts/init-project.ps1`。
- [x] 修正 Forge 1.20.1 的 `mods.toml` 依赖范围：加载器与 Forge 版本范围由过期的 `[36,)` 改为 `[47,)`。
- [x] Forge 1.18.2/1.19.2/1.20.1 改用 NeoForge ModDevGradle `legacyforge 2.0.91` + Gradle 8.14.4；Fabric 26.1 改用 Loom 1.18.2 + Gradle 9.7.1。
- [x] 发布改为每个 target 自己应用 `gradle/target-conventions/publish.gradle`；`targets/forge-1.16.5` 保留旧构建链，不应用发布与热调试脚本。
- [x] 新增 AutoJS 热调试约定：除 `forge-1.16.5` 外，每个 target 应用 `hot-debug.gradle`，`debug_*` 坐标放在各自 `gradle.properties`。
- [x] 26.1 的 target 目录统一为 `fabric-26.1` 与 `neoforge-26.1`（Minecraft 版本仍是 26.1.2），与 AutoJS 发布物和框架命名对齐。
- [x] 5 个 target 的实现统一为标准写法：全部改为编译期类型绑定与 `@Invoker` 访问器，`forge-1.16.5` 移除了反射层、`@Pseudo`、SRG 名与重复 tick 注入点，`fabric-26.1` 去掉 `require = 0`，`forge-1.20.1` 的 refmap 命名与 mixin 配置对齐；规范写入 `AGENTS.md` 的「Target 实现规范」。
- [ ] 根目录遗留的 `fabric-build/` 是 split 之前的死工程（仍引用已删除的根 `src/`），待确认后删除。

## 后续维护规则

1. 新增 Minecraft 版本时新建 `targets/<loader>-<mc-version>/`，不要向现有 target 加运行时版本判断或互斥 Mixin。
2. 新 target 在合入前必须独立 `clean build`，并检查最终 jar 的 metadata、Mixin JSON 和 `common` class。
3. 新 target 必须带上 `ci.properties`、`libs/` 和 `gradlew.bat`，并出现在 `.\scripts\discover-targets.ps1` 的输出中。
4. 只有 JDK 与 Gradle 要求能够统一的 target 才可加入根 `-PallTargets=true`；其余 target 在 CI 中作为独立 job 构建。
5. `legacy-build/` 只供历史排查，不得作为日常构建入口。

## Goal Objective

```text
维护 StrikeAfterSwing 的 common + targets/<loader>-<minecraft-version> 结构。
common 是共享源码树；本模组当前保持纯 Java 8 逻辑，没有确证版本差异的代码都放在这里。
每个 target 是独立 Gradle 工程，应用 shared.gradle、hot-debug.gradle 与 publish.gradle，只同步自己的加载器、映射和游戏依赖。
所有登记 target 必须以各自 JDK 独立构建；根项目自动扫描 ci.properties，只聚合当前 Gradle JVM 满足 ci.java 的已启用 target。
```
