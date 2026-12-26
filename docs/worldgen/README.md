# FishLoader 世界生成机制迁移设计

目标是让模组能独立调用 26.4.1 的生成算法，也能把它们组合成区块生成流程。**装上生成库后，未调用它的世界应与原来完全一致。** 例如，模组可以只取某坐标的噪声值、在自己提供的区域里放置一条矿脉，或者请求一个区块的完整地形。

开发拆分、前置依赖、类型覆盖和逐阶段验收见 [开发路线图](roadmap.md)。模组接入、兼容清单和阶段 15 回归命令见[发布验收](release.md)。

独立库只迁移生成机制。默认不注册世界类型、维度或正式预设，不移植主世界的群系清单、矿物分布、结构模板等内容。保留 MITE 现有的 `WorldProvider`、`WorldChunkManager`、`IChunkProvider` 和 `populate` 流程。游戏高度、存档格式、网络协议和渲染均不变。

可选的游戏接入见 [阶段 22–27 自定义维度](dimensions.md)。阶段 27 增加环境同步、双维度数据生成与发行验收。阶段 26A–C 已通过可选模块接入真实区块生成、专服登录、玩家跨维度传送、重生和缺失维度恢复。独立生成库的可用范围见 [发布验收](release.md)。

## 当前可用的接口

`fish-worldgen` 是双端内置模块，依赖 `fish-highway`。外部模组在 `fish.mod.json` 的 `depends` 中声明 `"fish-worldgen": "*"`，在普通初始化入口或之后按需调用。模块自身没有初始化入口和 Mixin。下面的代码只操作内存。

```java
import java.util.List;
import net.minecraft.resources.Identifier;
import com.google.gson.JsonParser;
import net.minecraft.world.level.levelgen.densityfunction.*;
import org.moddedmite.fishloader.builtin.worldgen.api.*;
import org.moddedmite.fishloader.builtin.worldgen.game.*;

// Java 直调
DensitySampler gradient = new DensityFunctions.Gradient(DensityFunctions.Axis.Y, -4, 4, 1, -1);
var heights = new HeightRange(-16, 32);
float density = gradient.sampleValue(-1, -1, 16); // 0.25
float[] column = gradient.sampleColumn(-1, 16, heights);
var area = new MemoryRegion<>(heights, -1, 1, 1, 0, List.of("air", "stone", "water"));
var terrain = new BasicTerrain<>(2, "stone", "water", "air");
terrain.fillChunk(area, -1, 1, gradient);
String block = area.get(-1, 0, 16); // water

// 同一算法也可由调用方提供配置
var library = new DensityTypes().build();
var layer = Identifier.parse("example:layer");
var snapshot = library.reload(List.of(
    new DensityLibrary.Source(layer, "layer.json", JsonParser.parseString("\"example:base\"")),
    new DensityLibrary.Source(Identifier.parse("example:base"), "base.json", JsonParser.parseString("""
        {"type":"gradient","axis":"y","from_coordinate":-4,"to_coordinate":4,"from_value":1,"to_value":-1}
        """))
));
terrain.fillColumn(area, -1, 16, snapshot.get(layer));
```

- `MemoryRegion` 的位置和两个半径以区块为单位。上例中心为 (−1, 1)，可读半径 1，可写半径 0。状态表第一项是空区段的默认值，所有状态必须唯一且不可变。`get`、`set`、`fillColumn` 使用绝对方块坐标。`RegionView` 提供只读查询，`GenerationRegion` 可由调用方自行实现。
- `DensityVolume` 接受三个采样数量、三个起始方块坐标以及可选的三个正步长。结果按 Y、Z、X 从快到慢排列。梯度的轴支持 `x`、`y`、`z`，平铺方式支持 `clamp_to_edge`（默认）、`repeat` 和 `mirrored_repeat`。默认端点为整数。用 `new DensityTypes(range)` 可在解码时解析 `absolute`、`above_bottom`、`below_top`，重新编码时保存解析后的坐标。
- `DensityTypes.register` 接受类型标识、不可变采样器的具体类和 DFU `MapCodec`。`build()` 冻结本地类型表。每个库独立加载调用方选定的整批资源，资源优先级由调用方处理，同批重复键会报错。没有自动扫描数据包或修改全局表。
- 数字和 `{"type":"constant","value":1}` 都是常量，字符串是对同一快照内命名函数的引用。`snapshot.decode` 可解析内联值或引用，`snapshot.encode` 按名称写回定义，保留引用目标。加载失败时 `library.snapshot()` 仍返回上一次成功的快照。已取得的快照不随重载改变。

### 种子、密度图与群系

原版有对应关系的接口和算法放在 `net.minecraft.world.level.levelgen`、`levelgen.densityfunction`、`levelgen.synth`、`net.minecraft.world.level.biome` 及 `net.minecraft.util.RandomSource`。模块仍是 `fish-worldgen`。内存区域、配置加载和适配器保留 FishLoader 包名。

[内置类归属表](../../src/main/java/org/moddedmite/fishloader/builtin/BuiltinExports.java) 按类名区分 Highway 与 Worldgen。父加载器共享 `DensitySampler` 和 `DensityVolume`，Knot 加载算法。新增 Mojmap 类时在归属表中登记，不能与 Highway 或已有游戏类重名。现阶段沿用 Mojmap 路径及部分常用方法签名，采样器直接接受方块坐标，群系使用调用方的泛型标识，尚无高版本模组二进制兼容保证。

```java
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.biome.*;

var random = WorldgenRandom.Algorithm.XOROSHIRO.newInstance(42L);
var noise = NormalNoise.builder().setBaseOctave(-5).setOctaveCount(4).build()
        .create(random.forkPositional().fromHashOf("example:cloud"));
float sample = noise.get(-17, 32, 19);

var graph = DensityFunctions.yClampedGradient(-16, 16, 1, -1).add(0.125f).squeeze();
var sampler = new DensityFunctionCompiler().getSampler(graph);
float[] buffer = new float[16 * 32 * 16];
sampler.sampleVolume(new DensityVolume(16, 32, 16, -16, -16, 0), buffer);
```

- `library.reload(seed, algorithm, noises, functions)` 同时加载两组 `DensityLibrary.Source`。噪声定义使用 `base_octave`、`octave_count`、`base_amplitude`、`normalize` 和 `amplitude_modifiers`。密度图通过 `noise` 字段引用噪声名。无种子重载使用种子 0 和 Xoroshiro。
- `snapshot.router(json)` 绑定六个气候输入、基础表面和最终密度。通过 `snapshot.bind(new DensityFunctionCompiler(inputs, enableCaches))` 指定混合、结构调整和缓存开关。每次采样独立持有缓存，可复用输出数组。当前批量路径按点求值，尚未移植原版全部编译优化。
- `BiomeLibrary` 接收群系标识到生成设置的映射和调用方提供的命名参数表。表内的 `biomes` 数组与多噪声来源的内联格式一致。用 `library.decode(sourceJson, router.createClimateSampler())` 绑定来源。参数距离并列时，按 26.4.1 的规则优先保留当前线程上次选中的候选。
- `getNoiseBiome` 使用四格坐标，`BiomeManager.getBiome` 使用方块坐标。构造时传入 `BiomeManager.obfuscateSeed(seed)`。按区段查询用 `CachedChunkBiomeResolver.noiseSection` 取 4³ 个样本，再向 `CachedChunkBiomeResolver` 传入可读相邻区段的查询器，调用 `fillSection()` 得到 16³ 个结果。高度边缘行为由调用方提供。

完整外部示例见 [WorldgenMod](../../tests/mods/worldgen/WorldgenMod.java)。运行以下命令分别测试算法与独立发行包调用。

```sh
sh gradlew :builtins:fish-worldgen:test
sh gradlew launchTest --tests 'org.moddedmite.fishloader.LaunchTest.worldgen*'
```

[梯度对照数据](../../builtins/fish-worldgen/src/test/resources/gradient-26.4.1.json) 取自本机 26.4.1 服务端的 `GradientFunction.compileSampler`，覆盖三种平铺方式，每种沿 Y 轴取 32 点。另由 [WorldgenProbe](../../tests/probes/java/smoke/WorldgenProbe.java) 校验 R196 原生成器的一组固定种子噪声样本。此检查不涉及整张地图或已有存档。

## 1. 调用方决定生成什么

以下是整个项目的目标能力。当前可用种子驱动的噪声、密度函数图、三维群系与简单内存区域填充。含水层、地形、地物和结构可独立调用，也可由同步执行器组合。

| 调用方式 | 调用方提供 | 返回或写入 |
| --- | --- | --- |
| 采样 | 种子、函数、坐标或采样范围 | 单个值、一列值或三维密度缓冲。无需方块或群系注册表。 |
| 查询群系 | 气候采样器、参数表、位置 | 粗群系或细化后的三维群系。无需修改 MITE 的二维群系数组。 |
| 生成地形 | 高度范围、海平面、噪声路由、材质规则、群系及结构上下文 | 调用方提供的区块缓冲、生成高度图、待处理流体位置。 |
| 放置地物 | 指定的地物、放置条件、随机源、可读写区域 | 区域内的方块变更。支持对已有地形单独执行。 |
| 生成结构 | 布局配置、模板来源、基础列查询、结构索引 | 结构起点、部件、相交区块引用，随后按区块放置。 |
| 执行多个阶段 | 目标区块与阶段、生成配置、邻区块访问接口 | 推进到指定阶段。调用方可只请求 `BIOMES`、`TERRAIN` 或 `FEATURES`。 |

**生成参数由调用方传入。** `minY`、`height` 和 `seaLevel` 属于单次生成上下文。区段使用 `floorDiv(y, 16) - floorDiv(minY, 16)` 定位。内存测试可以覆盖负 Y 和 384 格高度，无需扩大游戏里的区块。不得从全局当前世界读取种子、维度或随机状态。

**生成区域由调用方提供。** 参考 `WorldGenRegion` 的访问限制，按任务只暴露可读的区块、可写半径、高度图、群系和必要的方块查询。结构选址使用独立基础列查询，不能通过加载完整区块反向触发自身。缺少邻居时返回缺失依赖，越界写入报告坐标和阶段。方块实体、流体更新和初始生物以待处理记录交给宿主，测试时只检查记录。

**生成状态独立于游戏区块。** 算法层可使用调用方提供的状态表，以局部索引存储方块并查询空气、流体、可替换标签等属性。测试表只需几个状态。真实 [Highway BlockState](../../builtins/fish-highway/src/main/java/net/minecraft/world/level/block/state/BlockState.java) 引用了 MITE 的 `Block` 和注册表，将转换放在游戏适配层，避免纯算法测试依赖游戏启动。

## 2. 26.4.1 源码拆分

本地 NeoForge 工程的 `gradle.properties` 指向 Minecraft 26.4.1。以下路径相对 `projects/base/src/main/java/net/minecraft/`，其中 `levelgen/`、`biome/`、`chunk/` 位于 `world/level/`。

| 要迁移的机制 | 对照入口 | 留给调用方的选择 |
| --- | --- | --- |
| 随机与噪声 | `levelgen/RandomState`、`WorldgenRandom`、`synth/` | 种子、随机算法、按资源名派生的噪声参数。 |
| 密度函数 | `levelgen/densityfunction/{DensityFunctionCompiler,DensitySampler,DensityVolume}` | 函数图、插值、缓存和采样范围。单点和批量均可用。 |
| 群系 | `biome/{Climate,MultiNoiseBiomeSource,CachedChunkBiomeResolver}` | 六维气候参数表及群系标识。每段 4³ 个粗样本，经邻区块细化为 16³ 个位置。 |
| 地形 | `levelgen/{NoiseBasedChunkGenerator,NoiseChunk,Aquifer,ChunkTerrainBuilder}` | 密度路由、含水层、雕刻器、材质规则、结构地形调整和可选混合输入。 |
| 地物 | `levelgen/feature/Feature`、`levelgen/placement/{PlacedFeature,FeaturePlacer}`、`biome/FeatureSorter` | 单个地物或分步列表。组合执行时保留排序和全局索引对随机种子的影响。 |
| 结构 | `chunk/ChunkGenerator` 的 `createStructures`、`createReferences`、`applyBiomeDecoration` | 结构集、放置策略、模板池、处理器、部件和定位查询。 |
| 调度 | `chunk/status/{ChunkPyramid,ChunkStep,ChunkStatusTasks}`、`server/level/WorldGenRegion` | 在给定区域上计算依赖和读写边界，先用同步执行器验证。 |
| 配置 | `core/registries/Registries`、`resources/RegistryDataLoader` | 类型注册、命名引用、内联配置和校验。允许直接用 Java 组装，无需加载整套原版数据。 |

保留三个容易混淆的边界。

- `NoiseRouter` 定义六个气候输入、`chunkSurfaceLevel` 和 `finalDensity`。`NoiseRouterData.overworld` 组装的是一套具体函数图。可以先用很小的测试函数图验证路由。
- `getBaseColumn` 只查询噪声和流体。最终地形还要处理结构调整、雕刻掩码、材质规则及流体后处理。两种列要分别验收。`NoiseColumn.SOLID` 表示待选择材质的实体，不能按空气处理。
- 大型矿脉的 `OreVeinRule` 属于材质机制，普通矿团属于地物放置机制。两者应能单独调用。MITE 现有矿物种类、权重和高度分布继续由原逻辑控制。

### 复用 Highway

复用 `Identifier`、`ResourceKey`、`Holder`、标签和 DFU Codec。类型注册与每次加载的命名数据分开。当前支持密度函数的类型、内联值和命名引用，以及命名噪声和群系参数表。材质、地物和结构表随对应算法加入。

[Holder.Reference](../../builtins/fish-highway/src/api/java/net/minecraft/core/Holder.java) 创建时已有值，[RegistryOps.json](../../builtins/fish-highway/src/api/java/net/minecraft/resources/RegistryOps.java) 依赖已冻结并绑定标签的表。可先将配置读成带资源键的描述，收集定义后解析引用，报告缺失项和密度函数循环，再发布只读视图。模板池等允许间接引用的数据应按各自语义校验。不要为一次试验解冻全局表。

现有 [TerrainPass](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/TerrainPass.java) 只适合在已有基础地形上做区块内修改，没有邻区块写入权限。库本身不注册该回调。未来若做游戏内测试，由测试模组显式调用适合这一边界的功能。

### 单独生成地形或放置地物

1. 先用 `NoiseSettings.clampToHeightAccessor` 求交集。空交集直接跳过。传给地形构建器的区域高度应为交集范围。用 `Aquifer.createDisabled` 选择全局水位，或为每个生成任务建立一个 `Aquifer.NoiseBasedAquifer`，其缓存限定在任务内。
2. `ChunkTerrainBuilder.getBaseColumn` 只采样密度和流体。`height(false)` 返回水面或实体上方第一个空位，`height(true)` 忽略流体。按需使用绑定了混合输入的密度采样器。
3. `WorldCarver.mask` 从半径 8 的来源按种子派生洞穴和峡谷，只保留中心掩码。`fillChunk(region, cx, cz, mask, extension)` 的最后两个参数可传 null。材质规则返回 null 时继续匹配，全部未命中时使用默认岩石。结果中的基础列按 `localZ * 16 + localX` 排列。高度图为装饰前快照，流体更新由宿主处理。
4. 已有区域直接调用 `new FeaturePlacer<>(region).place(placed, random, origin)`。可额外传入追踪回调记录每一步的索引、输入位置和输出数量，数量为零表示该步未产生候选或最终放置失败。普通矿团用 `OreFeature`，大型矿脉用材质阶段的 `OreVeinRule`。位置使用 `Feature.Pos`，无需访问 Highway 的游戏层。

可运行例子见 [地形和地物测试](../../builtins/fish-worldgen/src/test/java/org/moddedmite/fishloader/builtin/worldgen/game/TerrainPlacementTest.java) 和 [发行包调用方](../../tests/mods/worldgen/WorldgenMod.java)。

## 3. 按需执行生成阶段

下表来自 `ChunkPyramid.GENERATION_PYRAMID`。每一步还依赖中心区块完成上一步。半径以区块为单位，包含对角线。

| 阶段 | 额外的直接依赖 | 工作 |
| --- | --- | --- |
| `EMPTY` | 无 | 取得已有区块或新建生成中的区块。 |
| `STRUCTURE_STARTS` | 无 | 选定结构起点和部件布局。 |
| `STRUCTURE_REFERENCES` | 半径 8 的起点 | 记录与本区块相交的结构。 |
| `NOISE_BIOMES` | 半径 8 的 `EMPTY` | 按三维气候粗采样群系。 |
| `BIOMES` | 半径 1 的粗群系 | 结合邻区块细化到逐方块群系。 |
| `TERRAIN` | 半径 8 的起点 | 写中心区块，生成地形、流体、材质、洞穴，初始化高度图。 |
| `FEATURES` | 半径 8 的起点、半径 1 的地形 | 释放中心粗群系，按步骤放置结构和地物。允许写半径 1。 |
| `INITIALIZE_LIGHT` | 无 | 初始化光源和光照状态。 |
| `LIGHT` | 半径 1 已初始化光照 | 计算光照。 |
| `SPAWN` | 半径 1 的 `FEATURES` | 生成初始生物。玩家出生点另由 `MinecraftServer.setInitialSpawn` 选择。 |
| `FULL` | 无 | 转成可供游戏使用的区块，在主线程完成加载。 |

库先实现到 `FEATURES`，包括生成高度图、初始生物放置规则所需的查询，以及后处理记录。保留后续阶段的依赖定义。初始生物候选计算可独立调用，光照传播、实体实例化、区块加载和交付由宿主执行。内存测试不能把跳过这些操作的区块标为 `FULL`。

根据 `ChunkStep.Builder.buildAccumulatedDependencies` 展开全新区域，按到中心的区块距离列出各圈需达到的最高阶段。单独采样和单次地物放置不走该调度。

| 请求 | 中心 | 距离 1 | 距离 2 | 距离 3 | 更远的依赖 |
| --- | --- | --- | --- | --- | --- |
| 地形 | TERRAIN | NOISE_BIOMES | STRUCTURE_STARTS | STRUCTURE_STARTS | 4…9 为 STRUCTURE_STARTS |
| 装饰 | FEATURES | TERRAIN | NOISE_BIOMES | STRUCTURE_STARTS | 4…10 为 STRUCTURE_STARTS |
| 完整区块，供对照 | FULL | INITIALIZE_LIGHT | TERRAIN | NOISE_BIOMES | 4…11 为 STRUCTURE_STARTS |

例如，测试中心区块的装饰只需 3×3 的地形。外围仅保存粗群系或结构索引，按需分配缓冲。阶段成功后再记录完成状态，重复请求不得重复放置。邻区块的写入要有确定的顺序，并在测试中检查跨边界结果。

## 4. 第一个验收用例

先用一条能手算的密度函数贯通配置、采样、流体判定和材质写入。下例采用 26.4.1 `GradientFunction.CODEC` 的字段，仅作为测试输入。

```json
{
  "type": "minecraft:gradient",
  "axis": "y",
  "from_coordinate": -4,
  "to_coordinate": 4,
  "from_value": 1,
  "to_value": -1
}
```

测试区域取 `minY = -16`、`height = 32`，关闭局部含水层，指定全局水位 2，实体材质固定为测试石头。根据 `Aquifer.createDisabled` 和 `FluidStatus.at`，密度大于零时填实体，否则仅在 Y 小于水位时填水。下表是由源码推导的期望值。

| Y | −5 | −4 | −1 | 0 | 1 | 2 | 4 | 5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 密度 | 1 | 1 | 0.25 | 0 | −0.25 | −0.5 | −1 | −1 |
| 材质 | 石 | 石 | 石 | 水 | 水 | 空气 | 空气 | 空气 |

每列应有 16 格石头、2 格水、14 格空气。再把水位改成 0，密度应完全相同，只有 Y = 0、1 的水变为空气。这能直接检查算法与配置是否分离。此用例不依赖真实种子、玩家存档或主世界预设。

## 5. 开发里程碑

按 [开发路线图](roadmap.md) 分四次交付可用能力。阶段编号表示开发顺序，运行时仍按第 3 节的区块依赖执行。

| 阶段 | 模组完成后能做什么 |
| --- | --- |
| 0–2 | 用 Java 或 JSON 定义梯度，在内存生成上面的测试区块。 |
| 3–5 | 按种子采样噪声、密度和三维群系，独立查询任意坐标。 |
| 6–8 | 查询基础列、构建地形、在调用方提供的区域中单独放置地物。 |
| 9–11 | 布局并放置跨区块结构，按需推进到 `FEATURES`，由外部模组验证整条流程。 |

游戏内测试世界是可选的观察手段。所有里程碑都能在不创建游戏世界的情况下验证生成结果。

## 6. 同步内存生成

完整示例见 [外部模组](../../tests/mods/worldgen/WorldgenMod.java)。为每个种子和目标区域创建独立的 `WorldgenPipeline<S,B>`，传入 `MemoryRegion`、粗群系来源、基础地形构建器、雕刻器来源、结构集以及按群系和步骤配置的 `FeatureSorter`。流水线使用细化后的群系替换构建器的群系回调，并在基础密度上叠加薄型结构调整。基础密度不要再次包含同一份结构贡献。

```java
var center = new ChunkScheduler.Chunk(0, 0);
session.request(List.of(center), ChunkScheduler.Stage.TERRAIN);
var terrain = session.terrain(center).orElseThrow();
var updates = terrain.updates();
session.request(List.of(center), ChunkScheduler.Stage.FEATURES);
```

- 坐标为区块坐标。请求装饰时，目标集合外围至少预留一圈可写区块。起点和粗群系从配置计算，无需额外分配 21×21 的方块缓冲。
- 同一批请求按 X、Z 升序去重执行。多次调用按提交顺序执行，邻块装饰仍可能写回已完成的区块。高度图和流体记录保留地形阶段的值。
- 通过 `references` 查询相交结构，`locate` 只搜索已生成的起点。模板处理器收到绝对坐标，返回 null 跳过该方块。方向性方块状态由调用方处理。
- 每个阶段独立提交。异常后重试同一请求即可。调用方应使用确定性的生成回调，执行期间只通过传入的窗口写方块。回调自行产生的外部副作用无法撤销。会话为单线程，结束后释放整个会话。
- `SpawnCandidates` 根据调用方给定的评分和有效性条件筛选候选。实体创建与出生点决策由宿主处理。

## 区域生成诊断

运行 `sh gradlew --offline checkWorldgenRegion`。该任务也随 `checkWorldgenPacks` 执行，报告写入 `build/reports/worldgen/`，与数据包输出分离。

- `heights.csv` 逐列记录绝对 X、Z 和装饰前的地表、海床首个空闲 Y。`surface.png` 和 `floor.png` 从左到右为 X 递增，从上到下为 Z 递增。灰度按整个高度范围归一化。湿地样例的水面平坦，海床有起伏。
- `section.png` 取装饰后的 Z=6 剖面，顶部为最高 Y。浅蓝为空气，蓝色为水，深灰为岩石，金色为标记，棕色为树干。
- `profile.txt` 记录同一会话首次生成和重复请求。调用 `pipeline.profile(chunks, Stage.FEATURES)` 会实际执行请求。每阶段只统计自身回调的次数和纳秒数，整批时间另含校验与调度。资源快照包含缓存区块数、已分配的 16³ 方块段数和 JVM 已用堆字节数。堆差值受 GC 与其他分配影响，不能据此推断常驻内存。普通 `request` 不读取时钟。

种子 123，目标区块 X、Z 均为 -1 到 1，外围一圈供地形与装饰写入。两个会话分别按整批升序和逐块降序执行，逐列比较两种高度并逐格比较最终状态。独立单测覆盖跨界地物向左右邻块写入。若多个回调竞争同一位置或读取先前装饰，分批提交顺序仍可能影响结果。
