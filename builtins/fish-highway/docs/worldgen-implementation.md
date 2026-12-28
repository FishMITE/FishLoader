# FishHighway 世界生成实施方案

**M2 已通过 R196 专服建档与重开验证。** [验证记录](worldgen-tasks.md#m1-验证记录)列出覆盖范围。T02 的 R195 部分仍缺映射。 基线为 FishLoader 4.2.0（`c1762871`）、Java 25、MITE R196。R195 单独核验。本文规定先做什么、每一步改在哪里、如何判定可以进入下一步。第一条可交付路径是一个外部测试 Mod 在真实服务端生成负高度区块，修改、保存、卸载、重开后仍能逐点读回。

| 要解决的问题 | 阅读入口 |
| --- | --- |
| 哪些行为必须保留，哪些工作归外部 Mod | [总体设计](worldgen.md) |
| 上游类名、签名、阶段依赖和坐标单位 | [Minecraft 26.4.1 对照表](worldgen-26.4.1.md) |
| 按什么顺序落地，什么时候可以接入真实世界 | 本文 |
| 哪些数据必须存盘，客户端收到什么，失败怎样恢复 | [存档和网络规范](worldgen-formats.md) |
| 分派、场景编号、执行命令和验收记录 | [实施清单](worldgen-tasks.md) |

文中目标方法沿用 26.4.1 名称。标为 Highway 的类型、格式、上限和错误处理是本轮设计决定。所有生产代码和测试夹具放在 `builtins/fish-highway`。不改变原四维度生成器、建档选项、出生与传送策略，不引入正式测试维度或高版本内容包。

## 交付顺序

先用最小生成器验证宿主读写。数据包、结构与渲染可分开开发，集成时依次通过下表。任何阶段的测试维度均须由夹具显式注册。

| 批次 | 依赖与工作包 | 交付物 | 合并前能观察到的结果 |
| --- | --- | --- | --- |
| M0 基线 | A0、C0、D0，L 先提供摘要工具 | API 编译样例、独立 JAR 调用方、宿主审计、经典档副本 | 旧档无扩展写入，能重现旧坐标截断与损坏读流行为 |
| M1 纯计算 | B0、B1、D1、I 的类型冻结，依赖 A0 | 四种群系源、双范围、私有 ProtoChunk、统一结果收集 | 两条生成途径在内存夹具通过，冷暖缓存摘要相同 |
| M2 宿主 | A1、C1、F、E，依赖 M0 和 M1 的写入契约 | 维度绑定、区段、光照、受保护读写 | 固定标记块经真实 WorldServer 重开，损坏块不会进入生成器 |
| M3 完整生成 | B1、D1、I、J，依赖 M1 和 M2 | 噪声维度、结构与模板、地物、延迟操作和定位 | 玩家改动保留，结构跨边界，重开无重复，定位不生成沿途区块 |
| M4 两端（R196 已验收） | G、H，依赖 M2 的布局、M3 的结果 | 协商、快照、增量和交互、客户端网格 | 两名客户端一致，迟到数据被丢弃，原版维度切回正常 |
| M5 发布 | L、P、Q，依赖全部同步路径 | 有界调度、故障矩阵、发行物回归 | 不同请求顺序和并发度结果一致，列明每种运行组合的实测状态 |

M1 的群系与缓存修复可以独立合并。M2 前不放开真实扩展档写入。M4 前仅允许测试工具连接扩展维度。经典维度每批跑回归。无扩展时不得创建清单、开启额外生成任务、发送扩展区块或改变旧存储格式。

## M0 先固定接口和类加载边界

### 文件归属

下列路径均相对模块根目录。`org.moddedmite.fishloader.builtin` 在下表中缩写为 `builtin`。

| 位置 | 修改范围 |
| --- | --- |
| API · `net.minecraft.world.level`、`net.minecraft.world.ticks` | LevelHeightAccessor、TickContainerAccess |
| API · `net.minecraft.world.level.chunk` | ChunkGenerator、ChunkAccess |
| 游戏 · `net.minecraft.world.level.levelgen.structure` | StructureStart 负责结构放置 |
| 游戏 · `net.minecraft.world.level.biome`、`net.minecraft.world.level.chunk.storage` | NoiseBiomeChunk 限制采样高度，SerializableChunkData 读写区块 |
| 游戏 · `net.minecraft.world.level.levelgen` 下的 `feature`、`placement`、`structure.templatesystem` | FeatureTypes、PlacementModifierTypes、StructureProcessorTypes |
| 游戏 · `net.minecraft.world.level.chunk`、`net.minecraft.world.level.chunk.status` | ProtoChunk 及独立的 ChunkStatus、ChunkStep、ChunkPyramid、ChunkStatusTasks |
| 游戏 · `net.minecraft.server.level`、`net.minecraft.world.level.lighting` | WorldGenRegion、LevelLightEngine |
| `builtin.highway.api.worldgen` | ChunkView、HeightRange、GenerationRegion、RegionView、BiomeEdits、StructureIndex 及结构传输对象 StructureStartData |
| `builtin.highway.game.chunk` | ExtendedChunk 与 WideSection 管理宿主区块的扩展存储 |
| `builtin.highway.game.worldgen` | WorldgenPacks 与注册入口。子包 scheduler 管理调度、窗口和缓存，terrain 管理 TerrainPass，biome、density、structure、modifier、spawn 分别处理群系、密度、结构、修改器和刷怪 |
| `builtin.highway.game.resources`、`builtin.highway.game.reload` | HighwayResourceManager 读取资源，HighwayTags 将有序定义交给 net.minecraft.tags.TagLoader 解析。HighwayResourceReload 协调快照发布和同步 |
| `builtin.highway.api.dimensions`、`builtin.highway.game.dimensions` | DimensionManifest、DimensionEnvironment 属于 API，生成器绑定、登录和传送由游戏层管理 |
| `builtin.highway.game.serialization` | ExtendedChunkLoader、受限 NBT、旧版方块映射与区域文件保护 |
| `builtin.highway.game.datagen`、`builtin.highway.game.events` | 数据生成服务入口、事件注册与 MITE 特有事件 |
| `builtin.highway.game.mixin` 与 `src/main/resources/fish.highway.mixins.json` | R195/R196 注入点按描述符登记。客户端类只列在客户端分组，A1 统一整合 |
| `src/test/java`、`src/test/resources` 与模块 `build.gradle` | 纯计算、协议、发布物编译和真实进程夹具分离，输出写入 Gradle 分配的构建目录 |

[位置检查](../../../src/builtinTools/java/org/moddedmite/fishloader/builtin/BuiltinBoundaries.java)按模块前缀、源码集和[导出类族](../../../src/main/java/org/moddedmite/fishloader/builtin/BuiltinExports.java)验证。新增的 `net.minecraft.*` 类需要登记。Highway 自有类型按源码集归入 `builtin.highway.api.*` 或 `builtin.highway.game.*`，再按职责分包。模块内新类沿用上游简单类名和方法名，包路径按上表落位。在现有 `net.minecraft.*` 类上能添加的同名方法直接保留所属类。完整限定名存在差异时列入 A0 对照记录，不借用旧类白名单，也不向父加载器暴露 World、Chunk 或客户端类。

### 生成入口

以下为当前 Highway 接口摘要。省略包名和方法体。方块状态 `S`、逻辑群系键 `B`、序列化标签 `T` 在游戏桥接层绑定，公共接口不引用宿主 NBT 类。

```text
LevelHeightAccessor
  int getMinY(), getHeight(), getMaxY(), getSectionsCount()
  int getMinSectionY(), getMaxSectionY(), getSectionIndex(int blockY)
  int getSectionIndexFromSectionY(int sectionY), getSectionYFromSectionIndex(int index)
  boolean isInsideBuildHeight(int blockY), isOutsideBuildHeight(int blockY)

ChunkGenerator<S,B,T>
  HeightRange getHeightAccessor()
  Set<B> possibleBiomes()
  HeightRange getHeightAccessorForGeneration()
  B getNoiseBiome(int quartX, int quartY, int quartZ)
  void buildTerrain(int chunkX, int chunkZ, ChunkAccess<S,T> chunk)

ChunkAccess<S,T>
  void setBlockState(int localX, int blockY, int localZ, S state)
  void addStructureBounds(String key, int[] boxes)
  void setBlockEntityNbt(T tag), addEntity(T tag)
  void markPosForPostProcessing(int localX, int blockY, int localZ)
  void setStartForStructure(StructureStartData start)
  void addReferenceForStructure(String key, int startChunkX, int startChunkZ)
  TickContainerAccess getBlockTicks(), getFluidTicks()
```

- `getHeightAccessor()` 给出物理高度，`getHeightAccessorForGeneration()` 给出允许写入的范围。生成器的 getMinY 和 getGenDepth 按后者计算。
- `possibleBiomes()` 声明候选集合，`getNoiseBiome` 接收绝对 quart 坐标。二维投影只用于宿主列查询。
- `ChunkAccess.setBlockState` 使用局部 X/Z 和绝对 Y。写入器按物理段从绑定的纯采样器收集原始群系，生成器通过 `getNoiseBiome` 提供完整样本。标签坐标和结构包围盒为绝对坐标。标签先复制再校验，跨区块条目必须按归属分发。`TickContainerAccess.schedule` 接收种类键、绝对位置、延迟、优先级和稳定顺序。新结构起点值类型承载[存储规范](worldgen-formats.md)中的起点字段。
- `ChunkGeneratorFactory` 接收布局、种子绑定器、群系映射和状态表。工厂在创建 Provider 之前提供布局。
- 查询通过按档视图提供 `getChunkNow`，已加载视图提供 `getBlockState`、`getBiome`、`getHeight` 和结构查询。Highway 在查询外层区分 `AVAILABLE`、`UNLOADED`、`OUT_OF_HEIGHT`、`UNSUPPORTED`。空气属于 AVAILABLE，旧二维来源请求精确三维值返回 UNSUPPORTED。关档后旧视图失效。
- 通过开发目录、普通 JAR、合并 JAR 编译并运行 GeneratorCaller，检查旧生成接口已经移除。

## M1 生成管线

### 数据包与群系

1. 在 `BiomeLibrary` 增加返回 `BiomeSource` 的解码入口。保留 `decode(JsonObject, Climate.Sampler)`，委托新入口的 `createResolver`。固定、棋盘、多噪声、末地四种源均能先枚举候选再创建采样器。`the_end` 校验全部五个键，覆盖负坐标和岛屿判定边界。
2. `WorldgenPacks.Session.load` 的 validate 回调在发布前完成引用、条件、标签、地物顺序、结构范围、状态和群系映射验证。保留 `Loaded.history` 的资源来源与覆盖顺序。开发目录与 JAR 使用同一优先级。每个维度有独立的候选会话，全部成功后才替换按档视图。失败时关闭所有候选会话，不能在正在服务的会话上依次调用 load。
3. 为 `Snapshot.pipeline` 提供带维度键和布局的重载。物理区段负责群系、储存和运行时读写。噪声、地表、雕刻、基础列和高度锚点按生成范围计算。域外基础地形为空气，域外群系仍要采样。装饰默认允许范围为生成范围，放宽时需显式声明且落在物理范围内。跨高度边界的模板在选址时整件拒绝或按声明的裁剪策略处理。
4. `NoiseBiomeChunk.getNoiseBiome` 先将绝对 quart Y 限制在 `[minSection*4,(maxSection+1)*4)`，再取相对段与局部坐标。`CachedChunkBiomeResolver` 为每个区段生成最终查询结果。对照逐点 `BiomeManager.getBiome`，两者使用同一个混淆种子与同一圈原始样本。旧二维投影高度必须位于物理范围内。
5. `Snapshot.carvers` 默认兼容上游的 quart Y=0 选择。可选分层策略逐段取中心 quart，按声明顺序去重雕刻器，以稳定种子生成并把掩码限制在适用段，避免同一洞穴按段重新抽样。配置和算法版本进入生成摘要。

### 两条生成途径只提交一次

```text
收到请求 → 读取会话、布局和目标区块身份 → 查已发布块和同一请求
  有待写快照 → 从最新快照恢复
  有磁盘记录 → 验证后走 LOADING_PYRAMID
  确实缺失   → 新建私有 ProtoChunk
      数据包 → GENERATION_PYRAMID 的结构、群系、地形、装饰
      自定义 → 受控 writer 收集一次完整目标输出，验证后标记已供给的阶段
  损坏或未知 → 停止并保全原记录
新块完成 FEATURES → 主线程 TerrainPass → 校验最终状态及延迟操作
新块与加载块汇合 → 高度图与光照 → SPAWN 或透传 → 主线程 FULL
```

新自定义生成器若提供完整地形和装饰，适配器不得再跑内置装饰、矿石追加或 populate。`TerrainPass` 仅在新块上调用一次，放在装饰后、最终高度图前。已有回调持有 World，只允许主线程调用。对同一任务的递归取块和回调加载邻块立即报错。旧构造器的原始调用顺序保持不变。

### 跨块合并

| 步骤 | 读写约束 |
| --- | --- |
| 准备窗口 | 半径 1 的地物可能来自 3×3 个源，每个源读各自 3×3 的基础地形，合并为 5×5 的基础窗口。结构起点、粗群系和光照另按 ChunkPyramid 展开依赖 |
| 构建基础块 | `WorldgenPipeline.build` 只写本块。缓存条目含基础方块、流体更新以及后续实际依赖的阶段输出。缺失时重算。`terrain(target)` 在冷热路径保持同一可观察结果 |
| 装饰 | 每个源只能看到基础快照和本源写入。沿用 `finishTarget` 的绝对源 X、Z 顺序，同一源内按步骤、结构、地物原声明顺序执行。只有结构时仍运行适用步骤 |
| 合并 | 以目标块为单位裁剪。相同位置最后一次方块写入生效，关联的方块实体和战利品随所属写入一起替换。按稳定身份去重实体和计划刻，过滤最终状态已不满足的操作 |
| 提交 | 原子交接目标结果，禁止向已发布的邻块写入。任何源失败，丢弃本次未发布的修改。相邻块稍后独立生成时使用相同来源、相同种子和同一排序 |

`request(FEATURES)` 保留原测试用途。生产入口以目标块合并语义为准，不把批量请求中已装饰的邻块当作下一个源输入。`ChunkScheduler` 的 7 个既有枚举值保持顺序，向 11 个 `ChunkStatus` 显式映射，存档不写枚举 ordinal。

## M2 按档绑定和宿主提交

### 打开与关闭

1. 初始化期只用 `Dimensions.register` 注册 Source 和类型，禁止持有某个存档的 World。进入 `Dimensions.open` 后检查存档锁、原四槽、保留 ID 和目录。先只读解析清单，计算候选布局。当前 `DimensionManifest.allocate` 会直接写文件，扩展路径需拆出只读规划和最终提交。
2. 从工厂读取不依赖种子的维度属性和生成器标识。保持原四维度 ID 与已有自定义 ID。保留 `Dimensions.reserve`，注册冲突、目录冲突、生成器缺失、版本不兼容在建块前终止。构造 Provider 时显式传递布局，基类构造期间不可依赖尚未赋值的子类字段。
3. `Dimensions.open` 当前拿不到真实种子。先准备仅供启动使用的槽位映射，在服务器已有真实种子后、第一次自定义维度取块前完成全部按种子绑定。C0 在两版 `loadAllWorlds` 标出插入位置。禁止用 0 试绑再复用，禁止在首次取块时才验证最后一个维度。
4. 全部验证成功后提交清单并发布不可变布局，启动占位视图不对玩家、网络或工作线程开放。失败恢复原槽位和计时数组，释放已创建的会话、资源包文件系统与任务。配置重载只替换验证成功且兼容的快照，物理布局运行中不变。
5. 关档先拒绝新请求，撤销旧任务提交资格，等待主线程交接与待写结果，报告失败后再释放会话。停止钩子允许再次调用。重开同一种子的不同存档必须分配新会话代号。

### C0 审计与 C1 补丁

R196 下列位置已从映射字节码确认。C0 要逐个补全方法描述符、读写方向、注入点数量和对应测试。R195 需独立映射产物。不能以 R196 的成功注入推断 R195。

| 入口 | 已知行为或检查点 | 扩展路径动作 |
| --- | --- | --- |
| World.getBlockId / isWithinBlockBounds / setBlock | 读路径有 `y & -256`，写路径单独校验 | 统一高度检查，保留水平边界。静态 getMaxBlockY 无维度上下文，审查调用点 |
| Chunk 构造、getBlockID、getBlockIDOptimized、setBlockIDWithMetadata | 默认数组 16 段，优化路径直接按 `y >> 4` 索引 | 普通块按 getSectionsCount 分配，EmptyChunk 保留空表示，绝对段起点传给 ExtendedBlockStorage |
| WorldMixin、ChunkMixin、ChunkCacheStateMixin、TerrainPass | 宿主前置检查后仍有二次索引 | 全面改为经过校验的相对 index，保留局部 Y。覆盖仅扩展属性变化、宽 ID 与方块实体 |
| Entity.getChunkCurrentlyInSectionIndex、Chunk.addEntity、范围查询与移除 | 生物采用脚部高度，原分桶钳到 0..15 | 保留脚部语义，换算相对索引再钳到有效桶，移动与离开时从旧桶移除 |
| Chunk.addPendingSkylightUpdate / addPendingBlocklightUpdate 及出队方法 | Y 为无符号字节，去重表固定 65,536 项 | 去重索引用 `((y-minY)*256)+(zLocal*16)+xLocal`，队列按绝对段号与局部位置保存 |
| AnvilChunkLoader、RegionFile、ChunkProviderServer | 无流可能触发重生，保存请求返回后可能提前清脏 | 应用[记录判定和写入确认](worldgen-formats.md#记录判定和写入确认) |
| PlayerInstance、RenderGlobal | short 压缩污染 XZ，垂直段号按层数取模 | 在旧压缩前收集，网格改用绝对段号减 minSection |

C0 还需沿调用链检查计划刻、随机刻、方块实体、流体接触、碰撞、射线、寻路、天气、降水高度、地图、虚空伤害、刷怪、命令、实体追踪和客户端剔除。每条记录给出旧值用途和变更理由。水平高度图仍是 256 列，区段仍是 4096 格，四位局部坐标保留。

### 光照与发布

- 按最终方块状态构建 WORLD_SURFACE、OCEAN_FLOOR、MOTION_BLOCKING 和 MOTION_BLOCKING_NO_LEAVES。WG 高度图留给装饰前查询。加入光源、移除光源、遮挡变化与增减液面都触发受影响列和光照维护。
- 物理段上下各有一个光照边界段。`hasSkyLight` 控制天光层，`hasCeiling` 控制顶端边界，`DimensionEnvironment.sky()` 只描述视觉。无天光时读取天光返回 0。空段按相邻光照与遮挡计算，不能一律当作满亮。
- 新块在私有区块中初始化光源并完成块内传播。只对已有邻块补光，缺失边记录方向、层和范围，双方加载后双向补算，重开保留未完成标记。不得为补光请求邻块生成。上游 LIGHT 需要邻块 INITIALIZE_LIGHT。已有区块或临时计算窗口可以满足该依赖，未修复的边界显式保留待办。
- `FULL` 前再次校验会话、维度、目标坐标、布局和最新请求代号。主线程完成块内数据、结构引用、方块实体与计划刻准备后，由宿主唯一的加载表发布。区块加载事件、客户端可见性和后处理按此顺序设检查点，禁止事件递归创建相同目标。
- 发布前失败销毁私有结果。发布后失败不重新生成，保留失败操作与最新快照，暂停该块继续交互和卸载，按[延迟操作恢复](worldgen-formats.md#延迟操作恢复)处理。测试必须覆盖异常发生在发布前、事件内、计划刻登记后和磁盘确认前。

## M3 类型扩展与结构

### 注册和校验

| 26.4.1 注册表 | 4.2.0 入口 | 本轮交付 |
| --- | --- | --- |
| DENSITY_FUNCTION_TYPE | DensityTypes.register / build | 按范围构造，验证绑定和引用循环 |
| BIOME_SOURCE | BiomeLibrary.decode 中的四种分支 | 统一 BiomeSource 工厂、候选集合和 resolver |
| MATERIAL_CONDITION | MaterialConditionTypes.register / freeze | 保留已有 codec 与条件路径 |
| CARVER | WorldgenPacks.carver | 抽出可注册类型，验证高度与影响范围 |
| FEATURE | FeatureTypes.register / freeze | 增加写入半径声明，越界在快照构建时拒绝 |
| PLACEMENT_MODIFIER_TYPE | PlacementModifierTypes.register / freeze | 保留顺序及高度锚点上下文 |
| STRUCTURE_PROCESSOR | StructureProcessorTypes.register / freeze | 保留 NBT、方块状态和删除语义 |
| STRUCTURE_PLACEMENT | WorldgenPacks 的 placement 分支 | 注册候选判定及定位方法，生成与查询共享 |
| CHUNK_GENERATOR | LevelStem.Generator、WorldgenPacks | 保留 noise 解码，显式选择工厂，未知类型给出资源路径 |

复用 `InlineTypes` 的重复键、重复 codec 和冻结检查。初始化结束后冻结类型定义，每档重建绑定结果。每类至少测一个外部最小类型，覆盖合法配置、覆盖次序、重复注册、迟注册、缺失引用和错误字段。诊断必须包含维度键、包来源、资源键、JSON 路径和阶段。失败的候选快照不得污染当前快照。

### 结构、模板与定位

1. 每个维度显式选择可用结构集合。按维度、结构键、起始区块唯一确定起点，保存选中池、片段、旋转镜像、包围盒和交叉引用。保留总包围盒内但片段之间的空隙，分别支持整结构与片段刷怪判断。
2. `TemplateNbt` 现会拒绝 Properties、方块实体和非空实体列表。扩展读取先验证尺寸、调色板索引、类型、坐标和标签容量。旋转镜像同步处理方向属性、相对坐标和实体朝向。处理器删除方块时同步删除附带 NBT。战利品表、种子和内容初始化状态一起归档。
3. 结构起点搜索半径 8，地物默认写半径 1。加载时根据模板最大伸展和拼接深度验证上界。自定义算法声明半径并在每次写入时复核。超出支持窗口时拒绝该配置，禁止静默裁去整片结构。
4. `findNearestMapStructure` 同时考虑已保存起点和搜索范围内的未生成候选。已生成区块以存档为准，未生成区域只跑候选判定、必要群系与基础列。按水平距离平方、结构键、起点 X、Z 排序。达到预算或取消返回带原因的未完成状态，不能把局部最优当全局最近。`createReference=false` 时查询不更改引用计数。
5. 结构索引可由区块记录重建。缺索引时有界扫描必要记录，损坏记录按存档错误处理。`getMobsAt` 先查适用的结构覆盖，再查逻辑三维群系，最后才取旧投影兼容值。

## M4 客户端

[双客户端联机验收](worldgen-tasks.md#m4-双客户端联机验收)覆盖原地重登、连续飞行、双后端与可选加速器普通模式。进入扩展维度依赖连接布局协商，已移除实验开关。

- 按[连接和区块消息](worldgen-formats.md#连接和区块消息)同步。客户端仅发布完整校验通过的快照。`ViewArea` 的垂直索引为 sectionY 减 minSection，世界网格原点为绝对 sectionY 乘 16。邻段标脏先裁剪再索引，底部不得回绕到顶部。切换维度时清理区块、网格、光照队列、群系边缘和旧的异步网格结果。
- 分别在基础 OpenGL、Vulkan 和可选加速器记录同机位截图、网格数与重建次数。若固定 16 段的后端无法兼容，只对扩展维度回退到已验证路径。没有可用路径时明确拒绝该组合。专服启动须验证客户端类未链接。

## M5 调度与发布

详见 [M5 分步设计与验收](worldgen-m5.md)。以 M4 的同步路径为对照，先测量，再拆分计算与回放，最后接入服务端预取。

- 同步路径通过前保留 `synchronized generate` 和宿主线程所有权校验。后台仅接收无 World 引用的不可变输入，每请求独立采样上下文、随机流和工作区。缓存键至少含会话、维度、配置版本、生成器、种子与坐标。缓存深复制或冻结数组，分别按条目和估算字节淘汰。
- 同目标任务合并请求，单个订阅者取消只解除自身。最后一个订阅者退出后按阶段边界取消。主线程不得阻塞等待依赖自身执行的提交。队列满先暂停预取，保留玩家请求，必要时退回有界的同步路径。无界队列、共享可变采样器和重试时重放副作用均不得合并。
- P 先量出同步版的冷暖生成与峰值工作区。按预算限定工作池、队列和并发预取，记录命中、淘汰、合并、取消、排队和主线程耗时。只有结果与同步基线相同且资源峰值可解释的优化才保留。

发布前按[验收矩阵](worldgen-tasks.md#验收矩阵)覆盖开发与发行环境，逐项标明 R195/R196、专服与集成服、客户端渲染组合、失败用例及恢复证据。扩展档回退按[发布与回退](worldgen-tasks.md#发布与回退)执行。
