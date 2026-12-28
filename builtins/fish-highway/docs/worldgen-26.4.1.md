# Highway 世界生成接口对照 · Minecraft 26.4.1

[总体设计](worldgen.md) · [实施方案](worldgen-implementation.md) · [存档与网络规范](worldgen-formats.md) · [实施清单](worldgen-tasks.md)

基准为本地 `NeoForge-26.4.x/gradle.properties` 的 `minecraft_version=26.4.1`、`neoform_version=1`。下文按 `projects/base/src/main/java/net/minecraft/` 查原版声明，按 `projects/neoforge/src/main/java/net/minecraft/` 核对补丁，客户端专用类在 `projects/neoforge/src/client/java/net/minecraft/`。表中的目标名属于设计，不能据此判断 4.2.0 已经导出对应类型。

新接口沿用上游类名、大小写、方法名和坐标语义。下文列出的 Java 签名是上游对照，Highway 的泛型状态、资源键、同步入口和 MITE 宿主类型可由适配层转换。验收分别检查名字、参数和行为。保留 4.2.0 既有签名，避免只靠返回类型区分重载。宿主 Mixin 继续使用 R195/R196 实际目标名和描述符。

## 现有入口如何接入

| Highway 4.2.0 入口 | 26.4.1 目标类与方法 | 适配职责 |
| --- | --- | --- |
| Dimensions.register / Source.load / Factory | dimension.LevelStem.type、generator | Highway 继续负责注册、按档分配 ID 和目录。LevelStem 只描述绑定结果 |
| ChunkGenerator.buildTerrain | ChunkGenerator.buildTerrain | Highway 当前采用同步参数，生成结果写入 ChunkAccess |
| ChunkGenerator.possibleBiomes / getNoiseBiome | BiomeSource.possibleBiomes、NoiseBiomeResolver.getNoiseBiome | 采样使用绝对 quart 坐标 |
| BiomeLibrary.decode | BiomeSource.CODEC、BiomeSources.bootstrap、BiomeSource.createResolver | 分离类型注册、数据解码与种子绑定 |
| WorldgenPipeline.build / decorate | NoiseBasedChunkGenerator.buildTerrain、ChunkGenerator.applyBiomeDecoration | 执行基础地形与装饰，保留 TerrainCache 和跨块裁剪 |
| WorldgenPipeline.locate / IChunkProvider.findClosestStructure | ChunkGenerator.findNearestMapStructure | 兼容旧方法，同时覆盖尚未生成的区域 |
| IChunkProvider.getPossibleCreatures | ChunkGenerator.getMobsAt | 先查结构覆盖，再按三维群系查询 |
| MemoryRegion / GenerationRegion | server.level.WorldGenRegion | 保留离线测试实现，宿主侧复用相同边界校验 |

以下包名以 `net.minecraft` 为根。`dimension`、`chunk`、`biome`、`lighting` 和 `levelgen` 为 `world.level` 下的子包。表中多个目标方法表示职责拆分，旧方法可继续委托，不做全局文本替换。

## 生成与加载

源码目录为 `world/level/chunk/status`。由 `ChunkPyramid.getStepTo(ChunkStatus)` 取得 `ChunkStep`，经 `ChunkStep.apply` 分派到 `ChunkStatusTasks`。任务的公共形参是 `WorldGenContext, ChunkStep, StaticCache2D<GenerationChunkHolder>, ChunkAccess`，返回 `CompletableFuture<ChunkAccess>`。下表列出生成路径额外声明的直接依赖，半径以区块计。每一步还继承前一步的要求。

| ChunkStatus | ChunkStatusTasks 方法 | 主要调用 | 额外依赖及方块写入半径 |
| --- | --- | --- | --- |
| EMPTY | passThrough | 准备 ProtoChunk | 无 |
| STRUCTURE_STARTS | generateStructureStarts | ChunkGenerator.createStructures | 无 |
| STRUCTURE_REFERENCES | generateStructureReferences | ChunkGenerator.createReferences | STRUCTURE_STARTS 8 |
| NOISE_BIOMES | generateNoiseBiomes | ChunkGenerator.createNoiseBiomes | EMPTY 8 |
| BIOMES | upscaleBiomes | ChunkGenerator.createBiomes | NOISE_BIOMES 1 |
| TERRAIN | buildTerrain | NoiseBasedChunkGenerator.buildTerrain → ChunkTerrainBuilder.fillChunk | STRUCTURE_STARTS 8，写 0 |
| FEATURES | generateFeatures | ChunkGenerator.applyBiomeDecoration | STRUCTURE_STARTS 8、TERRAIN 1，写 1 |
| INITIALIZE_LIGHT | initializeLight | ThreadedLevelLightEngine.initializeLight | 无 |
| LIGHT | light | ThreadedLevelLightEngine.lightChunk | INITIALIZE_LIGHT 1 |
| SPAWN | generateSpawn | ChunkGenerator.spawnOriginalMobs | FEATURES 1 |
| FULL | full | LevelChunk.runPostLoad、registerAllBlockEntitiesAfterLevelLoad、registerTickContainerInLevel | 主线程完成 |

`ChunkPyramid.LOADING_PYRAMID` 在结构起点阶段调用 `loadStructureStarts`，在 FEATURES 调用 `dropNoiseBiomes`，保留初始化光照、光照和 FULL。其余阶段透传。Highway 的 `ChunkScheduler.Stage`、`WorldgenPipeline.request` 和 `finishTarget` 是已有实现入口。适配时保留每个装饰源独立读快照、只向目标块合并的保证。写半径 1 不等于整个任务只需读取 3×3。

## 生成器与维度

`world/level/dimension/LevelStem` 的上游类型为 `LevelStem(Holder<DimensionType> type, ChunkGenerator generator)`。4.2.0 的 `LevelStem.Generator` 保存未绑定的资源引用，继续用于解码。按档绑定后使用 `world/level/chunk/ChunkGenerator` 的方法。下列声明省略修饰符与参数名，保留参数顺序。

```java
ChunkGeneratorStructureState createState(HolderLookup<StructureSet>, RandomState, long)
BiomeSource getBiomeSource()
CompletableFuture<ChunkAccess> createStructures(HolderGetter.Provider, ChunkGeneratorStructureState, StructureManager, ChunkAccess, StructureTemplateManager, ResourceKey<Level>)
void createReferences(WorldGenLevel, StructureManager, ChunkAccess)
CompletableFuture<ChunkAccess> createNoiseBiomes(RandomState, Blender, ProtoChunk, PalettedContainerFactory)
CompletableFuture<ChunkAccess> createBiomes(NoiseBiomeResolver, RandomState, ChunkAccess)
CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess, Blender, RandomState, StructureManager, @Nullable WorldGenRegion, Set<Holder<Biome>>)
void applyBiomeDecoration(WorldGenLevel, ChunkAccess, StructureManager)
void spawnOriginalMobs(WorldGenRegion)
WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(Level, StructureManager, MobCategory, BlockPos)
@Nullable Pair<BlockPos, Holder<Structure>> findNearestMapStructure(ServerLevel, HolderSet<Structure>, BlockPos, int, boolean)
NoiseColumn getBaseColumn(int, int, LevelHeightAccessor, RandomState)
int getFirstFreeHeight(int, int, Heightmap.Types, LevelHeightAccessor, RandomState)
int getFirstOccupiedHeight(int, int, Heightmap.Types, LevelHeightAccessor, RandomState)
int getMinY()
int getGenDepth()
int getSeaLevel()
```

- `world/level/levelgen/NoiseBasedChunkGenerator` 的构造参数为 `BiomeSource, Holder<NoiseGeneratorSettings>`。由 `generatorSettings()` 访问配置，`NoiseGeneratorSettings.noiseSettings()` 给出范围，`noiseRouter()` 与 `materialRule()` 提供密度和材料规则。用 `RandomState.createForGenerator` 按种子构造上下文。
- 地形内部按 `generateCarvingMask → ChunkTerrainBuilder.fillChunk → fillColumn` 组织。前者是生成器私有方法。保留 `NoiseColumn.scheduleFluidUpdateForIndex` 表达的更新意图，装饰后过滤失效位置，再经 `markPosForPostProcessing` 或计划刻入口提交。两者的执行时机不同。
- `server/level/WorldGenRegion` 用 `isWithinWriteZone`、`ensureCanWrite`、`getBlockState`、`setBlock` 限制跨块访问。装饰排序用 `FeatureSorter.buildFeaturesPerStep`，放置用 `PlacedFeature.place`。NeoForge 补丁的 `ChunkGenerator.refreshFeaturesPerStep()` 标为内部方法，Highway 冻结快照时重建排序。
- `ChunkGeneratorStructureState.possibleStructureSets()` 返回已过滤集合。`StructurePlacement.isStructureChunk` 和 `getLocatePos` 用于枚举，`StructureManager.checkStructurePresence` 检查起点。定位末参为 `createReference`，只读查询不增加引用。模板由 `StructureTemplate.load` 读取，`StructureBlockInfo` 保留 NBT，`processBlockInfos`、`placeInWorld`、`StructureStart.placeInChunk` 负责处理和放置。

## 高度与区段

| 4.2.0 或宿主入口 | 26.4.1 对应名 | 必须保持的语义 |
| --- | --- | --- |
| HeightRange.minY / height / endY | world.level.LevelHeightAccessor.getMinY / getHeight / getMaxY | getMaxY 为 endY 减 1 |
| contains / sectionCount | isInsideBuildHeight、isOutsideBuildHeight、getSectionsCount | 注意 Sections 是复数 |
| sectionIndex | getSectionIndex、getSectionIndexFromSectionY、getSectionYFromSectionIndex | 上游只换算，Highway 在访问前检查边界，旧 sectionIndex 保留越界异常 |
| Chunk.getBlockStorageArray | ChunkAccess.getSections、getSection | 按相对索引访问 LevelChunkSection，getMinSectionY 和 getMaxSectionY 是绝对段号 |
| NoiseSettings.clampToHeightAccessor(HeightRange) | NoiseSettings.clampToHeightAccessor(LevelHeightAccessor) | 旧重载返回 Optional，目标重载返回 NoiseSettings，物理范围和噪声范围分开 |
| Heightmap.getFirstAvailable | Heightmap.getFirstAvailable、getHighestTaken | 前者为首个可用 Y，后者为前者减 1。上游使用局部 XZ，旧实现接受世界 XZ，适配处转换 |
| 地表、海床和遮挡高度 | Heightmap.primeHeightmaps、copyHeightmap、update | ChunkAccess.getHeight(type,x,z) 给出最高命中 Y，WorldGenRegion.getHeight(type,x,z) 返回首个可用 Y |

`Heightmap.Types` 使用 `WORLD_SURFACE_WG`、`OCEAN_FLOOR_WG`、`WORLD_SURFACE`、`OCEAN_FLOOR`、`MOTION_BLOCKING`、`MOTION_BLOCKING_NO_LEAVES`。降水查询保留 MITE 语义。空列以首个可用 Y 等于 getMinY() 判定。

## 两种群系数据

源码位于 `world/level/biome` 和 `world/level/chunk`。四个键按 `BiomeSources.bootstrap` 对应 `fixed → FixedBiomeSource`、`checkerboard → CheckerboardColumnBiomeSource`、`multi_noise → MultiNoiseBiomeSource`、`the_end → TheEndBiomeSource`。

| 阶段 | 数据与接口 | 坐标 |
| --- | --- | --- |
| 绑定 | BiomeSource.collectPossibleBiomes()、possibleBiomes()、createResolver(Climate.Sampler) | 候选集合与采样器分离 |
| 粗采样 | BiomeSource.createResolverForChunk(sampler,minQuartX,minQuartY,minQuartZ,quartSizeX,quartSizeY,quartSizeZ) | 起点与尺寸都以 quart 为单位 |
| 原始群系 | NoiseBiomeChunk.fillSections、NoiseBiomeResolver.getNoiseBiome、PalettedContainerFactory.createForNoiseBiomes | 每段 64 个样本，绝对 quart 输入，垂直钳制 |
| 缩放 | CachedChunkBiomeResolver.fillSection、BiomeManager.getBiome、BiomeResolver.getBiome | 输入为方块坐标。缓存与逐点采样应得到相同结果 |
| 最终群系 | PalettedContainerFactory.createForBiomes、LevelChunkSection.getBiomes / getBiome、ChunkAccess.getBiome | 每段 4096 个逻辑位置。区段内用局部方块坐标，区块接口用世界方块坐标 |

26.4.1 的 `SerializableChunkData` 写入最终 `biomes`，仍持有原始数据的 `ProtoChunk` 可另写 `noise_biomes`。`generateFeatures` 会调用 `dropNoiseBiomes`。Highway 按原提案保留原始样本用于重建，必须在清理临时对象前取得独立快照，禁止把 64 项直接交给最终群系容器。若允许逐方块编辑最终群系，64 项无法无损表示，需另定版本保存覆盖值。旧 `ChunkSource.biome(x,z)` 继续只做投影。

## 存储、同步与客户端

| 责任 | 26.4.1 类与方法 | Highway 接入点 |
| --- | --- | --- |
| 提交 | ChunkAccess.setBlockState、setBlockEntityNbt、setStartForStructure、addReferenceForStructure、getBlockTicks、getFluidTicks，ProtoChunk.addEntity | 旧 Writer.set 接收局部 XZ，转换为世界 BlockPos 后交给受控收集器 |
| 存盘 | chunk.storage.SerializableChunkData.copyOf、write、parse、read，IOWorker.store、loadAsync、synchronize | 在旧 Anvil 解析前分流，独立校验区域记录和异步写结果。NeoForge 补丁另保留 attachmentData、auxLightData |
| 光照 | lighting.LevelLightEngine.checkBlock、updateSectionStatus、queueSectionData、runLightUpdates | getMinLightSection 为最低段减 1，getLightSectionCount 比物理段数多 2，getMaxLightSection 是排他上界。24 个物理段对应光照段范围 [-5,21) |
| 访问与变更 | server.level.ServerChunkCache.getChunkNow、blockChanged，ChunkHolder.blockChanged、sectionLightChanged、broadcastChanges | 无加载查询和按区段收集变更分开，禁止扩展维度重复发送旧包 |
| 客户端缓存 | client.multiplayer.ClientChunkCache.replaceWithPacketData、replaceBiomes、drop | 先完整校验，再更新缓存。只更新群系时失效对应网格 |
| 网格 | client.renderer.ViewArea.minSectionY、maxSectionY、sectionCount、repositionCamera、getRenderSectionAt | R196 RenderGlobal、WorldRenderer 仍为 Mixin 目标 |
| 重绘 | client.renderer.extract.LevelExtractor.setBlockDirty、setBlocksDirty、setSectionDirty、setSectionDirtyWithNeighbors | 接收绝对段坐标，垂直越界裁剪，禁止首尾折返 |

包类位于 `network.protocol.game`。下表是消息职责与方法名的对照，Highway 继续走自己的协商与编码。客户端处理类为 `ClientPacketListener`，服务端为 `ServerGamePacketListenerImpl`。

| 旧入口 | 目标包名 | 处理方法 |
| --- | --- | --- |
| 51、56 | ClientboundLevelChunkWithLightPacket | handleLevelChunkWithLight |
| 52、97 | ClientboundSectionBlocksUpdatePacket | handleChunkBlocksUpdate |
| 53 | ClientboundBlockUpdatePacket | handleBlockUpdate |
| 方块实体 | ClientboundBlockEntityDataPacket | handleBlockEntityData |
| 光照 | ClientboundLightUpdatePacket | handleLightUpdatePacket |
| 群系 | ClientboundChunksBiomesPacket | handleChunksBiomes |
| 卸载 | ClientboundForgetLevelChunkPacket | handleForgetLevelChunk |
| 14 | ServerboundPlayerActionPacket | handlePlayerAction |
| 15 对方块使用 | ServerboundUseItemOnPacket | handleUseItemOn |

局部坐标 (x=3,y=15,z=4) 的 `core.SectionPos.sectionRelativePos` 为 `0x34F`，用 `sectionRelativeX`、`sectionRelativeY`、`sectionRelativeZ` 解码。同一位置在 16³ 容器中的 `Strategy.getIndex` 为 `0xF43`。将这两个值分别固定为网络和存储测试向量。
