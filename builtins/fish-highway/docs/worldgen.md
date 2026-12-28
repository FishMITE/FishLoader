# FishHighway 世界生成底层设计

M2 已通过 R196 专服建档与重开验证，见[实施清单](worldgen-tasks.md)。基线为 FishLoader 4.2.0（`c1762871`）、Java 25、MITE R196。R195 需要独立验证。从[实施方案](worldgen-implementation.md)开始执行，数据格式与故障恢复见[存档与网络规范](worldgen-formats.md)，分工与验收见[实施清单](worldgen-tasks.md)。新接口的类名、方法名、坐标单位和阶段顺序按 [Minecraft 26.4.1 对照表](worldgen-26.4.1.md) 执行。资源格式和默认参数仍为提案。

## 1. 范围

Highway 提供可复用的世界生成与区块运行时。外部 Mod 可通过公开 API 注册自定义维度、提供生成器和数据包，使用自己的方块状态、群系、地物与结构。Highway 负责把生成结果安全地写入游戏世界，保证落盘、同步、光照和渲染一致。

底层实现在 `builtins/fish-highway`，模块外同步更新导出登记和数据生成校验样例。保留 MITE 原有四维度的身份、生成器和行为。未注册扩展时不改变建档选项或默认世界。外部 Mod 自行决定维度组成、迁移内容、玩家出生与重生、传送和玩法。上述策略不属于 Highway 本轮任务或验收条件。文中的高度和样例均用于测试，不是产品预设。

## 2. 已有能力和实际断点

以下链接均指向当前 Highway 源码。检查时要区分生成库、实际游戏接入和客户端显示。

| 环节 | 现状和必须处理的断点 |
| --- | --- |
| 数据包 | [WorldgenPacks](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPacks.java) 已解析噪声、密度、地表、地物、结构和维度。只接受 noise 生成器。session 与 reload 均 允许噪声范围是物理范围的子集。需把外部 Mod 提供的配置绑定到其注册的自定义维度。 |
| 宿主维度 | [Dimensions.open](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/Dimensions.java) 保留主世界并在四个槽后追加新维度。[ProviderMixin](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/dimensions/ProviderMixin.java) 从维度布局读取天光标志。原四维度应保留各自 Provider 实例与身份。 |
| 高度 | `getHeightAccessor()` 表示物理范围，`getHeightAccessorForGeneration()` 表示生成范围。两者均使用 HeightRange，按绝对 Y 判断边界。 |
| 群系 | [BiomeLibrary](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/biome/BiomeLibrary.java) 解码四种群系源，[NoiseBasedChunkGenerator](../src/main/java/net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java) 已通过候选集合绑定 fixed、multi_noise、checkerboard 和 the_end。二维投影按布局指定的 projectionY 采样。刷怪查询优先读取已加载区块的三维群系。 |
| 管线 | [WorldgenPipeline](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/WorldgenPipeline.java) 有结构起点、引用、粗细群系和确定性跨块装饰。finishTarget 与直接 request(FEATURES) 语义有差异。当前 [TerrainCache](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/TerrainCache.java) 保留区段和基础 Result。finishTarget 在合并后按最终状态过滤流体更新。 |
| 写回 | [ChunkAccess](../src/api/java/net/minecraft/world/level/chunk/ChunkAccess.java) 接收方块、结构、延迟操作及实体。M2 尚未接入完整结构起点、引用与计划刻的宿主提交。 |
| 磁盘与网络 | SectionSerialization 校验 Y 为 0..15。[ChunkPalettes](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/ChunkPalettes.java) 使用 16 项数组和 short 掩码。[StateChanges](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/StateChanges.java) 只保留低 8 位 Y，打包位置在编码之前就可能已截断。 |
| 兼容性 | [ChunkMixin](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/runtime/ChunkMixin.java) 的 TerrainPass 接在旧 byte[] 构造器上。扩展路径走空 Chunk，必须明确处理扩展回调。旧 BiomeOreMixin 在装饰结束追加矿石，直接复用可能重矿或漏矿。 |

## 3. 外部 Mod 与 Highway 的接口边界

### 3.1 沿用两条生成途径

自定义维度统一使用 [ChunkGenerator](../src/api/java/net/minecraft/world/level/chunk/ChunkGenerator.java) 和 [ChunkGeneratorFactory](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/ChunkGeneratorFactory.java)。这次改动移除了 4.2.0 生成接口和旧清单格式。模组需要重新编译，并使用新建的自定义维度存档。

| 接入点 | 外部 Mod 提供 | Highway 负责 |
| --- | --- | --- |
| Dimensions.register / Source / ChunkGeneratorFactory | 维度资源键、按档工厂、环境参数 | 校验重复键、保留宿主 ID、稳定分配自定义 ID、按档创建和释放 |
| WorldgenPacks → NoiseBasedChunkGenerator | 数据包、类型注册、状态映射、LevelStem 引用 | 解析与校验、按种子绑定、调度、缓存、输出收集 |
| ChunkGenerator → ChunkGeneratorFactory | 自定义生成算法、合法范围、群系源、方块状态与结构输出 | 统一写入器、坐标转换、提交校验、存盘与同步 |
| 世界查询 | 消费高度、三维群系与结构索引 | 提供不触发额外区块生成的查询，明确未加载状态 |

两种生成器都实现 `buildTerrain(int chunkX, int chunkZ, ChunkAccess<S,T> chunk)`。Highway 在当前线程同步收集结果。26.4.1 的异步参数及阶段调度仍按实施计划推进。

外部模组通过 `Dimensions.register` 提供按存档创建的工厂。参考[专服样例](../src/worldgenHost/java/example/WorldServerRoundTripTest.java)。状态表首项必须为空气，群系映射须覆盖 `possibleBiomes()`。

### 3.2 按档绑定

1. Mod 初始化时注册工厂与类型。按档读取资源，沿用 Dimensions.open 与 DimensionManifest 的存档锁、稳定 ID 和目录机制。配置资源与实际维度注册分离，不能将包内每个 LevelStem 自动注册成新维度。
2. 解析已选资源、条件、标签和依赖，保留包来源、覆盖次序与错误字段路径。开发目录和发布 JAR 都要支持。用真实种子为每个自定义维度绑定独立生成器，配置和缓存不可跨存档共享。
3. 每个维度独立声明物理范围、生成范围、逻辑高度、天光、顶部封闭和环境。生成范围须被物理范围包含，默认两者相同。物理范围决定存储、网络与渲染。内置噪声生成器仅在生成范围填充基础地形，域外默认空气。装饰写入必须遵守声明的边界。
   - `DimensionType.minY()/height()/logicalHeight()/hasSkyLight()/hasCeiling()` 给出维度属性。`LevelHeightAccessor` 描述物理范围。`ChunkGenerator.getMinY()/getGenDepth()/getSeaLevel()` 描述生成器。以 `NoiseSettings.clampToHeightAccessor(chunk.getHeightAccessorForGeneration())` 限制噪声填充范围，绑定时仍拒绝越出物理范围的配置。
   - 高度锚点走 `VerticalAnchor.resolveY(VerticalAnchor.Context)`，上下文由 `VerticalAnchor.Context.from(generator, heightAccessor)` 构造。样板维度物理范围 [0,256)、噪声范围 [0,128) 时，`VerticalAnchor.top()` 解析为 127，物理最高 Y 为 255。装饰按声明的写入范围校验，群系覆盖全部物理段。
4. 在创建区块前校验所有绑定、状态映射、群系集合、排序和可用能力。开发接口返回带维度键、资源键和字段路径的错误。只发布完整快照。失败清理临时资源，保留已有有效数据。
5. 保留维度键、存储版本、范围、生成器标识与配置版本。运行中禁止热切换物理布局。重开时发现不兼容配置或缺失生成器应报告冲突并保护已有区块。退出或重载失败清理对应会话。Highway 不实施内容转换或存量地形改造。

## 4. 生成、提交与查询

按 `ChunkPyramid.GENERATION_PYRAMID` 组织新块，按 `LOADING_PYRAMID` 恢复已保存区块。下列名称为 `ChunkStatus` 常量，阶段任务及直接依赖见[对照表](worldgen-26.4.1.md#生成与加载)。

```text
EMPTY → STRUCTURE_STARTS → STRUCTURE_REFERENCES → NOISE_BIOMES → BIOMES
      → TERRAIN → FEATURES → INITIALIZE_LIGHT → LIGHT → SPAWN → FULL
```

`TERRAIN` 内由 `buildTerrain` 统一处理密度、含水层、地表和雕刻。`FEATURES` 完成装饰和扩展回调后校验目标块，在私有区块上重算受影响列的高度图，再进入光照阶段。`SPAWN` 对应 `spawnOriginalMobs`，只处理生成期生物，允许空操作。`FULL` 在主线程完成发布。加载已完成的区块时不重跑地形、装饰、生成期刷怪或 `TerrainPass`。

### 4.1 高度和存储约定

复用 HeightRange，增加统一的区段坐标转换。宏观坐标用有符号 int，局部坐标只在边界完成校验后提取。所有宿主读写、光照、渲染和网络引用同一计划。经典路径继续使用旧格式。

```text
minSection = level.getMinSectionY()
sectionY   = SectionPos.blockToSectionCoord(y)
index      = level.getSectionIndex(y)
assert index == level.getSectionIndexFromSectionY(sectionY)
localY     = SectionPos.sectionRelative(y)
absoluteY  = SectionPos.sectionToBlockCoord(level.getSectionYFromSectionIndex(index), localY)
```

`LevelHeightAccessor.getMaxY()` 和 `getMaxSectionY()` 均含上界。`HeightRange.endY()` 仍表示排他上界。先用 `isInsideBuildHeight(y)` 验证，再转换索引。测试范围 [-64,320) 有 24 段，绝对段号为 -4..19。Y=-1 对应 index=3、localY=15，Y=0 对应 index=4。空列高度图使用 minY 表示首个可用高度，非空列最高命中方块的 Y 为高度图值减 1，空列需要单独判定。禁止以 -1 表示所有场景的缺失值。区分超界读取、合法空气和区块未加载。写入超界必须明确失败。全局高度采用 16 对齐，除 NoiseSettings 现有限制外，按宿主经过测试的区段数上限校验分配。

审计 Chunk、EmptyChunk、World、ChunkCache、ExtendedBlockStorage、实体分桶、随机刻、计划刻、方块实体、光照待处理队列、碰撞与射线、寻路、地图、天气、刷怪、虚空边界、命令和渲染。R196 的两类待更新光照队列分别以一个字节保存 XZ、一个字节保存 Y，去重表以绝对 Y 索引 65,536 项。扩展路径需同步处理入队、出队、去重和存档。不能只搜索常量 256，也不能批量替换所有 16 或 256，水平列数依旧为 256。

### 4.2 三维群系

- `BiomeSource.collectPossibleBiomes()` 提供候选流，`possibleBiomes()` 返回去重集合。四种源通过 `createResolver(Climate.Sampler)` 或 `createResolverForChunk(...)` 创建 `NoiseBiomeResolver`，禁止在生成器内按具体类型分支枚举。
- `NOISE_BIOMES` 用 `ProtoChunk.fillNoiseBiomesFromNoise` 填充 `NoiseBiomeChunk`。每段 4×4×4 个原始样本，局部索引为 `(qy << 4) | (qz << 2) | qx`。`getNoiseBiome` 取绝对 quart 坐标，在读取原始样本时限制垂直范围。
- `BIOMES` 用 `CachedChunkBiomeResolver` 经 `ChunkAccess.fillBiomes` 和 `LevelChunkSection.fillBiome` 得到每段 16×16×16 个方块位置的最终群系。运行时 `ChunkAccess.getBiome` 直接查最终结果，禁止再经过 `BiomeManager` 缩放。即使区段全部为空气也保留群系。
- **Highway 存储约定。** 保留本提案每段 64 个原始样本的磁盘及网络方案，磁盘存资源键调色板，网络用协商后的编号。与 26.4.1 的最终群系存储差异见[对照表](worldgen-26.4.1.md#两种群系数据)。重建最终群系时需要水平邻块的一圈样本。服务端重开时读取已保存的边缘样本，新块缺失邻居时按冻结快照纯采样，不触发生成。客户端快照包含边缘样本，邻块到达后核对并按需重绘。要求同一位置在生成、重开、客户端完成同步后得到相同结果。
- 刷怪、结构适用条件、洞穴环境、颜色、雾效、温湿度使用三维查询。旧 `byte[]` 和二维接口只作固定高度的兼容投影，缺少一对一 `BiomeGenBase` 时显式映射。26.4.1 的 `getBiomeGenerationSettingsForCarver` 使用 quart Y=0。Highway 将这一行为作为显式兼容策略，另测按高度选取雕刻器的扩展策略。

### 4.3 生成结果与跨块一致性

生成中使用 `ProtoChunk`。只有生成期间可以向 `ChunkAccess` 写入，方法返回或失败即失效。发布后的查询使用只读视图。

| 数据 | 契约 |
| --- | --- |
| 身份 | 会话代号、维度键、生成版本、cx/cz、HeightRange。提交前再次确认目标仍有效。 |
| 方块 | 分段 BlockState 与空气标志，保留宽 ID、metadata 和扩展属性。Writer 接收局部 x/z 与绝对 y。 |
| 群系与高度 | 每段 64 个原始样本，地形构建阶段的高度图仅作中间值。装饰后重算受影响列的地表、海床、阻挡移动和降水高度。 |
| 结构 | 起点唯一键采用维度、结构键、起始区块。记录总包围盒、片段、相交区块引用、池选择及所需持久化信息。 |
| 延迟操作 | 方块实体数据、战利品表与种子、实体生成、流体和方块计划刻、需后处理的位置。每项有目标位置与稳定身份，避免重试后重放。 |

1. 沿用 finishTarget 的目标区块归属原则。每个装饰源只读确定的基础地形快照和自身变更，在绝对来源顺序下合并。所有落入目标区块的方块、箱子、实体和计划刻一起裁剪。已存在的玩家区块永不作为装饰写入目标。
2. 保留 ChunkScheduler 的阶段依赖。当前结构搜索半径为 8 个区块，地物写入半径为 1 个区块。给结构池和大型地物增加最大伸展范围校验，超出支持窗口的配置应在加载时报告，或先扩大依赖窗口并证明顺序一致。禁止静默截断。
3. 同一版本固定随机算法、用途、盐、排序和调用次序。不同维度独立实例，相同 ID 的跨维度结构必须有明确适用集合。现有 Snapshot 向每个 pipeline 传全部结构集合，应在计划编译时过滤，防止相同群系标签导致跨维度串生。可编辑列表保持声明顺序，排序集合按稳定资源键处理。
4. TerrainCache 热命中必须恢复需要的地形阶段输出，特别是 FluidUpdate，或确定性地重新推导。装饰覆盖原流体后按最终状态过滤。缓存按会话和维度隔离，按字节和条目双重限制。先保证同步路径，再将无 World 引用的计算送到有界工作池。现有 synchronized generate 与单线程所有权校验不能直接删除。
5. 主线程在私有 Chunk 上写入方块、群系和高度图，准备方块实体及结构索引，完成必要光照后发布。实体、计划刻与依赖世界的回调在可用阶段按唯一键执行并记录。取消或失败时禁止发布半成品，不可重复 populate。经典 TerrainPass 保留原入口。扩展路径在装饰后、最终高度图和光照前调用一次，按新范围校验，禁止回调加载邻块。
6. 结构定位先查磁盘与内存索引，再按 placement 枚举候选并用相同的种子和地形判定验证。支持有界半径、稳定距离排序、并列规则、超时和取消，避免生成沿途完整区块。新入口统一为 `ChunkGenerator.findNearestMapStructure`，旧 `IChunkProvider.findClosestStructure` 委托同一查询。升级后已生成区域以持久化结果为准。

### 4.4 磁盘、光照、网络和渲染

**磁盘。** 读路径使用 `SerializableChunkData.parse → read`，写路径使用 `copyOf → write`。区域文件读流时就区分缺失和损坏，写入时检查压缩体长度并跟踪异步失败。未扩展的维度保持原 Anvil 与 SectionSerialization 读写。使用扩展格式的维度在同一维度目录内使用有版本标记的 Level 扩展与明确的区段列表，使用有符号 int 的绝对 sectionY，物理范围独立记录。新分支必须在旧版按 Y 建数组、检查 Sections 和重生成回退之前分流。复用现有宽方块、扩展状态、注册表映射、附件和校验机制。保留实体、TileEntities、计划刻、结构、地表数据、光照、群系及 MITE 校验语义。测试区块压缩后超出旧区域文件单条容量的行为，先明确拒绝超限写入并保留旧记录，扩展存储需要独立设计。缺失区块、损坏区块和未知版本严格区分。后两者必须中止加载并保全原文件。

**光照。** `initializeLight` 和 `lightChunk` 分别负责初始化和传播。物理高度决定光照区段，hasSkyLight 决定是否有天光层，hasCeiling 决定顶部封闭规则。以真实遮挡和最终方块状态初始化。支持空段透光、负高度传播、跨段和跨块增减光、发光流体更新。邻块未到达时记录待修复边，邻块可用时双向补算。避免为补光递归加载邻块。无天光维度禁止把缺层解释成满天光。区分可重算的缓存和必须持久化的待处理边界。

**网络。** 未扩展的维度保留旧编码。使用扩展格式的维度通过已有 Highway 网络能力协商一个有版本的扩展协议。复用已有握手和 payload 入口，校验会话、维度表、范围、群系编号与方块状态映射后再接收扩展区块。未支持该能力的客户端在进入世界前明确拒绝。客户端世界切换或重连时更换会话代号，丢弃迟到数据。集成服也覆盖相同契约。

- 完整区块携带有界区段列表、绝对段号、方块状态、天光和方块光、群系、必要高度图。明确空段与沿用旧值的区别。大包分片需限制压缩前后长度、并发重组数量、超时和内存。整包通过校验再更新世界。
- 增量按区段分组，采用 `SectionPos.sectionRelativePos` 的 12 位编码 `(localX << 8) | (localZ << 4) | localY`。该位序与区段调色板索引不同。在 R196 的 `PlayerInstance.flagChunkForUpdate` 压缩为 short 前分流，按 `ChunkHolder.blockChanged` 的方式收集。按玩家和区块保证完整包先于增量，检测缺序后重新请求完整快照。卸载后清除待应用数据。
- 审计旧 51/56 完整与批量、52/97 多块、53 单块、方块实体、破坏与放置请求、右键、音效、粒子、爆炸、挖掘进度等含 Y 的区块交互入口。两端都要检查高度和目标所属维度。扩展路径只能有一个生效的区块数据来源，禁止旧包再写一次。

**客户端。** 在 Highway 的客户端 Mixin 中处理 RenderGlobal、WorldRenderer、ChunkCache、视锥、垂直剔除、网格重建、区块卸载与天气着色。网格索引用相对段，渲染位置用绝对方块坐标。相邻段脏标记须覆盖负高度和顶部。服务端入口禁止链接客户端类。分别验证基础 OpenGL、Vulkan 和已装可选地形加速器的路径。若第三方渲染器固定 16 段，在 Highway 范围内使用已有可用的兼容路径，无法兼容时明确报告受影响组合，不能宣称全部通过。

## 5. 可扩展性和交付判定

- 类型扩展覆盖密度函数、群系源、材料条件、雕刻器、地物、位置修饰器、结构处理器、放置策略和区块生成器。对每类列出已有注册点、缺少的入口、冻结时机、编解码约束与错误路径。由测试夹具提供最小自定义类型，生产资源中不加入迁移内容。
- 外部调用方仅依赖发布物的公开 API 即可创建测试维度、提交区块、查询三维群系和结构。验证无扩展、单一扩展、多个不同高度的维度并存以及不同 Mod 键冲突。原版维度保留宿主格式，自定义维度只接受 v3 清单。
- 对相同种子与配置比较顺序生成、随机顺序、缓存命中、卸载重开和不同并行度的结果。记录冷暖耗时分位数、主线程提交耗时、内存、缓存、网络字节和磁盘占用。优先保证结果一致，再引入有界调度、去重、取消和背压。
- 实际验收同时需要发行物 API 测试、真实服务端区块读写、客户端同步和可视化检查。仅通过 MemoryRegion 测试不能证明宿主接入完成。详见 [实施清单](worldgen-tasks.md)。
