# FishHighway 世界生成底层实施清单

从[实施方案](worldgen-implementation.md)开始，按[总体设计](worldgen.md)、[26.4.1 接口对照表](worldgen-26.4.1.md)和[存档与网络规范](worldgen-formats.md)核对交付物。本页可按编号直接分派。所有项目文件和新增测试仅写入 `builtins/fish-highway/`，从仓库根目录运行现有构建任务。每个工作包的交接材料包括修改文件、接口变化、通过的命令、失败用例、实际游戏验证情况和未覆盖风险。已交付项见[M0 验证记录](#m0-验证记录)、[M1 验证记录](#m1-验证记录)和[M2 验证记录](#m2-验证记录)。

## 工作边界和依赖

本轮只交付 Highway 底层与公开接口。外部 Mod 决定维度内容和玩家行为。不要添加内置世界预设、迁移高版本资源、替换原四维度生成器、修改出生重生或传送策略。测试维度只存在于模块测试夹具中。

批次依赖以[交付顺序](worldgen-implementation.md#交付顺序)为准。工作包跨批次时先交可验证的接口，再合并依赖真实宿主的行为。

| 批次 | 工作包 | 对应验收 |
| --- | --- | --- |
| M0 基线 | A0、C0、D0、L | T01–T02 |
| M1 纯计算 | B0、B1、D1、I | T03–T06 |
| M2 宿主 | A1、C1、E、F | T07–T10 |
| M3 完整生成 | B1、D1、I、J | T11–T13 |
| M4 两端（R196 已验收） | G、H | T14–T16 |
| M5 [调度与发布设计](worldgen-m5.md)（[R196 验收记录](#m54-发行验收)） | L、P、Q | T17–T18，复跑 T01–T16 |

### 接口验收

以 `projects/base` 为命名基准。对新增方法核对所属类、参数顺序、返回类型、坐标单位及是否会触发加载，记录与上游签名的差异。区分 4.2.0 原有 API、26.4.1 对应方法、R195/R196 Mixin 目标。使用新接口重新编译调用方。模块外的 `BuiltinExports` 按类族登记，A0 先确认新增类型可见性，模块内能编译不足以证明第三方可用。

### 首个端到端样板

在模块测试目录模拟只依赖发布物的外部 Mod。通过公开 API 注册两个测试维度，一个范围为 [-64,320)，另一个范围为 [0,256)、生成范围为 [0,128) 且无天光。分别测试自定义 ChunkGenerator 和数据驱动的噪声生成器。维度键和测试数据不进入正式资源。

1. 在 (-1,-1)、(0,0)、(1,0) 区块写入固定标记。覆盖 Y=-64、-1、0、255、256、319，包含宽 ID、扩展属性、跨段光源、方块实体、上下不同群系、流体和跨块结构。
2. 在内存与真实 WorldServer 分别测试保存、卸载和重开。改变已生成区块再请求相邻区块，验证修改保留，计划刻与延迟操作不重复执行。
3. 用测试工具将两名客户端置于测试维度，核对完整区块、增量、卸载和迟到数据。检查射线、碰撞、实体查询、光照和网格刷新。无需实现玩家进入维度的玩法。
4. 同一进程重开无扩展档案，检查原有生成器、16 段路径、存储格式和渲染未改变。

## 工作包

### A0、A1 · 公开接口与自定义维度绑定

- [x] A0 公开 ChunkGenerator、ChunkAccess 和 ChunkGeneratorFactory。用独立调用方验证开发目录和发布 JAR。
- [ ] A1 负责 Dimensions、ProviderMixin、WorldgenPacks、WorldgenRegistries、DimensionType、LevelStem 的绑定与验证，覆盖独立环境、种子、范围、注册表和生命周期。绑定采用 `RandomState.createForGenerator` 和 `ChunkGenerator.createState`，分开验证 `LevelHeightAccessor`、`NoiseSettings` 和 `VerticalAnchor.Context`。保持原四维度及已有工厂入口不变。
- [ ] A1 统一合并共享 Mixin 配置、模块构建文件和中央类型注册。其他任务交付独立类、注册函数、目标环境及待加入项。
- [ ] 验收开发目录和发布 JAR、自定义维度共存、键冲突、无效参数、缺失引用、失败后换档和非兼容版本保护。外部调用方不应需要 Mixin 或访问宿主内部类。

### B0、B1 · 生成器与区块提交

- [x] B0 负责 BiomeLibrary、NoiseBasedChunkGenerator 和对应单测。先构造能被 BiomeLibrary 解码却无法完成绑定的 the_end 和 checkerboard 用例。按 `BiomeSource.collectPossibleBiomes/possibleBiomes` 枚举，按 `createResolver/createResolverForChunk` 采样，验证实际 generate、负坐标、the_end 采样边界以及错误引用。保持 fixed、multi_noise 兼容。
- [ ] B1 负责 ChunkGenerator、ChunkGeneratorFactory、WorldgenPipeline、TerrainCache、ChunkScheduler 与结果收集。使用 ChunkAccess，保留块状态、群系、结构、流体、实体和方块实体。主线程验证有效会话后提交，控制 populate 与 TerrainPass 的调用次数。把 `findNearestMapStructure` 和 `getMobsAt` 委托到 J、D1 提供的查询。
- [ ] B1 按 `ChunkPyramid` 分开生成与加载，逐项断言对照表的 11 个阶段、任务和半径。用 `ProtoChunk` 收集结果，`WorldGenRegion.ensureCanWrite` 校验写入，`ChunkStatusTasks.full` 完成发布。加载已完成区块时断言生成、装饰与刷怪调用次数均为零。
- [x] 验收覆盖正序、逆序、随机顺序、冷暖缓存、淘汰重算和中途失败。输出摘要必须包含延迟操作。固定一层 Y=-1、每格都需更新的水，断言冷暖两次均保留 256 个更新，再覆盖一格并验证失效项被过滤。结构单独存在且 features 为空时也要测试。装饰失败不能泄漏到邻块。

### C0、C1 · 世界高度与宿主坐标

- [ ] C0 对 R195、R196 的映射字节码分别生成审计表，按类、方法描述符、用途、旧编码、补丁点、测试用例记录。先读构造与写入端，再找读取与渲染端。单独标记非常量形式的掩码、byte、short、无符号右移和数组索引。
- [ ] C1 负责 HeightRange、TerrainPass、runtime 下的 ChunkMixin、WorldMixin、ChunkCacheStateMixin、ExtendedBlockStorageMixin 及新宿主坐标 Mixin。覆盖动态区段数组、空块、宽状态、实体分桶、碰撞、寻路、刻、天气、地图和实际高度查询。将光照、序列化和网络调用交给相应负责人。
- [ ] 验收对每个合法 y 用 `getSectionIndex`、`getSectionYFromSectionIndex` 和 `SectionPos.sectionToBlockCoord` 做绝对坐标往返。第二个样板验证 `getMaxY()=255`、`getGenDepth()=128`、顶部锚点为 127。测试 -65、-64、-17、-16、-1、0、15、16、255、256、319、320 及正 minY 的测试维度。上下越界不能折返。低于 0 和高于 255 的实体均可被射线、范围查询和追踪发现。

### D0、D1 · 群系与兼容基线

- [x] D0 记录原版维度的 Provider、区段、二维群系、原有接口与区块读写行为，作为回归样本。
- [ ] D1 负责 `NoiseBiomeChunk.getNoiseBiome`、`CachedChunkBiomeResolver.fillSection`、`LevelChunkSection.getBiome`、`ChunkAccess.getBiome`、BiomeRules 和群系刷怪逻辑。B0 提供群系源，E/G 复用同一套容器读写契约。为结构刷怪保留 StructureIndex 优先级。
- [ ] 验收同列上下群系不同、纯空气段、超出 255 个逻辑群系键、跨区块变色、卸载重载和未知键失败。用范围外特殊群系标记验证顶底两层均无越界采样。逐点对照生成阶段、运行时、重开后和客户端结果，覆盖每段 64 个样本到 4096 个最终位置的缩放。

### E · Anvil、区块版本与恢复

- [ ] 负责 serialization 下的 SectionSerialization、AnvilSectionMixin、AnvilTickMixin、ChunkProviderMixin 和新格式。按 `SerializableChunkData.parse/read` 和 `copyOf/write` 组织读写。设计扩展分支的版本校验、段号、空段、区块坐标、群系、结构、宽方块、扩展状态、光照、实体和计划刻编解码。复用现有注册表迁移与校验流程。
- [ ] 验收负段和顶段、只有群系的空段、缺失映射、重复段、截断列表、未知版本、错误坐标、区域文件超限与磁盘写失败。对损坏输入必须证明旧数据仍在，错误不会触发空块重生。复现 R196 有记录但读流为空、压缩体 1,044,474 与 1,044,475 字节的边界行为。失败必须可见且保留可重试数据。用同一个经典固定样本做读写回归。

### F · 光照与高度图

- [ ] 负责 LightMixin、独立光照 Mixin、遮挡与高度图更新、邻块等待队列和初始照明。分别核对 `Heightmap.getFirstAvailable/getHighestTaken`、`LevelLightEngine.getMinLightSection/getMaxLightSection` 的上界和空列语义。与 C1 约定宿主访问方法，与 E/G 约定光照层的缺失和值语义。
- [ ] 验收跨 Y=-1/0、255/256 的光源放置与移除，山区阴影、遮天屋顶、无天光测试维度、临边邻块晚到和重开。快照重算与增量更新结果一致，补光不得递归生成世界。

### G · 协议、玩家交互和维度切换

- [x] 负责 DimensionLogin、维度表同步与客户端会话、网络 Mixin、ChunkPalettes、StateChanges 及扩展消息。先验证所有入口能在旧版坐标压缩前分流。按 `ChunkHolder.blockChanged/broadcastChanges` 收集发送，按对照表校验包名和接收方法。复用现有握手，定义注册表字典、区块完整与增量、客户端反向操作、重传和卸载语义。
- [x] 验收两名客户端、迟加入、重连、跨维度晚包、未协商连接、乱序或重复消息、非法段号、未知状态、超限长度。至少覆盖 Y=-1 与 255、0 与 256 两对会在旧编码中碰撞的位置，验证不能互相覆盖。局部 (3,15,4) 的 `sectionRelativePos` 应为 0x34F，`Strategy.getIndex` 应为 0xF43，另测负 Y 污染 XZ。

### H · 客户端渲染

- [x] 负责新增客户端渲染 Mixin 和群系环境表现，按动态垂直范围组织网格，修复视锥、重建队列、雾、颜色及资源卸载。按 `ViewArea` 组织区段，按 `LevelExtractor.setSectionDirtyWithNeighbors` 标脏，验证 Y=-1 对应索引 3。只读 D1 提供的群系视图。专服不得加载图形类。
- [x] 验收底部、地表、顶端、洞内、跨维度、负 x/z、连续飞行与快速折返，保存同机位 OpenGL/Vulkan 截图及网格计数。可选加速器单独列测试组合。

### I、J、L · 通用扩展与测试工具

- [ ] I 梳理生成类型注册、编解码、引用验证与冻结，补足公开扩展点。使用测试专用的最小类型覆盖注册成功、冲突、配置损坏和缺失类型。对照 `Registries` 的 DENSITY_FUNCTION_TYPE、BIOME_SOURCE、MATERIAL_CONDITION、CARVER、FEATURE、PLACEMENT_MODIFIER_TYPE、STRUCTURE_PROCESSOR、STRUCTURE_PLACEMENT 和 CHUNK_GENERATOR。无需实现具体高版本地物或算法。
- [ ] J 负责通用结构起点、片段、跨块引用、持久化与定位接口。覆盖 `StructureTemplate.load`、`processBlockInfos`、`placeInWorld`、`StructureStart.placeInChunk`、`StructureManager.checkStructurePresence` 和 `ChunkGenerator.findNearestMapStructure`。验证模板属性、方块实体 NBT、实体、负坐标、跨块裁剪、未生成区域有界查询、持久化后定位和重复提交保护。
- [ ] L 在模块测试目录提供固定种子、截面、分阶段结果摘要、故障注入和压力测试工具。区分内存生成与宿主验证。

### P、Q · 性能与集成

- [ ] P 在 B1 合并后接手缓存和调度，对照 `ChunkGenerationTask.runUntilWait/markForCancellation` 与 `GenerationChunkHolder.getChunkIfPresent`，逐项验证内存上限、任务合并、背压、取消及后台计算。不同并发度与同步基线输出必须一致。
- [ ] Q 验证仅使用公开 API 的测试调用方能在发行物上注册两个维度，并完成真实区块生成、存盘、加载、双端同步和渲染。无外部扩展时做兼容回归。记录未覆盖的平台和运行组合。

## 验收场景与证据

T01–T06 已加入测试，R195 尚未验证。每个用例记录实际提交、固定输入、结果摘要和失败时第一个差异。测试工具只在模块测试目录出现，后续批次的测试类名用于分工。

### 固定样板

| 样板 | 注册与范围 | 操作和预期 |
| --- | --- | --- |
| C 原版对照 | 无自定义维度 | 四维度保留原格式，未注册时不新增清单 |
| A 标记世界 | 测试键 `test:markers`，自定义 ChunkGenerator，物理和生成范围均为 [-64,320)，有天光 | 在每块局部 (3,4) 的 Y=-64、-1、0、255、256、319 写六个可区分状态。Y=-65、320 写入失败，Y=-1 对应 index=3，Y=256 对应 index=20 |
| B 噪声世界 | 测试键 `test:noise`，数据包 noise，物理 [0,256)，生成 [0,128)，无天光 | 固定密度夹具在 127 放顶层标记，128..255 无基础地形。再经玩家操作在 255 放置光源，块光传播且天光始终为零 |
| D 偏移对照 | 纯计算或专用夹具，物理 [32,160)，生成 [48,144) | 检查非零正起点、双边空气、锚点 48 和 143、首末区段与越界拒绝 |

固定种子先用 42。目标区块至少含 (-1,-1)、(0,0)、(1,0)，额外覆盖 X=-33/-32、31/32 的区域边界。矩阵扩大到 0、1、-1、-1234567890123 和发现异常的种子。两个测试维度共享一个群系标签，但只给其中一个配置测试结构。保留一个纯空气段和一个全空列，单独验证不会丢失群系。

### 验收矩阵

| 编号 | 批次与测试载体 | 操作 | 通过条件 |
| --- | --- | --- | --- |
| T01 | M0 · WorldgenApiTest | 调用方只依赖发布物 | 新接口可编译运行，旧生成入口已删除 |
| T02 | M0 · HostHeightAuditTest | 对 R195、R196 分别扫描描述符和关键指令 | 每个必须注入点都有唯一或明确期望的命中数，缺映射记未测 |
| T03 | M1 · BiomeSourceBindingTest | 四种来源逐一解码、绑定、实际生成，删去末地候选键 | 正常时集合与采样相符，异常时指出缺失键和字段 |
| T04 | M1 · BiomeBoundaryTest | A 的 (-1,-1) 在 quart Y 小于 -16 或大于等于 80 时返回特殊值 | 顶底两层 512 格都不出现特殊值，每段 4096 个最终查询与逐点结果一致 |
| T05 | M1 · TerrainCacheTest | 固定 Y=-1 的水层，冷生成、热命中、淘汰重算、再覆盖一格 | 前三次均为 256 项更新，覆盖后恰好 255 项，地形摘要一致 |
| T06 | M1 · ChunkPyramidTest | 记录生成、加载两条任务轨迹与依赖窗口 | 阶段顺序正确，重开不重跑地形，空地物列表仍放置结构 |
| T07 | M2 · DimensionBindingTest | 两个外部注册者冲突、缺工厂、换档、启动中途失败 | 清单和旧档不被改写，旧会话失效，下一次开档干净 |
| T08 | M2 · WorldServerRoundTripTest | A、B 逐点读写，修改 A 后卸载，生成相邻块，再重启服务端 | 宽 ID、属性、方块实体、玩家修改和结构引用均保持，未加载查询不创建区块 |
| T09 | M2 · RegionFailureTest | 注入偏移越界、短记录、错误坐标、未知版本、重复段、校验异常和写失败 | 生成计数不增，旧文件摘要不变，旧完成回调不清除新修订 |
| T10 | M2 · LightAndEntityTest | 跨 -1/0、255/256 放置移除光源，实体跨界移动，邻块晚到再重开 | 重算与增量光照一致，实体只在一个桶内，可被射线、碰撞和范围查询找到 |
| T11 | M3 · StructurePersistenceTest | 结构越过 X=15/16，放带属性箱子和实体；已生成及未生成区域分别定位 | 起点唯一，箱子和实体不重放，定位不生成沿途块，另一维度不串生 |
| T12 | M3 · OperationRecoveryTest | 在准备、执行、确认三个检查点分别中断并从副本重开 | 可恢复项无遗漏无重复，无法判明的外部操作报告冲突并停止重放 |
| T13 | M3 · WorldgenTypeTest | 九类注册表逐类注册、冻结、重复注册、错误引用和回滚 | 错误可定位，失败后上一个快照仍可用，合法外部类型能执行 |
| T14 | M4 · WorldgenPayloadTest | 两客户端、无能力连接、错误词典、分片超时、缺序、迟包、重订阅和维度切换 | 未协商者进世界前被拒绝，已协商者重同步后逐块摘要一致，非法输入无半包提交 |
| T15 | M4 · WorldInteractionTest | 两人在坐标碰撞对上交替挖掘放置，取消事件，连续变更 63、64、65 格 | 不污染相邻列，回滚正确，无重复旧包，服务器校验非法距离和权限 |
| T16 | M4 · ClientSectionTest | A 底部与顶端快速飞行，切到 B 再切回经典世界 | 视锥、网格、相邻段、雾和颜色正确。保存同机位截图与网格计数 |
| T17 | M5 · SchedulingTest | 同目标多请求、部分取消、队列饱和、关档中断、重开同种子档 | 每目标至多一次发布，旧结果不落入新档，无遗留工作区或无界增长 |
| T18 | M5 · DistributionTest | 开发目录、正式发行物、专服与集成服分别跑 C → A/B → C | 旧路径回归通过，客户端类不进入专服，平台覆盖表有证据 |

### 故障注入和性能基线

使用独立临时档案，不在玩家存档注入损坏。每项先保存有效副本，记录待测文件摘要、生成器调用数、发布数和待写修订，再注入单一故障。重启测试必须启动新进程，不能仅清除 MemoryRegion。落盘成功后再用同一副本复读一次。失败记录包含阶段、线程、会话、维度、区块、字段和首个异常。

性能首轮建议对相同机器、JVM 堆、种子和配置运行 9×9 连续区块、9×9 固定打乱顺序和相邻区块反复卸载三个场景。预热与正式样本分开。记录同步、1、2、4 工作线程，以及冷缓存、暖缓存和淘汰后的 p50/p95/p99，并保留样本数。分别测生成、排队、主线程提交、光照、磁盘和网络。另记峰值堆、缓存估算字节、排队任务和每块压缩大小。数据不足时不设凭空的耗时目标。结果摘要不同、超过已声明的资源上限或取消后无法回收，均阻止合并。

### 发布与回退

- 每一批在原始基线和本批构建之间复跑相同夹具。结果标记为通过、失败、未测或不适用。没有运行对应版本或后端时保留未测并说明缺失条件。
- 自定义维度仅接受 v3 清单。旧档不迁移，不覆盖原文件。
- M2 从 T07 维度绑定开始，保留 T01–T06 回归。每次交付附上测试类、可执行命令、报告位置、未覆盖组合与实际通过项。


## 测试入口与记录模板

现有命令从仓库根目录执行，依赖已缓存时可加 `--offline`。

```sh
bash gradlew :builtins:fish-highway:test --tests 'org.moddedmite.fishloader.builtin.highway.game.worldgen.*' checkWorldgenPacks checkBuiltinBoundaries checkBuiltinIndex
bash gradlew :builtins:fish-highway:test checkBuiltinBoundaries checkBuiltinIndex
```

两条命令均已在 4.2.0 基线 R196、Java 25 上离线通过。第一条覆盖 23 项世界生成测试，checkWorldgenPacks 依赖 checkWorldgenRegion，旧示例区块校验值为 `-314066336`。第二条完整模块报告含 33 个测试套件、123 项测试，包含上述 23 项，无失败、错误或跳过。报告在 `build/modules/fish-highway/test-results/test/`，后一次运行会刷新结果。这些数字只描述已有回归，不能勾选 T01–T18。

DimensionTest 验证负高度及非法参数，DimensionBindingTest 验证同一档的布局身份。

生成摘要基于稳定键排序并保留有语义的列表顺序，排除时间戳、运行时数字 ID 和性能计数。

| 记录字段 | 必填信息 |
| --- | --- |
| 环境 | 提交、R195/R196、Java、独立或集成服、渲染后端、额外 Mod |
| 输入 | 生成器键和版本、包摘要、种子、维度、坐标、请求顺序、缓存状态 |
| 结果 | 方块、群系、光照、高度图、结构、实体、计划刻各自摘要和首个差异 |
| 故障 | 是否发布过半成品、原存档是否完好、能否干净地再次开档 |
| 证据 | 命令、日志或截图、性能条件、未测组合、剩余问题 |

**合并红线**

经典档被自动改写、负高度折返、损坏区块被重生、客户端和服务端状态不一致、结构或延迟操作重复、冷暖缓存改变地形，任何一项出现都应阻止相应功能发布。

## M0 验证记录

在 4.2.0 工作树、Java 25、R196 上运行上文两条命令。完整模块共 36 个套件，130 项中 129 通过，1 跳过，零失败。世界生成子集 30 项中 29 通过，同一项 R195 跳过。示例校验值仍为 `-314066336`。模块边界和发布物索引通过。

### A0 与 T01

- [发布物测试](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenApiTest.java) 在开发 API、普通 JAR 和合并 JAR 上编译并运行[独立调用方](../src/test/resources/worldgen-m0/GeneratorCaller.java)。
- [HeightRange](../src/api/java/org/moddedmite/fishloader/builtin/highway/api/worldgen/HeightRange.java) 实现 [LevelHeightAccessor](../src/api/java/net/minecraft/world/level/LevelHeightAccessor.java) 的整数坐标方法。保留旧 sectionIndex 越界异常。新 getSectionIndex 与 26.4.1 一致只做换算，访问数组前先判断 isInsideBuildHeight。未引入 BlockPos 重载。DimensionEnvironment 继续表达视觉参数。
- [ChunkGenerator](../src/api/java/net/minecraft/world/level/chunk/ChunkGenerator.java) 通过 ChunkAccess 提交同步结果。S、B、T 分别代表状态、群系键和标签。

### C0 与 T02

[宿主检查](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/HostHeightAuditTest.java)按[审计表](../src/test/resources/worldgen-m0/r196.tsv)核对方法描述符与指令计数，R196 共 82 条吻合。报告在 `build/modules/fish-highway/reports/worldgen-m0/r196.tsv`。井号表示整数常量，@ 表示调用名，其余为 JVM 操作码。计数包含同方法内所有匹配，后续注入需按具体调用方、描述符和局部指令选取。表中测试号指后续行为验收。尚未做 Mixin 命中测试。

独立端 MinecraftServer 和集成端 IntegratedServer 各自实现 loadAllWorlds。两处均有一个 addWorldAccess 调用点，循环第 0 次已构造并保存主世界。A1 可在该处仅对主世界读取实际种子并绑定，失败时中止后续维度构造。getWorldDimensionIdFromIndex 每次循环均调用，首次调用时主世界还未构造。Chunk 的静态初始化从 World.getMaxBlockY 加一得到 skylight_bottom_initial_value，F 要在实例使用处按布局取值。

本机未找到 R195 映射。提供 `-Pfish.test.mapped195=/absolute/path/to/mapped.jar` 后会单独输出 r195.tsv。首次扫描只用 R196 清单定位候选，缺少独立复核的 R195 表时测试会报告失败。C0 保持未完成。

### D0 与 L

R196 服务器槽位 0、1、2、3 依次映射 0、-1、1、-2，Provider 分别为 Surface、Hell、End、Underworld。无活动布局时 Dimensions.provider 返回 null。

[原版样本](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/ClassicWorldgenBaselineTest.java)用宿主 NBT 和 RegionFile 保存并重开合成副本，覆盖无自定义清单时的 16 段与 256 列群系。

## M1 验证记录

在 4.2.0 工作树、Java 25 和 R196 上运行以下命令。完整模块 41 个套件共 141 项，140 项通过，1 项 R195 缺映射跳过。世界生成子集 41 项中 40 项通过，跳过同一项。模块边界、索引、示例数据包生成与重载通过，示例区块校验值为 `-314066336`。

```sh
bash gradlew --offline :builtins:fish-highway:test checkWorldgenPacks checkBuiltinBoundaries checkBuiltinIndex
```

| 验收 | 已验证行为 |
| --- | --- |
| [T03](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/BiomeSourceBindingTest.java) | 四种内置群系源在负区块实际生成。棋盘保留重复项的采样权重，候选集合去重。末地边界覆盖 quart X=-256 和 -257。逐个删除五个群系键都会拒绝候选且保留旧快照。测试自定义 codec 的注册、冲突、冻结、坏字段与缺失引用。 |
| [T04](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/BiomeBoundaryTest.java) | 物理范围 [-64,320) 的 (-1,-1) 区块，缓存清除前后分别将 98,304 格与独立钳制的 BiomeManager 对照。顶底 512 格未选中域外群系。 |
| [T05](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/TerrainCacheTest.java) | 冷、暖和淘汰重算的水层、WG 高度与更新摘要一致，Y=-1 各有 256 条更新。覆盖一格后有 255 条，再次读取原始缓存仍为 256 条。暖命中未重算含水层。 |
| [T06](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/ChunkPyramidTest.java) | 对照生成与加载各 11 个阶段、直接依赖、写半径及任务。加载夹具只调用结构恢复、丢弃临时粗群系、光照和发布回调。生成异常不会进入发布。 |
| [装饰](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPipelineTest.java) | 无地物步骤仍放置结构。正序、逆序和固定打乱顺序一致，失败不泄漏跨块写入，重试可复用基础缓存。finishTarget 成功后状态为 FEATURES，再请求同阶段不会重复放置。 |
| [自定义路径](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/ProtoChunkTest.java) | 三个目标块覆盖负 Y、跨 255、宽状态、三维群系、标签复制、结构起点和引用、计划刻、去重与覆盖失效。越界写入失败，成功和异常返回后 writer 都失效。 |

### M2 接入约束

- [WorldgenPacks](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPacks.java) 的 session 和 reload 共用按范围绑定的密度图。样板 B 的物理最高 Y=255，基础地形止于 127。
- 类型在构造加载器时冻结，DensityTypes 供应器每个加载器调用一次。BiomeLibrary.BiomeSource 采用 26.4.1 的候选和 resolver 方法，嵌套在已导出的类族内。其他类型扩展与九类注册表完整验收留在 M3。
- [ProtoChunk](../src/main/java/net/minecraft/world/level/chunk/ProtoChunk.java) 按目标块收集两种来源，保留每个 quart 高度的 16 个内部样本和 20 个边缘样本。自定义写入方只写本块，标签适配器负责复制及提取绝对位置。数据包结构传入包围盒和起始块引用，完整拼图片段元数据与恢复留给 J。缓存仍按生成器持有，上限 49 项，按字节限制与压力测试留给 P。
- [ChunkStatusTasks](../src/main/java/net/minecraft/world/level/chunk/status/ChunkStatusTasks.java) 的新块供应器返回已完成 FEATURES 的私有结果。只有确认记录缺失才能传 Optional.empty()，损坏必须在调用前抛错。T06 用内存回调验证分流。实际邻块光照就绪、主线程 FULL、真实存档重开、刷怪及客户端均未验收。B1、D1、I 的跨批次任务继续保留。

## M2 验证记录

### R196 服务端接入

外部 Mod 示例见 [WorldServerRoundTripTest](../src/worldgenHost/java/example/WorldServerRoundTripTest.java) 和 [B 的数据包](../src/worldgenHost/data/test)。测试 Mod 单独构建，正式 Mod 不注册这两个维度。

- [Dimensions](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/Dimensions.java) 在 open 规划槽位，两条启动路径都在主世界可用后用真实种子 bind，全部工厂成功后才提交清单。使用 [ChunkGeneratorFactory](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/ChunkGeneratorFactory.java) 显式选择扩展档。调用方提供稳定的配置摘要、版本和按种子构造的生成器，状态表首项为空气。自定义源使用 `ChunkGenerator<BlockState,Identifier,NBTTagCompound>`。查询已加载区块和三维群系用 `Dimensions.getChunkNow` 和 `Dimensions.getBiome`。
- [ExtendedChunk](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/chunk/ExtendedChunk.java) 只在扩展维度的真实区块分配物理段。生成结果先写入未发布区块，TerrainPass 只对新生成的地形执行。M2 阶段曾禁止扩展档登录，M4 已接入布局协商。
- [ExtendedChunkLoader](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/ExtendedChunkLoader.java) 只在区域文件或槽位明确缺失时返回空值。主线程同步校验旧修订和新记录，替换成功后推进修订。R196 Anvil 处理实体、方块实体、计划刻与附件，[SerializableChunkData](../src/main/java/net/minecraft/world/level/chunk/storage/SerializableChunkData.java) 负责扩展段、群系边缘与校验。不要用旧版打开扩展测试档。
- [LevelLightEngine](../src/main/java/net/minecraft/world/level/lighting/LevelLightEngine.java) 从光源和顶面重算，邻块加载时重新衔接，只访问已加载的邻块。代价为每次变化扫描至多 3×3 块。当前保存每段光照、宿主 HeightMap 和 PostProcessing，重开重建地表与光照。

### 复验

从仓库根目录运行。worldgenRoundTrip 为每次测试建立新的回环地址测试服，两个独立 JVM 共用该次存档。判定以 Gradle 退出码和两份通过标记为准。

```sh
bash gradlew --offline :builtins:fish-highway:test checkWorldgenPacks checkBuiltinBoundaries checkBuiltinIndex
bash gradlew --offline gameTest :builtins:fish-highway:worldgenRoundTrip
```

| 验收 | 实测覆盖 |
| --- | --- |
| T07 | DimensionBindingTest 检查只读规划、v3 清单、拒绝未知格式、保留槽位、过期提交、缺布局和版本冲突。真实服在同一存档绑定 A 和 B，A 断言种子为 196 |
| T08 | A 在局部 (3,4) 六个 Y 写入不同方块，验证上下越界、修改、卸载、相邻生成和重开。检查宽 ID >4095、扩展属性、负高度箱子物品、结构包围盒、三维群系。B 从固定密度包生成到 127，检查上方空气和 Y=255 的光源 |
| T09 | RegionFailureTest 覆盖区域扇区、短记录、压缩体上限、越界坐标、未知版本、重复段号、校验和替换失败。真实服在重开前损坏 A 的压缩流，要求加载报错、无发布、文件不变，恢复原字节后读回玩家修改 |
| T10 | LightAndEntityTest 检查分桶、遮挡和跨段传播。真实服在 -1/0 与 255/256 检查跨块放灯和移除、实体移动后单桶与范围查询、方块射线和碰撞、天光列、空列和顶层高度。B 没有天光 |

报告在 `build/modules/fish-highway/reports/tests/test/index.html`，测试服存档和 `create.passed`、`reopen.passed` 在 `build/modules/fish-highway/worldgen-host/runs/<本次目录>/`。本机 148 项模块测试，147 通过，R195 字节码审计缺少映射 JAR 跳过。经典 GameTest 4 项通过。

### 仍需验证与补齐

- T07 尚未在真实同进程中覆盖启动失败后换档、双注册者冲突和集成服。R195、正 minY 世界、实体追踪、寻路、天气、地图与长时间随机刻尚未实机验收。
- E、F 首版使用同步写入和加载时补光。尚未实现四类独立运行时高度图、持久化光照边队列、增量传播等价性和真实磁盘故障注入。整区域临时副本和全块补光需做性能验收。
- M2 只支持 StructureIndex 包围盒。M3 已接入起点、跨块引用和宿主刻队列。M4 前只做隔离服务端测试。

## M3 实施记录

- B1 与 D1 使用 ChunkStatusTasks 交接生成和读取结果。只有生成路径运行 TerrainPass 与实体创建。加载保留群系边缘，沿用三维群系与 StructureIndex 的刷怪查询。R196 提供者的 findClosestStructure 以 8 块为半径查询，按起点区块距离排序。内存、已保存记录、未生成候选依次生效，已保存空列表不触发预测。自定义生成器用 createStructures 提供纯预测。
- T11 通过 StructurePersistenceTest 和 WorldServerRoundTripTest 检查起点唯一性、引用半径、跨块箱子朝向和内容、掉落物数量、卸载和重开。扩展记录升到 v2，不读 v1。维度 JSON 顶层 structure_sets 按给出顺序选择结构集合，省略时为空。模板加载支持显式属性解析器，处理器可删除方块。二进制模板内的方块实体和实体仍拒绝，测试箱子与实体由 ChunkAccess 写入。方向属性旋转、镜像和战利品初始化仍待实现。
- T12 通过 OperationRecoveryTest、RegionFailureTest 和双 JVM 夹具检查排程顺序、未知操作拒绝和三个区域副本。执行阶段模拟出队并修改方块，确认阶段保存。测试未强杀进程，未覆盖跨区块或外部存储事务。
- T13 使用 WorldgenTypes 构造九类本地注册表。WorldgenPacks 构造时冻结。自定义生成器读取 generator.config，沿用 settings 和 biome_source。通过 Snapshot.createGenerator 选择实现。WorldgenTypeTest 验证冻结、重复、配置及引用错误、快照回滚、雕刻与生成。外部类型的半径声明和统一诊断字段仍待补齐。
- 回归命令为 `bash gradlew --offline :builtins:fish-highway:test checkWorldgenPacks checkBuiltinBoundaries checkBuiltinIndex gameTest :builtins:fish-highway:worldgenRoundTrip`。查看 `build/modules/fish-highway/test-results/test/` 和 `build/modules/fish-highway/worldgen-host/runs/` 下本次运行的 create.passed、reopen.passed 及 checkpoint-0..2.mca。

## M4 实施记录

R196 的 G、H 已完成。T14–T16 在 M5 发布前随整套回归复跑。R195 未提供映射，不列入本次通过范围。

- T14 配置阶段接入 PayloadSession 和 RegisterConfigurationTasksEvent。WorldgenSync 只为扩展档检查四个频道，分页确认后才允许进入 PLAY。WorldgenLayout 同时校验冻结注册表摘要、物理范围、生成范围和逻辑群系字典。DimensionLogin v2 再比对维度 ID、键与宿主群系集合。Provider 的天光来自本次协商。集成服经过 MemoryLogin，有扩展布局时禁止跳过协商直接激活。
- T14 的 PLAY 频道已接入切换和确认。ChunkSubscriptions 在单测验证缺序、重同步合并、迟包、卸载、重订阅和提交前再次检查。WorldgenStream 接管扩展维度 ServerPlayer 的待发列表与 PlayerInstance 的卸载。每次更新最多发送一个已加载区块，新订阅和刷新交替。客户端先独立解码，再按订阅身份发布至 ChunkProviderClient。刷新保留实体列表，替换地形、光照、群系与高度图。旧方块实体会失效。FULL 和 DELTA 同步告示牌文字及普通箱、陷阱箱的空显示实体。扩展维度的旧 130、132 下行包不再直接应用。
- T14 在切换确认前清空上一轮发布的区块，重生和断开也会清理，沿原 ChunkProviderClient 卸载并通知渲染更新。双 JVM 夹具复用 ClientColumns，模拟单连接切回经典维度再返回，检查卸载、重新订阅和另一连接的隔离。覆盖负高度告示牌文字更新与移除、箱子库存隔离、非法显示位置或数量。客户端离线切换验证见 T16。
- T15 新增 net.minecraft.core.SectionPos 和 SectionChanges。WorldInteractionTest 验证负坐标、相差 256 格的同列位置、重复变更取最终值以及 63、64、65 格批次。PlayerManager.markBlockForUpdate 在旧坐标打包前合并受影响的订阅，连同周围八块刷新光照。点击、使用、放置和采掘事件取消时通过 StateChanges.correct 请求权威刷新。扩展维度屏蔽旧版交互请求。主手 ACTION 接入 PlayerControllerMP.sendDiggingPacket 和 Minecraft.clickMouse 的方块使用分支。服务端复核目标、面、手持物品、距离、世界保护和编辑权限，调用宿主 onBlockClicked、tryHarvestBlock 和 onPlayerRightClickChecked。采掘开始与完成需匹配同一次订阅、位置、工具、方块 ID 和元数据。
- T14 增量按连接合并。DELTA 使用最终方块状态并携带两张高度图和光照，邻块使用 LIGHT。逻辑群系及边缘可通过 PayloadSession.changedBiomes 刷新。缺序和缓存缺失都会请求 FULL。双 JVM 夹具对比 63、64、65 格变更后的逐块编码，模拟主动丢弃一次更新和移除客户端缓存。
- T15 在扩展维度实测负 Y 射线、拒绝远距离及无编辑权限的请求、重复包、事件取消、跨零放置和铁锹采掘。测试通过调整夹具世界时间模拟采掘耗时。World.getBlockTileEntity 等方法只改写隐式零比较，避免负高度污染列表初始下标与返回值。
- T16 在 R196 RenderGlobal 中按物理段数分配网格，初始化和重定位使用绝对 Y，标脏前裁剪垂直范围。ClientSectionTest 覆盖上下边界和空交集。WorldgenProbe 在客户端加载 NetClientHandler、ChunkProviderClient 和 RenderGlobal 检查注入。Chunk.getAreLevelsEmpty 按闭区间裁剪并遍历相交段，包含网格边缘。ChunkCache 保留宿主邻块亮度逻辑，扩展范围的光照交给区块读取。双 JVM 测试覆盖 Y=-64 和 319 的网格、打包光照、合成亮度以及界外天光。
- T16 在涉及扩展世界的切换中清空破坏进度、渲染列表和扫描游标。断开连接时补上 R196 跳过的 RenderGlobal 解绑，停止旧网格并清空重建队列与方块实体列表。ClientColumnProbe 使用离线连接夹具创建真实 WorldClient 和 ChunkProviderClient，检查区块覆盖、告示牌注册、卸载、经典高度恢复。无窗口分支用手工初始化的渲染队列检查上下界、重复标脏和解绑。
- T16 图形探针在本机 Apple M2 Pro 上分别通过 OpenGL 2.1 和 Vulkan 1.4.350。使用 5×5 列和同一个 RenderGlobal，依次加载 24 段扩展世界、16 段无天光世界、经典世界。实测分配 600、400、400 个 WorldRenderer。每次在底部、顶部、底部重定位并检查每层坐标。两个扩展世界分别在上下边界构建并清空石块网格，每个世界计入两次非空重建。探针使用测试图标，保留独立游戏窗口和真实后端。
- T16 的 ClientFrameProbe 在两个扩展维度各创建 20 列相同的石质测试地形，经 WorldgenChunkData 的 FULL 编解码与客户端缓存发布后，用 R196 WorldRenderer 编译并回放显示列表。按相对机位采集底层、跨段、顶层三帧。维度 2 起始 Y 为 -64、-8、304，维度 3 为 0、120、240。移动视锥至相对高度 +512 时所有测试段均不可见。恢复机位后两端分别绘制 20、31、20 个非空段。测试从 World 读取协商后的天空色与雾色，使用固定线性雾和测试纹理。该固定机位探针未覆盖完整 EntityRenderer 天气变化、资源包或可选加速器异步队列。玩家联机飞行见下文。
- 同后端以底层为基准，RGB 三通道绝对差之和超过 8 的像素占比不得超过 1%。跨后端比较要求每通道平均绝对差不超过 3，三通道绝对差之和超过 48 的像素不超过 1%。这些是本探针的回归阈值。本机 1280×720 的六组对照中，跨后端每通道平均绝对差最大为 0.897（满量程 255），大差异像素最多约 0.025%。
- 使用有图形会话的终端运行 `bash gradlew --offline worldgenClientFrames` 可依次启动两个后端并比较六组图像。12 张 PNG 和 comparison.csv 位于 `build/smoke/worldgen-grid/`。单后端可分别运行 `bash gradlew --offline -Dfish.renderer=opengl worldgenClientGrid` 和 `bash gradlew --offline -Dfish.renderer=vulkan worldgenClientGrid`。无窗口测试运行 `bash gradlew --offline launchTest --tests '*LaunchTest.worldgenUnused*'`。
- WorldServerRoundTripTest 在新建与重开时用内存队列替代网络套接字，验证真实注册表、配置帧、任务和断开清理。两个维度分别验证地形快照往返与非法数据隔离。另在无天光维度创建两名 ServerPlayer，用独立连接与内存接收端验证分片快照、卸载、重订阅、空气覆盖和取消点击后的权威纠正。测试调用 streamChunks 驱动发送。

### M4 双客户端联机验收

在有图形会话、R196 和本地资源包的环境运行 `bash gradlew --offline worldgenMultiplayer`。任务在回环地址启动独立专服，GridOne 使用 OpenGL，GridTwo 使用 Vulkan。每次在 `build/smoke/worldgen-multiplayer/run-*/` 创建新测试世界，保留各进程的 probe.log 和两个客户端各六张截图。阶段文件只用于同步进度和核对结果。维度、区块和玩家操作经过游戏 TCP 连接传输。

| 阶段 | 通过条件 |
| --- | --- |
| JOIN、SNAPSHOT | 两人在主世界就绪，传送至 test:markers，看到 Y=-64 和 319 的标记 |
| REJOIN | GridOne 退出，专服确认只剩 GridTwo 后启动新的 GridOne 进程。恢复到维度 2 的原位置，重新协商布局、订阅中心列并比对摘要 |
| DELTA | 两端收到底部发光方块和 Y=256 的石块 |
| PLACED、HARVESTED | GridOne 对 Y=-1 的地面使用泥土，GridTwo 用铁锹采掘 Y=0 的泥土。两端看到放置与移除，同列 Y=256 保持不变。服务端核对操作者的手持物品、数量和损耗 |
| OUTBOUND | GridOne 从 (6.5,0,8.5) 飞到 (-119.5,24,8.5)，依次进入第 -1 至 -8 列，卸载原点列。GridTwo 留在原点，不得收到远端列 |
| RETURN_FLIGHT | 服务端在两列 Y=256 各放置金矿石。GridOne 收到远端变更后沿原路折返，卸载远端列并从新 FULL 看到原点修改。GridTwo 在原区块对象上收到相同修改 |
| FLOOR、ASCENT、TOP | 传送至 Y=-63 落地。服务端在两人头顶临时打开 Y=-1 和 317 的通道。两端连续上升 381 格，逐段检查渲染器归属和坐标。服务端恢复平台并关闭飞行，双方在 Y=318 落地 |
| NO_SKY、RETURNED | 切换至无天光的 test:noise，再返回主世界，检查旧扩展世界的中心列已卸载 |

本机 13 个阶段通过。两个客户端各验证了从 -4 到 19 的 24 个垂直区段。每个扩展维度阶段均比较客户端与服务端对应列的 FULL 编码摘要。OUTBOUND 时 GridOne 比较 (-8,0)，其他情况比较 (0,0)。放置后泥土由 2 减至 1，采掘后铁锹损耗为 25。交互由客户端射线与 PayloadSession 驱动，未模拟鼠标按键。临时专服设置 allow-flight=true。飞行时客户端逐刻设定速度，使用宿主碰撞、移动包和观察列表。在下一列尚未加载时等待。水平往返共 252 格，跨越 16 次边界。重连前的进程日志保存在 GridOne/first.log。

T16 的连续上升复现了传送无法覆盖的高度限制。R196 的 Entity.moveEntity 用 ±255.0 分别比较并截断位置，上升时两个后端都停在第 15 段。HeightEntityMixin 在扩展维度按物理最高方块 Y 加实体原点与脚部的偏移计算上限，下限保留相对 minY 向下 255 格的范围。经典世界保留宿主值。HostHeightAuditTest 核对两个 double 常量各两处，Mixin 同时限制注入数量。

T14 的四个 worldgen 频道使用版本 2。WorldServerRoundTripTest 在客户端发布后扣留 FULL 确认，检查告示牌变更不会提前提交。放回重复确认后验证更新，再切出并返回原维度，重放上一轮同坐标、同 watchId 和序号的确认，检查旧 epoch 无法解锁新订阅。另模拟不回包的慢客户端，连续调度 12 次只取出 8 列，卸载一列后只再取出 1 列。联机探针在 SNAPSHOT、NO_SKY 检查两位玩家能在客户端世界中找到彼此，服务端在扩展维度各阶段均要求对应列已确认。实体追踪在 R196 的 forceSpawn 分支前检查确认状态。

已移除实验传送开关。PlayerTravel 仍检查来源维度就绪、目标布局和传送上下文。已保存的扩展维度必须在服务端维度表和该连接已协商的 PLAY 布局中，才允许原地重登。缺失维度沿用管理员恢复流程。

MenuSync.open 在调用工厂前检查玩家所在列，方块实体提供的菜单还检查所属世界和方块实体所在列。未确认时返回 OptionalInt.empty()，调用方可在确认后重试。专服夹具注册菜单频道，扣留 FULL 确认时工厂调用 0 次，放行后调用 1 次。测试覆盖工厂调用顺序，未模拟 GUI 按键。

### 可选加速器组合

在 worldgenMultiplayer 或 worldgenClientFrames 后追加 `-Pworldgen.accelerator=/绝对路径/fish-client-performance-0.1.000.jar`。当前模组声明双端环境，单独装在客户端时 FishLoader 会拒绝连接，联机任务给专服和客户端安装相同 jar。

- Fish Client Performance 0.1.000 普通模式通过 13 个联机阶段和六组 OpenGL/Vulkan 同机位对照。三个世界的网格数依次为 600、400、400。每个后端在两个扩展世界各构建并清空两次边界网格。结果单独保存在 build/smoke/worldgen-grid-accelerated/。
- 该版光追体素网格使用 16 位段掩码，忽略 Y<0 和 Y≥256 的编辑。对启用该网格且服务器声明扩展布局的连接，客户端登录时明确拒绝并提示 fish.rt.mode=off。此限制按连接生效。模式判定有单测，未实测 Windows RTX 硬件。

## M5.0 同步基线

在 M4 `5b1da57f` 的生成实现上新增 [WorldgenBaseline](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenBaseline.java)。从仓库根目录执行

```sh
bash gradlew --offline --quiet :builtins:fish-highway:worldgenBaseline :builtins:fish-highway:test
```

每次基准使用独立 JVM 和 `build/modules/fish-highway/reports/worldgen-m5/sync-*/`。保留实际输入 data、运行环境 run.txt、逐次 samples.csv、按最近秩计算的 summary.csv、独立地形阶段探针 stages.csv 和整图 terrain.sha256。常规 test 只复核 (-1,-1)、(0,0)、(1,0) 的冷暖摘要，无耗时断言。

种子 42、LEGACY、固定群系、[ridge 配置](../src/test/resources/dimensions/data/probe/worldgen/noise_settings/ridge.json)、物理和生成范围 [0,256)。预热 16 列后换新生成器。每种遍历先逐列首次生成并立即重取，再按原顺序重走 81 列，复用距离超过 49 项缓存容量。每次校验实际计算数。相邻场景交替丢弃和重建两列 ProtoChunk，保留同一生成器。摘要按段对比方块、群系，另含后处理、结构起点和引用。固定输入不含结构与装饰。高度图摘要另存于独立探针。

macOS arm64、Java 25.0.3、1 GiB 最大堆。两轮地形摘要均为 `d9a44a82002791aa2309c0b912fc15be1efd4fc68acd8a37e14c6ec3e6fc5749`。第二轮 568 个样本、81 个不同列摘要。下表为 ProtoChunk.generate 耗时，单位毫秒，不含摘要和报告写入。

| 场景 | 样本 | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: |
| 顺序首次 | 81 | 13.94 | 15.18 | 17.51 |
| 顺序立即重取 | 81 | 1.73 | 2.07 | 4.05 |
| 顺序淘汰后 | 81 | 13.81 | 15.29 | 15.85 |
| 乱序首次 | 81 | 13.76 | 15.01 | 15.98 |
| 乱序立即重取 | 81 | 1.65 | 1.87 | 2.16 |
| 乱序淘汰后 | 81 | 13.80 | 15.06 | 15.46 |
| 相邻重取 | 80 | 1.61 | 1.89 | 3.68 |

相邻首次仅两次，留在原始报告中。独立探针另测 81 列、486 条阶段记录，TERRAIN 中位 12.12 ms，BIOMES 中位 0.57 ms。模块 165 项中 164 通过，缺少 R195 映射跳过 1 项。此处仅测内存生成，未测宿主卸载、光照、磁盘、网络、并发或含地物窗口的工作区峰值。T17、T18 仍待验收。

## M5.1 计算与回放

`NoiseBasedChunkGenerator.buildTerrain` 保留同步锁和递归保护，先由独立工作区完成目标列，再把 [PreparedTerrain](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/PreparedTerrain.java) 写入当次 Writer。段索引深复制，结构数据只保留不可变描述，每次交给 Writer 的包围盒数组重新编码。坐标和物理布局不符时在写入前拒绝。生成器仍在同一调用内提供原调色板，跨任务的配置身份检查留给 M5.2。

基础地形 LRU 每生成器默认上限为 49 项和估算 64 MiB，先触及者生效。按段数组、NoiseColumn 样本引用、两张高度图、更新列表和容器开销估算，单项过大时不缓存。该值为同步阶段初始参数，能保留当前基准的 49 列。估算不包含短期复制、工作区和 JVM 其他对象。以后启用后台计算前需统一分配服务端总预算。

隔离审计记录

- 每次 prepare 新建 MemoryRegion 和 WorldgenPipeline。Snapshot.pipeline 重新创建气候采样器和群系解析器，Terrain.builder 每次应用含水层工厂。NoiseBasedAquifer 的可变 cells 不可跨任务复用。
- DensityFunctionCompiler 普通路径按查询创建 SamplerContext。Leaf 直接返回底层 sampler，扩展实现和自定义 inputs 不能据此推断线程安全。Snapshot 内部仍引用生成器、地物、结构、材料规则和调色板回调，禁止直接作为后台任务输入。
- 当前 LRU 和 lastGeneration 仍由同步入口管理。后台执行前须独立绑定通过审计的只读配置，隔离缓存访问并验证会话代次。尚未开放任何异步路径。

验证命令

```sh
bash gradlew --offline --quiet :builtins:fish-highway:test :builtins:fish-highway:worldgenBaseline :builtins:fish-highway:worldgenRoundTrip checkBuiltinBoundaries
```

R196 通过真实服务端建档与新进程重开、模块边界检查。169 项中 168 通过，R195 映射缺失跳过 1 项。新增测试覆盖工作区修改、跨列结构与回放顺序、负高度流体更新、递归失败后重试、按字节淘汰和超限旁路。对比 M5.0 的 568 条样本与 486 条阶段记录，坐标、计算数、段数及内容摘要一致。顺序冷暖 p50 分别为 13.69 和 1.40 ms，缓存估算峰值 31,259,312 字节。乱序冷缓存 p99 为 31.42 ms，单轮样本不足以判定性能趋势。

## M5.2 有界调度

[TerrainScheduler](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/TerrainScheduler.java) 由创建线程独占请求表。Binding 对象身份区分配置和会话，每次重新绑定要创建新对象。相同 Binding 和坐标只占一个任务，Job 对象标识单次尝试。订阅可以独立关闭，最后一个订阅退出时撤销交付权。若 claim 时任务未完成，立即撤回并返回空，调用方可同步接管。任务抛错时保留原始 cause。

固定工作线程数、排队数、在途槽、订阅数、估算字节和就绪寿命均可配置。每个任务预留一个完成槽及工作区和结果额度。排队取消立即退还，运行中取消等工作线程确认后退还。领取时释放调度器对结果的额度，调用方另计同步工作区。tick 清理超期结果，close 停止接单并等待工作线程退出。工作区预算由绑定方声明，测试值尚未作为发行默认值。

[TerrainWork](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/TerrainWork.java) 使用主线程提取的 PipelineInput，每目标新建独立工作区、群系解析器、含水层和流水线，不访问同步 LRU。阶段切换和装饰来源之间检查取消。当前按整列调度，内部阶段仍同步执行，不需要高版本的分层 future 或第二份区块表。

- [SchedulingTest](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/SchedulingTest.java) 用屏障固定执行顺序，验证部分取消、全部取消、队列与额度饱和、同步接管、旧完成晚到、不同绑定、失效、过期、异常、线程所有权和关档回收。
- [ParallelTerrainTest](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/ParallelTerrainTest.java) 对 M5.0 的 ridge 配置按 1、2、4 工作线程分别打乱 81 列，每批 9 列，主线程逆序回放。243 列均与同步对照一致，每组整图摘要与 M4 一致，每批领取后槽和预留字节归零。每任务测试预留工作区 8 MiB、结果 1 MiB。只验证该固定配置，不推断第三方闭包可并发调用。
- 复跑 M5.1 命令，568 次同步采样摘要一致，R196 服务端建档与重开通过。当前服务端仍同步生成。M5.3 还需接入生成与读盘分支、服务端生命周期和安全配置筛选，实测预取命中及跨档隔离后再验收 T17。

## M5.3 服务端预取与 T17

R196 开发专服已验证 T17 的调度和读盘路径。预取默认关闭。启动服务端时传入 JVM 参数 `-Dfish.highway.terrainPrefetch=true` 才会在扩展档绑定时创建调度器。测试任务通过单独的 Gradle 属性传递该参数。

```sh
bash gradlew --offline --quiet :builtins:fish-highway:worldgenRoundTrip -Pworldgen.prefetch=true
bash gradlew --offline --quiet :builtins:fish-highway:test :builtins:fish-highway:worldgenBaseline :builtins:fish-highway:worldgenRoundTrip checkBuiltinBoundaries checkBuiltinIndex
```

- [TerrainPrefetch](../src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/TerrainPrefetch.java) 按档共享 2 个工作线程、6 个排队位置、8 个完成槽、32 份订阅和 96 MiB 的预取额度。每任务预留工作区 16 MiB 和结果 1 MiB，就绪寿命 60 tick。工作区是估值，额度不含同步生成器 LRU 和主线程工作区。每 tick 轮转采样最多 8 位玩家，每人沿主要移动方向预取视距外一列。停留不新增，改变目标、离开世界或断开会释放对应订阅。
- 首版限固定群系、物理高度至多 384、调色板至多 4096 项且匹配宿主的内置噪声生成器。仅允许数值、constant、gradient、无位移 noise 和受限的加减乘、最小值与最大值节点。带结构、地物、该群系有雕刻器、自定义材质规则、含水层配置、默认流体覆盖或命名密度引用均走同步。后台只使用整数调色板，保留主线程群系、地形回调和发布顺序。
- ExtendedChunkLoader 读到记录或读取失败即作废同坐标预取。仅缺失记录进入生成分支。ProtoChunk 在有效 Writer 作用域内回放，运行中任务由同步路径接管。关档先撤销活动会话，再结束任务和释放生成器。新会话重新创建绑定。
- [WorldServerRoundTripTest](../src/worldgenHost/java/example/WorldServerRoundTripTest.java) 在种子 196 的测试档创建和重开两个进程。首次就绪时加载表仍为空。创建进程记录 2 次领取，其中一次来自负坐标移动前缘，另有 1 次运行中接管。使用测试 ServerPlayer 更新位置并显式调用服务端预取 tick，移出玩家列表后订阅归零。重开时分别给损坏记录和恢复后的原记录准备就绪结果，两次都撤销，没有领取。前者报错、未发布、原字节未改，后者读回 Y=255 玩家放置的光源。两次检查时任务槽、订阅及预留字节均为零。结果见模块构建目录 `worldgen-host/runs/<id>/{create,reopen}.prefetch`。
- 176 项模块测试中 175 通过，R195 缺映射跳过 1 项。并发对照已改走正式 ProtoChunk 回放入口。另验证去掉材质规则的 ridge 可用整数调色板回放，保留规则、错维度或错调色板时拒绝预取。568 次同步采样整图摘要保持 M4 基线。尚未测量真实联机预取收益、集成服及发行环境，留给 M5.4。

## M5.4 发行验收

[发行夹具](../src/worldgenDistribution/java/distribution/)由 [Gradle 任务](../worldgen-distribution.gradle)编译。编译类路径只包含合并发行包、增强后的游戏 API 和启动依赖。Extension 通过公开的 Dimensions.register 和 ChunkGeneratorFactory 注册 A、B，噪声数据随 Mod 打包。Observer 负责验收，经典档阶段仅装 Observer。四个入口均在独立目录运行，专服绑定本机随机端口，集成服使用 OpenGL。

```sh
bash gradlew --offline --quiet :builtins:fish-highway:worldgenDistributionServer :builtins:fish-highway:worldgenDistributionClient
bash gradlew --offline --quiet :builtins:fish-highway:worldgenDistributionServer :builtins:fish-highway:worldgenDistributionClient -Pworldgen.development=true
bash gradlew --offline --quiet :builtins:fish-highway:worldgenPrefetchBenchmark
```

开发模式解包测试 Mod，以目录加载。发行模式从 mods 目录加载 JAR，不传开发标志，不把测试输出或源码目录放在游戏类路径上。两者均使用同一 FishLoader 合并包。每个入口使用四个 JVM，分别验证四维度经典档写入、六维度扩展档创建、扩展档重开和移除扩展后经典档复读。集成服创建扩展档后，在同一 JVM 再开一个同种子新档，检查会话归属和玩家修改隔离。

原始证据按 `build/modules/fish-highway/reports/worldgen-m5/{dev,release}-<run-id>/{Server,Client}/` 保存。各阶段的 .sha256 记录输入包，.passed 记录加载来源与 Java 版本。专服另存 .classes 和 .host-types。离线图形夹具阻止外部连接，Realms 和皮肤下载失败不参与世界生成断言。

### 专服类加载边界

在没有任何扩展维度的 R196 经典对照中，JVM 已加载合并宿主的 net.minecraft.Minecraft 和 WorldClient。载入扩展前后这两项记录相同。验收逐阶段拒绝加载测试客户端入口、Highway 的 game.client 包、NeoForge 客户端包、LWJGL、RenderGlobal、WorldRenderer 和 EntityRenderer。此检查覆盖所列实现，无法据此宣称整个 R196 宿主没有解析任何客户端类型。

### 回归入口

```sh
bash gradlew --offline --quiet checkEventApi compileSmokeTestJava :builtins:fish-highway:test checkWorldgenPacks checkBuiltinBoundaries checkBuiltinIndex gameTest :builtins:fish-highway:worldgenRoundTrip launchTest --tests '*LaunchTest.worldgen*' --tests '*LaunchTest.highwayNetworkRoundTrip' checkDistribution
bash gradlew --offline --quiet :builtins:fish-highway:test :builtins:fish-highway:worldgenRoundTrip -Pworldgen.prefetch=true
bash gradlew --offline --quiet worldgenClientFrames worldgenMultiplayer
JAVA_TOOL_OPTIONS=-Dfish.highway.terrainPrefetch=true bash gradlew --offline --quiet worldgenClientFrames worldgenMultiplayer -Pworldgen.accelerator=../fish-client-performance/build/libs/fish-client-performance-0.1.000.jar
```

### R196 回归记录

M4 基线提交为 5b1da57f，本批使用其上的 M5 工作树。macOS arm64、Apple M2 Pro、Java 25.0.3、FishLoader 4.2.0。合并包 SHA-256 为 `41d6d93104f2d1335b024f1979d21bd691a62676033aa646303a2caadff081fb`。未发布到外部仓库。

| 范围 | 环境和配置 | 结果与证据 |
| --- | --- | --- |
| T01–T13、T17 | 模块、开发专服 | 176 项中 175 通过，仅 mapped195 跳过。预取开关各运行一次建档重开，开启时 2 次领取、1 次运行中接管、重开 2 次撤销。GameTest 4 项和 launchTest 选定的 7 项通过 |
| 发行包 | 普通包和合并包 | checkEventApi、compileSmokeTestJava、checkWorldgenPacks、checkBuiltinBoundaries、checkBuiltinIndex、checkDistribution 通过 |
| T14–T16 | 开发专服，OpenGL 和 Vulkan 各一客户端，无加速器，预取关闭 | 双客户端 13 个阶段及 6 对同机位画面通过，联机目录 run-1079096351519299812 |
| T14–T16 | 同上，加速器 0.1.000，预取开启 | 同样通过，联机目录 run-1608155569258791393。两组同时改变了加速器与预取开关，只作兼容回归 |
| 其他平台 | R195、Windows RTX | 未测，缺少 R195 映射与对应显卡。未将当前平台结果外推 |

联机目录位于 `build/smoke/worldgen-multiplayer/`。两套画面对比分别位于 `build/smoke/worldgen-grid/comparison.csv` 和 `build/smoke/worldgen-grid-accelerated/comparison.csv`。联机飞行主要在自定义生成器维度完成，不能用作噪声预取命中率样本。

### T18 结果

开发目录和发行 JAR 两种模式均在 R196 专服和 OpenGL 集成服完成 classic、create、reopen、return，合计 16 个进程通过。四组扩展档使用相同的加载器、游戏、观察器和外部维度 Mod 包摘要。集成服另在 create 中完成同 JVM 换档，在 reopen 中由服务端把玩家依次移至 A、B，客户端检查 Y=318 和 Y=255 的已保存光源及对应渲染区段，等待 ServerStoppedEvent 后退出。专服类加载结论见上文。四组均使用默认同步配置。

| 模式 | 专服 | 集成服 | reports/worldgen-m5 下的记录 |
| --- | --- | --- | --- |
| 开发目录 | 通过 | 通过 | dev-6aa32ffe-bcaa-4375-8b1a-3127e45b677e |
| 发行 JAR | 通过 | 通过 | release-45594a15-173b-4ea4-bc46-1852feb0f786 |

### 预取性能与发行默认值

[PrefetchBenchmark](../src/test/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/PrefetchBenchmark.java) 使用 seed 42，移除 ridge 的 material_rule 以满足正式预取筛选。每种模式各预热 16 列，再按同一乱序生成 81 列，每批最多 4 列。全部 243 列预取回放与该配置的同步结果逐列相同。原始记录为 prefetch-14792515213968346648。以下时间单位均为毫秒。

| 工作线程 | 主线程单列 p50 | p95 | p99 | 各批提交至就绪耗时之和 | 主线程生成或领取回放总耗时 | 工作线程计算与主线程回放合计 CPU |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 同步 | 14.10 | 14.85 | 16.27 | 0 | 1147.36 | 1138.72 |
| 1 | 0.60 | 0.69 | 0.72 | 1130.70 | 49.37 | 1169.69 |
| 2 | 0.58 | 0.64 | 0.69 | 599.85 | 47.87 | 1197.24 |
| 4 | 0.59 | 0.69 | 1.07 | 300.01 | 48.53 | 1163.96 |

基准等待每批全部就绪后才计领取与回放，模拟全部命中。CPU 统计只计工作线程 compute 与主线程生成或领取回放，不含调度轮询、摘要、光照、磁盘和网络。主线程耗时下降，计算 CPU 未下降。尚无代表性玩家路线的命中率、浪费列数及整服 tick 收益数据。发行默认保持预取关闭。关闭时使用原同步路径，无需转换存档。
