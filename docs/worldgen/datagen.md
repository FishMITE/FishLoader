# 11A–C 数据生成

通用模组内容见[语言、标签、配方、战利品、模型、进度和声音](../datagen/README.md)，后续计划见[阶段 16–21](../datagen/roadmap.md)。下文记录当前可用功能。

在 FishLoader 仓库根目录使用 JDK 25 运行。示例在 [ExampleData](../../src/datagen/java/example/ExampleData.java)，只编译进独立的 datagen 源集。无需启动游戏或创建世界。

```sh
sh gradlew runData
sh gradlew checkGeneratedResources
sh gradlew runServerData -PdataMod=example
sh gradlew runClientData -PdataOutput=build/generated/datagen
```

默认写到 `build/generated/datagen`，服务端示例为 `data/example/links/alias.json`，客户端示例为 `assets/example/lang/en_us.json`。校验任务重新计算期望输出，发现差异就失败，不会先生成。CI 校验已提交的资源时，用 `-PdataOutput=src/generated/resources` 指向对应目录。示例输出不会自动打进发行包。

## 接入

1. 在开发源集实现 `org.moddedmite.fishloader.builtin.datagen.game.DataEntrypoint`。在 `src/datagen/resources/META-INF/services/` 下以接口全名建立文件，每行写一个实现类全名。每个模组 ID 对应一个实现。外部项目需将实现、服务文件、FishLoader all.jar 和 fastutil 放入独立 Java 进程的类路径。
2. 在 `bootstrap` 中调用 `RegistrySetBuilder.add`。当前每种注册表只声明一次。通过 `ctx.lookup(type).getOrThrow(key)` 保留前向引用，绑定后才可读取值。构建结束后冻结并绑定空标签。通过 `lookup.jsonOps()` 配合现有 Highway Codec 编码引用。
3. 重写 `gatherData(GatherDataEvent.Server)` 或客户端重载，调用 `event.createProvider`。事件由独立入口直接分派，不依赖 NeoForge 事件总线。筛选模组时仍构建全部已发现入口的注册表，只运行所选模组的提供器。
4. 使用 `DataProvider.saveStable` 或 `CachedOutput.writeIfNeeded`，返回覆盖全部写入的 future。需要校验的文件在 `event.getGenerator().getExistingFileHelper().require(relativePath)` 声明。支持本轮待生成文件和 `-PdataExisting=src/main/resources` 指定的资源根。不会自动分析任意 JSON 引用。
5. 独立运行入口为同包的 `DataMain`，接受 `--output`、`--mod`、`--existing`（可重复）、`--server`、`--client`、`--all`、`--validate`。仓库任务定义见 [datagen.gradle](../../gradle/datagen.gradle)。

## 缓存与边界

输出目录旁的隐藏文件 `.<目录名>.datagen-cache` 记录提供器、内容摘要和相对路径。名称以模组、侧和提供器名称区分。本轮参与的提供器不再输出的旧文件会清理。已移除的整个提供器不会触发清理，可保留同名空提供器运行一次。缺少缓存时不会覆盖不同内容的现有文件。

写入前在内存汇总并校验，提交时逐文件原子替换，遇到 I/O 异常尝试恢复旧内容。同一输出目录请串行运行，不保证进程被强制终止时整批原子性。当前提供 NeoForge 风格的部分 API。

## 11D–E 世界生成资源

运行 `sh gradlew checkWorldgenPacks`。任务使用独立的 `build/worldgen-pack-test` 目录，从 [Java 注册示例](../../src/datagen/java/example/WorldgenData.java) 导出数据，再启动独立进程[加载并生成内存区块](../../src/datagen/java/example/VerifyWorldgen.java)。测试检查地形分界、地物、结构模板替换、覆盖优先级、旧快照隔离和缺失引用回滚。普通 `runData` 也输出这组示例。

`DatapackBuiltinEntriesProvider` 使用冻结的 HolderLookup 和 RegistryOps 编码选定命名空间。生成端和读取端共享 `WorldgenRegistries` 的资源键与 Codec。下表给出 `data/<namespace>/worldgen/` 下的当前支持范围。部分字段使用 FishLoader 简化格式，未识别的额外字段可能被忽略。

| 目录 | 支持范围 |
|---|---|
| noise、density_function | NormalNoise 和现有密度图，保留内联节点与命名引用 |
| noise_settings | noise 高度范围、sea_level 和 noise_router 八个通道，以及下文 11F 的三个可选字段 |
| biome、multi_noise_biome_source_parameter_list | 按步骤排列的地物引用和多噪声参数。群系来源由宿主选择 |
| feature、placed_feature | simple_block、replace_single_block、ore、tree。放置支持 count、in_square、rarity_filter、random_chance、height_range、block_predicate_filter、fish:offset |
| fish_template | Fish JSON 模板，含 blocks 和可选 connectors，同名资源覆盖宿主模板 |
| template_pool、processor_list | templates 列表、可选 fallback，按顺序应用 from/to 方块替换 |
| structure、structure_set | start_pool、processors、size、step，带权选项及原点、线性或三角随机网格、同心环。起点取区块中心基础列，最多 256 个部件 |

在宿主中创建 `WorldgenPacks<S>`，提供方块状态解析器、每次重载新建 DensityTypes 的工厂和可选模板映射。调用 `reload(seed, algorithm, roots)`，roots 为含 data 子目录的目录列表，后面的同名资源优先。仅在解析与绑定成功后替换 current。并发读取可继续使用旧快照，已有流水线不会自动切换。创建新流水线时使用同一快照的 settings、biomes、structures、features 和同一种子。

原始定义通过 snapshot.lookup() 和 WorldgenRegistries 的键访问。已编译密度通过 snapshot.densities() 查询。模板连接器的池名使用带命名空间的完整标识。宿主提供调色板、群系查询和熔岩高度，主动触发重载。尚未接入游戏资源包事件、压缩包发现或完整原版格式。

## 11G 地物和结构

示例使用 Fish 简化字段。树的 trunk、foliage、可选 roots 和单方块的 state 可写状态标识或由 state、weight 组成的加权数组。矿脉指定 target、state、air、size 和可选 discard_chance_on_air_exposure。高度 height 接受单个垂直锚点，或带 min_inclusive、max_inclusive 的 uniform、trapezoid、biased_to_bottom、very_biased_to_bottom。方块过滤器按 state 精确匹配。

模板方块写 x、y、z、state，连接点写 x、y、z、face、name，向外扩展时另写 pool 和 target。face 从 0 到 5 依次为北、东、南、西、上、下。垂直连接要求上下相对，绕 Y 轴随机选择初始角度，碰撞时尝试其余方向。当前没有对齐朝向约束。示例的 post 向上连接 cap，两段均经过 paint 处理器。

## 外部模组开发

[Fish Loom 的 runData 接入方案](loom-datagen.md) 已支持独立模组源集和自动打包，需要本地更新后的插件及声明 datagen 协议 1 的 Loader。当前仓库任务仍由 gradle/datagen.gradle 提供。

## 11F-1 至 11F-3 地形配置

运行 runData 后查看 data/example/worldgen/noise_settings/wet.json。通过 snapshot.settings(id).builder(palette, biomes, lavaLevel) 创建地形执行器，biomes 返回群系 Identifier。每次调用独立创建含水层，调色板还负责空气、熔岩、未匹配时的岩石和方块性质。示例 test 保留三参数 Settings 构造方式。

- default_fluid 接受状态 ID 或仅含 Name 的对象，缺省使用调色板 water。暂不支持 Properties。
- aquifers 缺省使用全局流体。启用时 surface_level、barrier、fluid_level_floodedness、fluid_level_spread、lava、exclusion 均为密度表达式或引用。
- material_rule 支持内联 block、sequence、condition、ore_vein。条件支持 biome 的 ID 数组、vertical_gradient、steep 和扩展 fish:dry。独立命名材质资源与标签尚未接入。

checkWorldgenPacks 对 wet 检查相反顺序生成的两个相邻区块、流体更新、状态和错误配置回滚。示例中矿脉概率设为 1 以稳定验证材质分派，不代表实际矿石分布。

## 11F-4 雕刻器

在 worldgen/carver 下定义 cave 或 canyon，群系的 carvers 数组按顺序引用这些资源。省略数组时不雕刻。把 snapshot.carvers(source) 传给 WorldgenPipeline，source 与流水线共用同一 NoiseBiomeResolver。每个来源区块在四分之一尺度坐标 (chunkX × 4, 0, chunkZ × 4) 选择群系，索引参与随机种子计算。

当前接入的是简化几何算法，支持常数 probability、已有高度提供器 y。cave 支持 count（0 至 256）、vertical_radius_multiplier、floor_level。canyon 的 shape 支持 thickness、y_scale、width_smoothness、distance_factor（大于 0 且不超过 1，按 112 步折算）。其他形状字段及数字分布提供器尚未接入，未知字段在重载时拒绝。

示例 example:karst 依次引用 cave 和 canyon。验收用固定种子让来源块 (-1,0) 的雕刻穿过与 (0,0) 的边界，检查掩码、不可雕刻材质和缺失引用回滚。原有 example:plain 不启用雕刻。

## 11F-5 从快照创建流水线

```java
var pipeline = snapshot.pipeline(settingsId, biomeSourceJson, region, palette, lavaLevel);
pipeline.request(List.of(new ChunkScheduler.Chunk(0, 0)), ChunkScheduler.Stage.FEATURES);
```

region 的高度范围必须与配置一致，推进 FEATURES 时需要一圈可写邻块。群系来源由宿主用 JSON 指定。流水线从当前快照获取种子、气候采样器、材质、含水层、雕刻器、结构及地物。每次调用创建独立执行器。重载只改变后续取得的快照，旧会话继续使用原配置。

PackCheck 用 wet 与固定 karst 群系推进九块地形和中心装饰，检查底层保护、被水填充的洞穴和水面。VerifyWorldgen 先创建旧会话，只覆盖 sea_level 从 7 到 10，运行新会话后再运行旧会话，分别检查两条水线。旧 test 示例仍验收结构与地物。

## 12A 自定义材质条件

参考 [AtHeight.java](../../src/datagen/java/example/AtHeight.java)。模组实现 `net.minecraft.world.level.levelgen.material.condition.MaterialCondition`，让 `codec()` 返回注册时使用的同一个静态 MapCodec。加载资源时调用一次 `compile()`，返回的谓词逐格读取 MaterialRules.Context。这里使用 Fish 的上下文接口，尚未支持命名条件引用。

在普通模组中把条件类和注册方法放在 main 源集，使 Datagen 和运行时都能访问。仓库测试通过 compileWorldgenMod 显式复用示例源码。两端分别创建 MaterialConditionTypes，调用相同的注册方法。类型表按实例隔离，禁止覆盖内置 ID、重复 ID 或给同一个 Codec 设置别名。

- Datagen 调用 `AtHeight.types().freeze().encodeStart(JsonOps.INSTANCE,new AtHeight(1)).getOrThrow()`，将结果放入 condition 的 if_true。该 Codec 仅分派自定义类型，内置条件沿用原有解析逻辑。
- 运行时调用 `new WorldgenPacks<>(states::get,DensityTypes::new,Map.of(),AtHeight.types())`，第三个参数为外部模板表。构造时冻结类型表。重载遇到未知类型时保留上一份快照。
- 运行 checkWorldgenPacks 时，wet 的 Y=0 由 vertical_gradient 标记，Y=1 由 example:at_height 标记，plain 的 Y=2、3 仍为矿层。测试还会替换类型 ID 检查失败回滚。

## 12B 自定义地物

[Pillar.java](../../src/datagen/java/example/Pillar.java) 实现 `FeatureTypes.Definition<String>`。MapCodec 读写方块 ID 和高度，重载时 compile 解析状态并返回 `Feature<String>`。示例先检查柱体两端均可写，再写入整根木柱。

1. 在模组公共源码中用 `new FeatureTypes<String>().register(id,CODEC)` 注册。类型表沿用 12A 的冻结与冲突检查，四种内置地物 ID 保留。
2. Datagen 用 `Pillar.types().freeze().encodeStart(JsonOps.INSTANCE,new Pillar(id("log"),3))` 编码，将结果包装为 Node 注册到 FEATURE。PLACED 引用该资源，群系再引用 PLACED。
3. 运行时将 `Pillar.types()` 作为 WorldgenPacks 的第五个参数。原有构造器默认使用空的自定义地物表。未知类型、错误高度或缺失方块会中止重载。

示例将木柱放在 karst 的第二个装饰步骤。每一步的地物索引跨群系分配并参与随机种子计算，插入第一步会改变 plain 已有矿团的分布。独立步骤保留了原区块回归值。检查点为 (3,12,6) 到 (3,14,6)，上下各一格为空气。

## 12C 自定义放置修饰器

[SymmetricPair.java](../../src/datagen/java/example/SymmetricPair.java) 实现 `PlacementModifierTypes.Definition<String>`，用静态 MapCodec 注册 `example:symmetric_pair`。distance 允许 1 到 8。Datagen 将编码结果作为 Node 加入 Placement 的列表，运行时把 SymmetricPair.types() 作为 WorldgenPacks 的第六个参数。省略时只支持内置修饰器。构造时冻结，重载时 compile 可通过传入的函数解析状态 ID。

FeaturePlacer 依次执行 fish:offset、对称分点、空气过滤。分点修饰器先向西再向东发出候选位置，后续步骤按发出顺序逐个处理。karst 示例在 (3,12,6) 和 (7,12,6) 各生成三格木柱，中心 (5,12,6) 保持为空。checkWorldgenPacks 还会覆盖未知类型和非法间距，验证重载失败时保留原快照。

## 12D 自定义结构处理器

[PaintAbove.java](../../src/datagen/java/example/PaintAbove.java) 实现 `StructureProcessorTypes.Definition<String>`，用静态 MapCodec 注册 `example:paint_above`。Datagen 用冻结后的 Codec 编码，将结果包装为 CustomProcessor(Node) 加入 PROCESSORS。运行时将 PaintAbove.types() 作为 WorldgenPacks 的第七个参数。重载时 compile 解析状态 ID，返回 StructureTemplate.Processor。回调接收绝对坐标和上一步的输出状态，返回 null 可跳过该方块并停止后续处理。

PROCESSORS 的元素类型从 Replacement 扩为 ProcessorEntry。已有 JSON 中不带 processor_type 的 from/to 规则仍按旧逻辑解析。Java 调用方如果显式声明 List<Replacement>，传入时需改成 List<ProcessorEntry>。含 processor_type 的条目始终按注册类型解码，未知类型会导致重载失败。

示例 paint 先将 rock 换成 log，再把绝对高度不低于 min_y 的 log 换成 marker。checkWorldgenPacks 将 min_y 从 4 改为 5，检查新快照下层为 log、上层为 marker，旧快照两层仍为 marker。还会检查类型、方块 ID 和阈值错误时的回滚。

## 13 通用生成组件

示例在 `src/datagen/java/example/WorldgenData.java`。运行 `sh gradlew --offline checkWorldgenPacks` 可以检查目录加载、装饰、模板覆盖和失败回滚。

- **13A** 方块提供器接受 ID、无属性的 Name 对象、旧的 state/weight 数组，以及 simple（state）、weighted（entries 内写 data 和 weight）、rule_based（rules 内按序写 if_true 和 then，可选 fallback）。嵌套规则没有结果时继续尝试下一条。调用规则提供器时需传入 RegionView。block_predicate_filter 可写 predicate，也保留 state 简写。支持 true、matching_blocks、inside_world_bounds、height_range、not、all_of、any_of。边界判断只检查宿主高度。offset 为三个 -16 到 16 的整数。宿主用状态相等性判断方块，暂不解析标签和属性。
- **13B** tree 的 trunk_placer 支持 straight_trunk_placer，使用 base_height、height_rand_a、height_rand_b。foliage_placer 支持 fish:rounded 的 radius 和 height。trunk_provider、foliage_provider、基底单格 roots 都可组合上面的提供器。decorators 中的 fish:offset_block 按相对树基的 x、y、z 检查 predicate，命中后放置 state。保留旧树配置和零随机范围时的随机序列。树冠、单格根和装饰器属于 Fish 简化实现。
- **13C** template_pool 的 elements 支持 weight 1 到 150 的刚性 single_pool_element。使用 location 引用模板，projection 写 rigid，省略元素内部 processors。总权重上限 4096，编译时按权重重复候选，导出时每个候选权重为 1。旧 templates 数组仍可读取。结构级处理器 block_ignore 按 blocks 列表跳过写入，保留地形原有状态。
- **13D** structure 的 terrain_adaptation 默认 none。beard_thin 将部件底面与连接点传给现有 Beardifier，在填充区块前修正密度。暂未实现其他地形适配模式。
- **13E** 支持 `data/<namespace>/structure/<path>.nbt` 的 gzip Java 结构模板。读取 size、palette 中的 Name、blocks 中的 pos 和 state，使用宿主提供的状态解析器。仅支持 int、string、list、compound，解压上限 8 MiB，嵌套上限 32，最多 50 万个标签。暂不支持多调色板、属性、实体、方块实体、NBT 拼图连接器或数据版本转换。碰撞范围按实际方块计算。同一包内与 fish_template 同名会报错，跨包以后加载的为准。NBT 直接参与结构编译，不写入 JSON 注册表。
