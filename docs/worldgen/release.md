# 世界生成接入与发布验收

适用于 MITE R196、JDK 25 和本仓库的 FishLoader。迁移目标为 26.4.1 的部分生成机制。沿用 Mojmap 包名便于迁移源码，方法签名、注册表和资源格式仍需逐项核对。不能直接加载现代 Minecraft 或 NeoForge 的模组 JAR。

## 选择接入方式

1. **只采样噪声**。参考 [SamplerMod](../../tests/mods/sampler/SamplerMod.java) 和 [fish.mod.json](../../tests/mods/sampler/fish.mod.json)。声明 `"depends": {"fish-worldgen": "*"}`，在普通初始化入口建立自己的 `DensityTypes`，加载密度函数并按绝对方块坐标采样。无需 Datagen、世界或区块。
2. **生成内存区块**。参考 [WorldgenMod](../../tests/mods/worldgen/WorldgenMod.java) 和 [PackCheck](../../src/datagen/java/example/PackCheck.java)。先给 `WorldgenPacks` 提供状态解析器和自定义类型。通过模组容器找到 `data` 的上级目录，按低到高优先级调用 `reload`。每次成功重载后用新快照建立新会话，失败时原快照仍可用。示例中的固定种子和字符串状态可以换成宿主提供的种子和状态。
3. **从 Java 生成资源**。参考 [Loom 配置](../../tests/worldgen-loom/build.gradle) 和 [数据提供器](../../src/datagen/java/example/ExampleData.java)。把运行时代码和扩展放在 main，把提供器、[注册数据](../../src/datagen/java/example/WorldgenData.java) 和服务声明放在 datagen。Loom 的 `dataGeneration.modId` 与 `DataEntrypoint.modId()` 对应。示例两处均为 `example`，加载器入口使用的模组 ID 为 `worldgen_example`。运行 `runData` 后可单独运行 `checkGeneratedResources` 校验。打包流程见 [Loom 指南](loom-datagen.md)。

内存区块的最小调用顺序如下。变量沿用 `PackCheck.wetPipeline` 的样例配置，`snapshot` 已加载示例资源和四个自定义类型。

```java
var heights = snapshot.settings(id("wet")).heights();
var region = new MemoryRegion<>(heights, 0, 0, 1, 1, PALETTE);
var pipeline = wetPipeline(snapshot, region);
var center = new Chunk(0, 0);
pipeline.request(List.of(center), Stage.FEATURES);
var surface = pipeline.terrain(center).orElseThrow().surface().getFirstAvailable(3, 6);
var state = region.get(3, 12, 6);
```

调色板第一个状态用于未分配区域。地表高度是装饰前的首个空闲 Y，最终方块从区域读取。装饰需要一圈可写邻块。会话单线程使用，按种子、快照和目标区域隔离。扩展类型在构建前注册，避免重复打包 Loader 提供的类。

## 兼容清单

| 范围 | 当前可用 | 迁移时需处理 |
| --- | --- | --- |
| 随机与密度 | Legacy、Xoroshiro、噪声采样、密度图与编译缓存 | 只对部分算法有固定参考样本，未验证完整原版地形一致性 |
| 群系与地形 | 气候采样、群系细化、含水层、材质、雕刻、高度图 | 宿主提供方块状态和性质。雕刻器与路由字段为子集，未附带原版群系和维度内容 |
| 地物与结构 | 地物排序、放置修饰器、矿石、树、模板池、拼图、处理器 | 部分树形与刚性池元素。NBT 限单调色板，未接入实体、方块实体、完整属性与 NBT 拼图 |
| 资源与扩展 | 13 类 worldgen 目录、显式快照重载、密度及四类内联扩展 | 参照[字段清单](datagen.md)。部分格式为 Fish 扩展，未绑定游戏资源重载事件 |
| 区域调度 | 同步执行到 FEATURES、失败阶段重试、区域诊断 | 竞争写入受分批顺序影响。未提供无限滚动窗口、光照、实体生成或存档写回 |
| 宿主与工具 | 双端按需调用、独立数据入口、Loom MCP 与 Yarn 示例 | 保留 MITE 世界高度和生成入口。可选模块 [fish-dimensions](dimensions.md) 支持显式注册维度，也不提供完整 NeoForge 事件总线 |

## 发布前检查

在 FishLoader 根目录选择下列命令。离线模式要求已缓存依赖，首次准备时可移除 `--offline`。

| 命令 | 范围 |
| --- | --- |
| `sh gradlew --offline worldgenLaunchTest` | 仅运行六个发行包探针，包括示例包内容、双端有模组、双端无示例模组及服务端双消费者 |
| `sh gradlew --offline checkWorldgenRelease` | 上述探针、两个模块单测、Builtin 边界与索引、发行与源码包、示例数据生成、重载、区域和接缝 |
| `sh gradlew --offline checkDatagenRelease` | 上述 Worldgen 检查及 Highway 数据消费探针，见[数据生成验收](../datagen/README.md) |
| `sh gradlew --offline checkDimensionStorage` | Datagen 验收、发行包隔离、临时专服创建和重载两个世界。需 Python 3 |
| `sh gradlew --offline checkDimensionsRelease` | 加上未启用维度模块的普通存档重载、双客户端、环境切换、玩家隔离、重连、重生、拒绝和恢复。需桌面会话与本机回环网络 |
| `sh tests/worldgen-loom/release.sh --offline` | 本地维度验收后，用 Python 3 校验资源，再从独立 Loom 工程分别构建两套映射的模组并运行相同探针。默认使用同级 fish-loom，可设置 LOOM_DIR 为绝对路径 |

这些命令不发布 Maven 制品。发行主包和源码包必须包含 WorldgenPipeline 与 DataMain，且不得包含示例包、示例命名空间资源或示例服务声明。独立模组的运行包必须包含扩展及所需 JSON，并排除数据提供器与验证工具。

区域报告见 `build/reports/worldgen/`。启动测试报告见 `build/reports/tests/worldgenLaunchTest/index.html`，后一次运行会更新该报告。双端探针比较 R196 原生成器在种子 24680 下的六个噪声值。该检查不创建存档，不涵盖整块存档比对或全仓库回归。
