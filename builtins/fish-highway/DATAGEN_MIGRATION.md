# Fish Highway 数据生成对齐 NeoForge 26.4

客户端、服务端和 Datagen 的包发现、过滤、语言加载及 R196 限制见[资源加载审计 R0–R8](RESOURCE_LOADING_AUDIT.md)。

**进度 API 以 [Advancement 设计](ADVANCEMENT_MIGRATION.md) 为准。** 直接对齐 NeoForge 26.4，删除 `AdvancementDefinition` 和所有 Highway 旧进度入口，不保留兼容层。下文阶段 3 的实现与验收记录描述切换前的状态。

阶段 3 已按 R196 现有能力收尾。配方、独立进度和战利品表已通过注册表生成，运行时已验证合成、进度、掉落和配方优先级。第 4.4 节记录验收范围和差异。阶段 2 的 Mod 生成、校验和发布流程已接入。完整 26.4 分层与原版资源入口仍受宿主限制，未通过全量对齐验收。基准取工作区 `NeoForge-26.4.x`，其 `gradle.properties` 标注 Minecraft 26.4.1、NeoForm 1、Java 25。以下路径以各自仓库根目录为起点。对照时使用已打补丁的 `projects/neoforge` 和 `src`，不要拿 `projects/base` 或旧快照的文档推断行为。

### 实施进度

- 阶段 5.0 已接入原生客户端包栈。5.1 已迁移声音生成、事件合并、选声和 Paulscode 调用，字幕仍缺聊天组件和 HUD。5.2 已接通五种图集来源、条件生成、包栈解码和 R196 拼接，物品模型类型表受现代烘焙接口阻塞。5.3 已接通粒子描述生成、关联注册和 R196 活跃粒子帧集重载。5.4 已接入模型模板、材质、父模型纹理槽解析、完整状态遍历、普通模型收集器、条件解析、资源自动发现、逐状态覆盖、已知对象校验和 ItemBlock 自动补全，方块状态与物品定义的完整生成仍受烘焙接口阻塞。5.5 已接入纯文本生成、客户端翻译和独立服务端英文重载，结构化组件及字幕显示尚未接入。5.6 已完成调用点清理和示例打包验证。详见[客户端资源设计及验证记录](DATAGEN_CLIENT_RESOURCES.md)。第 6 节列出对齐目标，专题文档按依赖安排实施批次，区分生成、包加载和 R196 实际消费。阶段 4 的收尾范围见第 5.19 节。

- 阶段 4 已接入全局战利品修改器的逐文件生成、加载和按优先级执行。第 5.3 节记录 R196 的重载边界和世界修改器缺口。结构修改器的注册、生成和刷怪执行已接通，第 5.5 节记录宿主差异。群系刷怪列表和成本已接入环境属性，群系数据生成和网络同步使用不同的属性 Codec，详情见第 5.6 节。第 5.7 节记录气候和特殊效果字段的迁移，第 5.8 节记录高度和浮点提供器，第 5.9 节记录雕刻器，第 5.10 节记录放置修改器，第 5.11 节记录方块状态编解码，第 5.12 节记录方块状态提供器，第 5.13 节记录方块谓词，第 5.14 节记录地形计划的注册表绑定，第 5.15 节记录特征引用和执行绑定，第 5.16 节记录嵌套放置和选择器，第 5.17 节记录群系生成设置，第 5.18 节记录群系修改器注册与执行。第 5.19 节记录阶段 4 收尾审计。

- 阶段 3 已移植 [RecipePrioritiesProvider](src/main/java/net/neoforged/neoforge/common/data/RecipePrioritiesProvider.java)。[RecipePriorityManager](src/main/java/net/neoforged/neoforge/common/crafting/RecipePriorityManager.java) 按包栈读取，用不可修改的 Object2IntMap 保存 ResourceKey<Recipe<?>> 对应的优先级。R196 仍把优先级与配方索引一起发布，未引入独立重载监听器。分层测试覆盖 replace、覆盖同键和负数。双端 WorldgenProbe 用生成物验证两件铜锭的匹配顺序，加载后从 example:cut_copper 切到 example:trim_copper，移除后恢复。
- [Recipe](src/main/java/net/minecraft/world/item/crafting/Recipe.java) 已接入 DIRECT_CODEC、KEY_CODEC、CODEC、LIST_CODEC。CraftingPacks 用注册表分派标准与机器配方，合成和熔炼的规范化校验及公开同步清单也使用 DIRECT_CODEC。生成侧可通过 `event.add(Registries.RECIPE, ctx -> ...)` 注册，运行时仍由 CraftingPacks 构建索引。网络使用 R196 的公开清单，缺少各序列化器的 STREAM_CODEC。
- [ExampleData](../../src/main/test/datagen/java/example/ExampleData.java) 通过 `event.gatherFor("example", "workshop").recipe(ExampleRecipes::new)` 注册。RecipeProvider.asBootstrap 使用单个配方注册表。RecipeOutput 委托查询和带条件的 register，RecipeOutputWrapper 保留作用域栈、独立条件包装和默认命名空间。ShapedRecipeBuilder、ShapelessRecipeBuilder 使用 HolderGetter、ItemLike、Ingredient 和 ItemStackTemplate。已删除 RecipeDefinition、CraftingDefinition、SmeltingDefinition、acceptEncoded 和临时传入 MapCodec 的接口。
- [WorkshopRecipes](../../src/main/test/datagen/java/example/WorkshopRecipes.java) 在生成和运行时共用机器配方、两套序列化器和批量原料注册。WorldgenProbe 把生成的 cut_copper 和 trim_copper 放到 example 命名空间，以匹配优先级文件。价格和报价也取自生成包。RegistryGathererState 用 EmptyTagLookupWrapper 处理克隆时尚未绑定的标签，服务端校验标签文件。
- [ShapedRecipe](src/main/java/net/minecraft/world/item/crafting/ShapedRecipe.java)、ShapelessRecipe 与 SmeltingRecipe 直接使用 Ingredient 和 ItemStackTemplate，运行时已移除 RecipeDefinition 依赖。数据包在加载索引时检查结果栈。ShapedRecipePattern 保留 26.4 符号解析、裁边和镜像匹配。R196 的输入保留完整网格以维持修理和余料槽位，匹配时枚举偏移。宿主保留 CraftingRecipe 原生包装、工作台等级、熔炼热量及原生子类型，未实现烹饪时间和经验。
- R196 不使用配方解锁。已删除进度中的配方奖励、引用校验和玩家解锁记录接口。普通进度仍支持获得物品和完成合成两类触发器。
- [LootTableProvider](src/main/java/net/minecraft/data/loot/LootTableProvider.java) 通过 SingleRegistryBootstrap 注册。LootTableSubProvider.Factory 创建子生成器，Context.accept 返回 Holder.Reference。Builder 和 Context 的条件一同写入注册表补丁。生成和运行统一使用 ContextKey 与 ContextKeySet。必需表通过前向引用校验，整组表完成绑定后检查递归、参数使用和资源引用。每张表生成 random_sequence，使用与 26.4 相同的 UTF-8 MD5 全部 128 位检查种子冲突。R196 的 LootContext 仍从世界随机源或调用方取随机数，缺少按世界持久化的 RandomSequence。子表引用仍使用键或内联表，未支持 26.4 的表集合。方块和实体子生成器缺少 FeatureFlagSet 和完整原版辅助方法。
- [AdvancementProvider](src/main/java/net/minecraft/data/advancements/AdvancementProvider.java) 通过 event.advancement 注册，使用 AdvancementSubProvider 和 Advancement.Builder。父子关系在注册表收齐后检查，图标、背景、合成目标等引用沿用输出条件。已删除旧 ConditionalOutput 接口。R196 缺少 26.4 完整 Advancement、DisplayInfo、触发器注册表、伤害类型谓词等模型，无法直接编译依赖这些类型的上游源码。
- 阶段 3 的宿主限制。旧 SimpleCookingRecipeBuilder 和 BrewingRecipeBuilder 已删除。当前直接注册 SmeltingRecipe、BrewingRecipe，R196 缺少 26.4 的烹饪时间、经验、药水注册表和容器转换体系。未实现这些 Builder、锻造、切石、方块族等依赖宿主的入口。ComponentData 暂用于战利品、流体谓词和组件注册，配方不再依赖它。第 4.2 节保留上游 Builder 清单用于后续对照。

本轮范围及重构决策见[迁移范围审计](DATAGEN_SCOPE_AUDIT.md)。

- 资源加载 R1 已完成。`fish-resource` 现在双端启用，五个客户端 Mixin 仍只在客户端应用。`fish-highway` 显式依赖它。[ModResourceManager](../../src/loader-compat/java/net/xiaoyu233/fml/ModResourceManager.java) 按 Loader、已启用内置模块、外部 Mod 的注册顺序记录来源，再分别筛选 `assets` 和 `data`。服务端取消按 Mod ID 排序和 Highway 特判。同一 Mod 的多个根按类路径逆序交给读取方。Loader 共享目录只提供 assets，内置模块的私有目录位于 `META-INF/fishloader/builtins/<id>/`。
- 资源加载 R2 的公共接口已迁入 [fish-resource](../fish-resource/src/api/java)，保留包名。Identifier、KnownPack、StreamCodec 与 PackResources、Resource、ResourceProvider、ResourceManager、CloseableResourceManager 一起由父加载器导出。Utf8String 和 VarInt 复用 R196 的 DataInput、DataOutput 与严格解码检查，ByteBufCodecs 仍归 Highway。fish-legacy 直接依赖 fish-resource 以使用 Identifier。
- R3 已移植 [FallbackResourceManager](../fish-resource/src/api/java/net/minecraft/server/packs/resources/FallbackResourceManager.java) 和 [MultiPackResourceManager](../fish-resource/src/api/java/net/minecraft/server/packs/resources/MultiPackResourceManager.java)。客户端资源重构 R1 已将二者及 ResourceFilterSection、IdentifierPattern 统一放入 fish-resource 的共享 API。依赖处理见[资源审计](RESOURCE_LOADING_AUDIT.md#r1-共享资源管理器)。保留 NeoForge 对同一条过滤规则同时匹配命名空间和路径的修正。[测试](src/test/java/net/minecraft/server/packs/resources/MultiPackResourceManagerTest.java) 覆盖过滤包、覆盖顺序、单文件与资源栈的元数据差异及关闭行为。
- R4 部分完成。[FileUtil](../fish-resource/src/api/java/net/minecraft/util/FileUtil.java) 的资源路径方法和 [OverlayedPackResources](../fish-resource/src/api/java/net/minecraft/server/packs/OverlayedPackResources.java) 位于 fish-resource。服务端 JSON 索引在加入资源时用 decomposePath 校验路径段。覆盖包将后声明的覆盖层排在前面，单文件查找与列举采用相同顺序，根文件和包元数据由主包提供。资源管理器只看到一个包。游戏重载仍使用原读取器。生成流程在 R5 接入。
- R4 的 PackType 已实现 [StringRepresentable](../fish-resource/src/api/java/net/minecraft/util/StringRepresentable.java)，普通序列化使用名称，压缩模式使用数字 ID。fromEnum 按枚举序号编码，fromValues 按提供的数组顺序编码。Util.createIndexLookup 使用 JDK HashMap。上游 ExtraCodecs.idResolverCodec 和 orCompressed 的 Codec 实现暂时私有化到 StringRepresentableCodec，避免引入 Highway 的 HolderSet 依赖。包来源装饰随聊天系统暂缓。保留 R196 的 EnumChatFormatting 映射。
- 按[资源加载审计](RESOURCE_LOADING_AUDIT.md)第 1 步，fish-resource 已提取 PackMetadataResources 和 AbstractPackMetadataResources，按需读取并缓存 pack.mcmeta。实现了 [PathPackResources](../fish-resource/src/api/java/net/minecraft/server/packs/PathPackResources.java)，借用目录或 Loader 已挂载的文件系统。目录版保留 MC_DEBUG_ENABLED、MC_DEBUG_VALIDATE_RESOURCE_PATH_CASE 开关，以 fabric.development 判断开发环境，非法路径记录日志，不触发 IDE 暂停。另对目录命名空间及传给 listPath 的路径段做校验。
- [真实包测试](src/test/java/net/minecraft/server/packs/resources/PackReadersTest.java) 用目录和不含目录项的挂载 JAR验证同一套资源、过滤、两层覆盖、侧车元数据及关闭行为。测试按版本手动组合供应来源。尚未实现 Pack.ResourcesSupplier、完整组件校验及展示。构造器接收 String packId 和 Optional<KnownPack>，沿用 packId()、knownPackInfo()，暂未实现依赖聊天组件的 location()。
- R5 的版本与依赖包读取已接入。[DetectedVersion](../fish-resource/src/api/java/net/minecraft/DetectedVersion.java)、SharedConstants、WorldVersion、DataVersion、PackFormat 和 InclusiveRange 共同位于 fish-resource。注册表启动和 DataGeneratorConfig 分别调用 tryDetectVersion。KnownPack.vanilla 读取当前版本 ID。保留 Highway 的 ExtraCodecs 方法，依赖注册表以外的范围和列表编解码实现共用 ResourceCodecs。
- R196 适配约定为版本 ID 1.6.4-mite-r196、协议 78、独立数据系列 mite 和版本号 196。后两项是加载器的版本标识，不代表已移植 DataFixer 或变更存档格式。默认采用当前时间作为内置版本的构造时间。资源包格式 104.0、数据包格式 129.0 取自 26.4.1。仅探测 META-INF/fishloader/version.json，避免误取其他依赖的根 version.json。平台的 minecraft 和 mite 版本及原生握手保持不变。
- [ResourcePackLoader](src/main/java/net/neoforged/neoforge/resource/ResourcePackLoader.java) 的 openModPacks 读取 Loader 的包根，按 Mod ID 排除生成目标。Loader 已挂载的 JAR 与目录共用 PathPackResources，多根用 FixedPathPackResources 保留首根优先。依赖包缺少元数据时跳过，格式解析失败时按上游尝试只读描述。按版本追加原版和 NeoForge 覆盖层。描述保留原始结构，尚无完整组件校验。FeatureFlags.CODEC 尚缺，非空特性标志会记录警告并跳过该包。
- 内置包元数据进入 META-INF/fishloader/builtins/<id>/pack.mcmeta。普通和打包 JAR 都由 checkBuiltinIndex 核对。双端注册探针直接调用 openModPacks 验证目录、归档和目标排除。[多根与元数据测试](src/test/java/net/neoforged/neoforge/resource/ResourcePackLoaderTest.java) 覆盖同名文件和覆盖层版本差异。
- R6 已接入仓库的 runData、checkGeneratedResources 与世界生成夹具。[DataGeneration](../../src/bootstrap/java/net/xiaoyu233/fml/relaunch/DataGeneration.java) 在两个独立 Knot 进程中启动注册。DataMain 把已冻结的内置查询传给 RegistryGathererState，再将合并查询交给生成事件。服务声明中的 modContainerId 负责选择活动事件总线和排除目标包，modId 仍用于输出命名空间。示例分别为 highway_example 和 example。
- [DataGeneratorConfig](src/main/java/net/neoforged/neoforge/data/event/DataGeneratorConfig.java) 分别打开客户端资源和服务端数据，依次加入 R196 已挂载游戏根、显式 existing 目录和非目标 Mod 包。两个管理器在 Provider 完成或生成失败后关闭。GatherDataEvent 可读取所属 ModContainer、输入、标志与两类资源。[示例探针](../../src/main/test/datagen/java/example/ExampleData.java) 检查原版顺序、物品和方块对象身份、依赖配方、手写纹理及目标排除。
- R6 仓库内验证已完成。generateWorldgenFixture 的两端都从 [existing 和 filter](../../src/main/test/datagen/packs) 及 event_peer 归档读取同名标签。纯过滤包隐藏指定资源，原版和 NeoForge 覆盖层在同一 Mod 包中只贡献一份资源。构造与生成失败时保留原始异常，关闭失败不会阻止后续包关闭。SharedOutput 逐步记录成功的文件变更和本次新建的目录，发布失败时逆序恢复，覆盖旧文件变为目录的情况。这只处理进程内异常，不保证断电或进程被杀后的恢复。
- 仓库任务取消 dataDependencies。非标签键通过真实查询校验，modLoaded 以 Loader 为准，标签与文件检查当批输出和资源管理器。数据映射校验保留注册表 ID，仅在找文件时转为目录。两种入口均通过资源管理器校验 assets 和 data 下的资源。协议 3 已移除 --dependencies、示例清单、registrationLookup 和 registerConditions 旁路。条件序列化器随 Mod 注册。

- 阶段 2.1 已移植 [RegistrySetBuilder](src/api/java/net/minecraft/core/RegistrySetBuilder.java)、单表与多表 bootstrap、条件扩展、BootstrapRegistry、EmptyTagLookupWrapper、PatchedRegistry 和 Cloner。删除无参数 build 和带资源管理器的 build。运行时 WorldgenPacks 直接冻结带标签的 MappedRegistry。生成查询只支持引用标签键。父加载器 API 无法引用 Guava 集合，构建期间改用 JDK 有序映射并检查重键，延迟克隆用 AtomicReference 保存目标查询。
- [注册表测试](src/test/java/net/minecraft/core/RegistrySetBuilderTest.java) 覆盖跨表前向引用、条件隔离、父项重绑定和错误收集。客户端和服务端启动夹具用真实静态表克隆物品模板，检查 Holder 身份与组件绑定时点。子包同表增量使用 buildPatch。现有 RegistryGathererState 仍只处理单层，不能据此判定全局分层和输出已完成。
- 阶段 2.2 阻塞在 VanillaRegistries 的实际数据源。R196 的 WorldgenRegistries.Biome 和 Placement 持有 ID，缺少上游 Biome、PlacedFeature 的 Holder 关系和 BiomeFilter 校验。DatapackRegistries.collect 把群系、结构、世界时钟、时间线放在可重载层，上游在世界层。尚无对应的 RegistryDataLoader 注册表目录、原版配方与进度联合 bootstrap、战利品校验。不能直接切换层级，否则会影响存档、重载与同步。
- 阶段 2.4 已接入 WorldVersion、DataVersion、InclusiveRange、[PackFormat](../fish-resource/src/api/java/net/minecraft/server/packs/metadata/pack/PackFormat.java)、OverlayMetadataSection 和 PackOutput。版本初始化见 R5。PackMetadataGenerator 使用 MetadataSectionType 编码，已删除字符串工厂和手写 overlay 方法。缺少 Component 和 FeatureFlags，暂缺 forFeaturePack 两个重载。
- [DataProvider](src/main/java/net/minecraft/data/DataProvider.java) 接入 saveAll、稳定字段顺序、缩进和 SHA-1 写入接口。模型和粒子 Provider 等待全部写入。R196 使用 CompletableFuture 默认执行器，写入异常通过 future 上报，26.4 原版仅记录 IOException。旧条件封装与 CachedOutput 引用检查依然存在。覆盖层仍通过项目的 ConditionalOps 读取条件。
- 阶段 2.4 的 [DataGenerator](src/main/java/net/minecraft/data/DataGenerator.java) 与 [HashCache](src/main/java/net/minecraft/data/HashCache.java) 已移植。Cached、Uncached、PackGenerator 共用 Provider ID、顺序、重复检测和 merge。Cached 使用传入的 WorldVersion 与每个 Provider 的 SHA-1 缓存。没有调用上游静态 Bootstrap.bootStrap()，R196 的游戏注册由 Loader 负责。日志使用 System.Logger。
- Loader 与 FishLoom 的构建协议已升到 3，包含 mainClass、registrationMain、publicationMain。生成、检查和世界夹具各有自己的工作目录。两个端通过独立 JVM 在 build/datagen-workers 下生成，runData 在两端都成功后才发布。每端有独立的 SHA-256 文件归属清单。合并规则见第 2.3 节。
- 协议 3 的 FishLoom 生成与注册检查共用 named 游戏、运行依赖和 main 编译目录。生成额外加载 datagen 源集。临时外部 Mod 使用 R196 intermediary 映射，注册 sample:token、sample:ore 和异名物品 sample:other_ore。两端对照注册实例通过，runData、processResources、checkDataRegistration 和 checkGeneratedResources 通过。缺失的 sample:missing 使服务端任务失败，已发布产物仍通过复验。
- 阶段 2.3 的 Mod 事件按 Loader 顺序在真实总线上派发。独立 datagen 源集仍通过 ServiceLoader 把监听器挂到所属总线。所有容器收到 GatherDataRegistryEntriesEvent，只有目标收到 GatherDataEvent.Server 或 Client。两端都注册数据包条目 Provider。主包使用 `<mod>-global`，子包使用 `<mod>-pack[n]`。
- [RegistryGathererState](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/RegistryGathererState.java) 使用 SingleRegistryBootstrap 和 MultiRegistryBootstrap。自定义表从 NewDatapackRegistryEvent 的声明取 Codec。已删除事件的 `add(key, codec, bootstrap)` 和 `withConditions`，条件随 `ctx.register` 进入 `patchesWithConditions()`。gatherFor 的命名空间只对返回的收集器生效。多表请求按 R196 声明拒绝跨层组合。世界生成类型仍使用现有的生成 Codec 目录，不能直接拿 R196 运行时的群系 Codec 编码生成模型。
- 阶段 2.5 的正式入口使用 DataGeneratorConfig.makeGenerator 和 runAll。同目录合并后执行 Cached，`--uncached` 使用 Uncached。仓库任务默认传入 `--mod example`，支持 `-PdataMod=a,b`、`-PdataFlat`、`-PdataUncached`。未指定 Mod 或请求 minecraft 时明确失败，R196 没有对应的原版生成器。FishLoom 仍使用协议 3，外部项目需指定 modId 或 dataMod。
- [WorkerOutput](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/WorkerOutput.java) 按真实 PackOutput 记录归属和引用。HashCache 只清理独占的 worker 目录。R196 在哈希命中时还核对磁盘内容，避免失败或无缓存运行留下的文件与旧哈希不符。资源管理器关闭成功后才写入本端发布清单。SharedOutput 校验清单，处理双端冲突、发布和回滚。
- 阶段 2.6 已验证仓库内 runData、checkGeneratedResources、checkWorldgenPacks。双端缓存命中时客户端 44 个文件、服务端 56 个文件，均无重写。选择 example 和 fish-highway 分目录执行 Uncached，example 的 65 个发布文件与默认合并产物逐字节一致。单测覆盖缓存命中后丢失依赖、子包、命名空间隔离、未绑定引用和发布回滚。
- 未完成项包括上文 2.2 的 VanillaRegistries 分层、两个原版 Main、ServerPacksSource、客户端外置资产索引与 Pack.ResourcesSupplier。PackResources 仍缺少上游 PackLocationInfo。RegistryGathererState 的合并查询不能替代 DatapackRegistrySets 的两个查询，未创建空的原版层。后续章节中对应条目仍是目标。

- 已接入真实游戏注册链。DeferredRegister 按 BLOCK 和 ITEM 两个事件发布，六种 `registerSimpleBlockItem` 重载使用现有 `ItemBlock`。编译包与运行时共用构造器变换。物品加入回调填充 `Item.BY_BLOCK`，允许异名物品及一个物品对应多个方块。DeferredHolder 按表和键查找真实引用，客户端表与公共表分开查询。
- 已拆分游戏加载和注册。独立 JVM 在 Knot 内调用 `RegistryBootstrap.beginDataGeneration()`，经 `ModEntrypoints.initializeData()` 运行真实主入口和分端入口。生成分支跳过 Loader 本地配置加载、游戏资源重载、网络初始化和 setup。游戏和生成共用 `RegistryManager.postNewRegistryEvent()`、`validateRegistries()` 和 `postRegisterEvents()`。数据包表声明在公共表修改前完成。
- 客户端通过 `ClientRegistryManager` 处理 `minecraft:client_root`、新建表与修改表事件。公共冻结与同步快照完成后，客户端依次注册现有四张原版表和按命名空间排序的扩展表，冻结后触发 `InitializeClientRegistriesEvent`。服务端探针断言未加载客户端管理器和内置表。R196 仍从可写表开始，缺少上游预冻结、解冻流程和部分客户端表。
- 带 Item.Properties 的物品在构造期间向 `BuiltInRegistries.DATA_COMPONENT_INITIALIZERS` 登记声明。原生数字构造器等到注册才有键，加入回调为所有物品补齐 R196 字段提供的默认值。生成端通过 `build(lookup)` 检查待应用组件，不执行 `apply()`。游戏侧仍在启动时首次绑定。服务端完整重载和客户端同步都用本轮 lookup 重新执行初始化器和修改器，待提交时再应用。
- 已接入 [ItemStackTemplate](src/main/java/net/minecraft/world/item/ItemStackTemplate.java)、ItemInstance、ItemInstanceExtension、物品与组件补丁编解码器。双端生成夹具验证模板可在绑定前编码、读取声明的合成余料并查询不需要组件的物品能力，实际创建物品栈仍需绑定。扩展接口、完整默认组件和首次应用时点见第 1.4 节。
- 当前 [启动夹具](../../src/main/test/launch/java/org/moddedmite/fishloader/LaunchTest.java) 的 `dataRegistration` 只观察静态注册结果。目标包 `highwayRegistrationModJar` 仅包含编译后的真实 Mod 和清单，不带预生成资源。常规游戏夹具仍消费 `generateWorldgenFixture` 的产物，不能将其反向作为生成输入。
- 已拆出 [DefaultedRegistry](src/api/java/net/minecraft/core/DefaultedRegistry.java) 和 [DefaultedMappedRegistry](src/api/java/net/minecraft/core/DefaultedMappedRegistry.java)。配置默认键的表使用该实现。BLOCK、ITEM 使用默认表，分别注册真实的 Blocks.AIR、Items.AIR。零槽约束见第 1.3 节。
- 已接入 [ItemLike](src/main/java/net/minecraft/world/level/ItemLike.java)、Block.asItem() 首次查询缓存、两个 Deferred 类型和 CreativeModeTab.Output。默认栈通过 ItemLike 和 Holder 构造，读取已绑定组件。生成时可查询物品身份，但不能提前创建默认栈。
- 1.6 的静态注册检查已经接入 Loader 和 FishLoom，见第 1.6 节。阶段 1 仍有上述宿主差异。`runData` 已拆分工作目录与发布步骤，仓库双端已接入真实静态注册和 DataGeneratorConfig。26.4 的分端 Main 与完整世界查询尚未接入。后文时序为最终验收目标。
- 明确保留 R196 包名和 `net.minecraft.ItemBlock`，无映射改动。对照时将上游 `net.minecraft.world.item.BlockItem` 视为该游戏类。方法名仍为 `registerSimpleBlockItem`、`registerBlocks` 等上游名称。

## 1. 决策与完成条件

一次性切换公开 API、启动方式、资源格式、读回逻辑和示例。删除旧入口、旧重载、旧目录、双读和协议回退。旧 Mod 需要重新编译、重新生成资源。本文中的 Java 片段描述迁移后的调用方式。

**首要验收用例**是同一个 Mod 在游戏和 datagen 中共用注册代码。只在 Mod 初始化时声明一个矿石、对应的方块物品和一个铜锭。两端生成进程都必须能读取注册实例和方块状态。物品注册与默认组件绑定分开验收，详见第 1.4 节。在静态注册完成后，以下断言必须成立。

```java
var ingot = ModItems.COPPER_INGOT.get();
var key = ModItems.COPPER_INGOT.key();
var ref = lookup.lookupOrThrow(Registries.ITEM).getOrThrow(key);
assert ref.isBound();
assert ref.value() == ingot;
assert BuiltInRegistries.ITEM.getValue(key.identifier()) == ingot;
assert BuiltInRegistries.ITEM.listElements().anyMatch(h -> h.value() == ingot);
assert ingot.builtInRegistryHolder() == ref;
assert ModItems.COPPER_INGOT.getDelegate() == ref;
assert ModBlocks.COPPER_ORE.get().asItem() == ModItems.COPPER_ORE.get();
assert ModBlocks.COPPER_ORE.asItem() == ModBlocks.COPPER_ORE.get().asItem();
```

同样检查方块、原版、MITE 和依赖 Mod。跨 JVM 比较键、类型和可观察属性。每个进程只执行一次注册工厂。不能为 datagen 再声明一套对象、扫描源码猜 ID、导入运行时快照或从资源目录推断注册表。

### 1.1 如何判定对齐

1. **保留已有游戏类的包名**。R196 的 `net.minecraft.Item`、`net.minecraft.Block`、`net.minecraft.ItemStack` 继续使用原类。保留相应的 MCP 包路径、Mixin 目标和编译视图，取消全局迁包。新增的类型及 NeoForge API 采用 26.4 的名称和包路径。游戏、生成器与 Mod 始终引用同一批对象，不增加别名类、包装注册表或第二套映射协议。
2. **源码与签名**。同一份外部 Mod 只允许按清单改变已有游戏类的 import 和上述 ItemBlock 类型拼写。对照工具在比较描述符和泛型签名时逐类消去这些包路径差异，保留原始差异供审查。逐项核对简单类名、嵌套关系、继承、可见性、泛型、参数顺序、返回值、重载、字段、枚举、可覆写性和可空语义。Fish 自己的编译包、运行时和 Loom 消费端之间必须原样匹配。跨游戏版本不承诺同一份二进制可运行。
3. **数据与行为**。同一输入在两边生成，比较文件集合、JSON 值、列表顺序、默认字段省略、异常类型和触发时机。再用实际包加载器读回并执行。仅比较 JSON 或只通过 FishLoader 自身的往返测试均不足以验收。
4. **R196 特性**。数字槽位、旧版构造时机、工作台限制、炉温、图集和音频后端由内部实现承接。独有玩法若需要额外数据，使用独立注册的扩展类型及其 Codec。标准 Builder、注册表和序列化格式跟随基准，不引入同义方法或第二套条件键。

### 1.2 从声明到真实实例

外部 Mod 将下列两个 DeferredRegister 注册到本 Mod 的总线。两个类沿用同一外层 Mod 的 `MOD_ID`。

```java
static final class ModBlocks {
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    static final DeferredBlock<Block> COPPER_ORE = BLOCKS.registerSimpleBlock("copper_ore");
}
static final class ModItems {
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    static final DeferredItem<ItemBlock> COPPER_ORE = ITEMS.registerSimpleBlockItem(ModBlocks.COPPER_ORE);
    static final DeferredItem<Item> COPPER_INGOT = ITEMS.registerSimpleItem("copper_ingot");
}
```

| 时机 | 26.4 的行为 | Highway 改动 |
| --- | --- | --- |
| 声明 | 记录键与工厂。尚未发布时可以取键，不能取值 | 对齐 `DeferredHolder(ResourceKey<? extends Registry<R>>, ResourceKey<R>)` 和 `bind(boolean)`。构造时尝试绑定，后续按需重试。读取时找不到注册表抛 `IllegalStateException`，表存在但条目缺失抛 `NullPointerException`。声明来源诊断保留在内部 |
| 方块的 `RegisterEvent` | 创建并发布方块，生成状态定义。此时物品工厂调用次数为零 | 从 [DeferredBlock](src/main/java/net/neoforged/neoforge/registries/DeferredBlock.java) 移除 `form`、`itemDeclaration()` 和配对发布。删除 `preflight` 对两个声明互指的要求。此时不能判定该方块最终没有物品 |
| 物品的 `RegisterEvent` | 执行物品工厂，解析已发布的方块，构造并注册物品 | [DeferredRegister.Items](src/main/java/net/neoforged/neoforge/registries/DeferredRegister.java) 在本事件实际发布方块物品。移除 `registerBlockItem` 专用配对入口和 `DeferredItem.blockDeclaration()`。自定义方块物品走正常物品工厂 |
| 物品加入注册表 | `NeoForgeRegistryCallbacks.ItemCallbacks.onAdd` 调用 `ItemBlock.registerBlocks(map, item)` | 通过 `RegistryManager.getBlockItemMap()` 取得 `Item.BY_BLOCK` 同一张表。回调应在原版、MITE 和 Mod 物品加入时生效，允许覆盖方法登记多个方块。按实际回调顺序写入 |
| 静态注册结束 | `DeferredHolder.getDelegate()` 指向注册表的真实引用，`get()` 返回该引用的值 | 通过内置注册表取得同一 Holder，世界查询也沿用它。保留键所属注册表、标签、组件和序列化所有者语义 |

`registerSimpleBlockItem` 完整保留六个重载。第一组接受 `String name, Supplier<? extends Block>`，第二组接受 `Holder<Block>`。每组分别提供无附加参数、`Supplier<Item.Properties>`、`UnaryOperator<Item.Properties>`。Holder 形式从 `unwrapKey().orElseThrow().identifier().getPath()` 取路径，名称空间归物品的 DeferredRegister。显式名称允许与方块不同。延迟创建属性，应用 `useBlockDescriptionPrefix()`，经 `registerItem` 设置物品自己的键。检查 [Item$Properties](src/main/java/net/minecraft/Item$Properties.java) 的嵌套类元数据和实际描述键，尤其要覆盖异名物品。

#### 1.2.1 Holder 从何而来

26.4 的 `BuiltInRegistries.BLOCK` 与 `ITEM` 均为以 air 为默认值的 `DefaultedRegistry`。Block 和 Item 在构造期间调用各自注册表的 `createIntrusiveHolder(this)`，把引用存入实例。发布时按实例找到原引用并绑定键。由此，实例上的 `builtInRegistryHolder()`、注册表按键返回的引用、Deferred 解包后的引用三者相同。

Highway 的 [MappedRegistry](src/api/java/net/minecraft/core/MappedRegistry.java) 已实现按对象身份暂存引用、注册时绑定键、执行 add 回调和冻结时拒绝遗漏对象。BLOCK 和 ITEM 已启用 intrusive holder。两张表均以 minecraft:air 为默认键。对未知名称，`getValue` 可返回默认值，`getOptional` 仍为空，按键查 Holder 也不能把未知键绑定到 AIR。

[BuiltInRegistries.bootStrap()](src/main/java/net/minecraft/core/registries/BuiltInRegistries.java) 现在显式触发原生实例绑定。注册表分配完成后先接入旧版事件和 Item 回调，不在静态初始化中读取 Block 和 Item 的原版实例。游戏在扫描 Mod 订阅者之前执行 bootstrap，生成进程在真实 Mod 入口之前执行。共享构造器变换在 Block 和 Item 的根构造器调用父构造器后写入 final 引用。已构造的对象在发布前有值但尚未绑定键。若 Item 优先加载，第一把铲子的构造会触发 Block 初始化。此时先记录方块统计初始化请求，在物品字段就绪并执行 `StatList.initStats()` 后再执行 `StatList.initBreakableStats()`，防止成就列表引用尚未赋值的物品。示例中测试旧数字构造器的方块和物品现在实际注册为 `example:legacy_numeric`，不再直接清空数组槽位。

**R196 非物品食物值与严格冻结**

- R196 游戏包只在 `Item.<clinit>` 为 `Item.genericFood` 赋值，没有读取。共享变换已移除该字段和无槽位的 `new ItemFood()`。引用此字段的外部 Mod 必须修改。所有保留的 Item 构造器都遵循 intrusive holder 约束。
- 蛋糕与饱和效果曾在游戏过程中临时构造 ItemFood。现在保留原来的数值参数、药水等级运算、物理端判断与方块更新，通过 [MealValues](src/main/java/org/moddedmite/fishloader/builtin/highway/game/crafting/MealValues.java) 生成已有的 `MiteRules.Food`。蛋糕检查动物与植物诅咒、糖代谢和玩家摄食条件。结算调用原生 FoodStats 与 ServerPlayer 的营养、饱食和胰岛素方法，不创建物品或物品栈。
- 旧版事件重放现在会给已发布方块后来创建的 ItemBlock 绑定原键。夹具中 slot 6000 的无键物品必须显式注册或提供现有映射。单独的 `orphan` 场景验证缺少键时冻结失败，禁止继续进入游戏。
- `Item.components()` 直接读取构造期引用，`getDefaultMaxStackSize()` 从该组件表取得上限。R196 的 `getComponents()` 仍用于提取原生声明，尚需按第 1.4 节完成组件生命周期。

#### 1.2.2 默认注册表与精确查询

[RegistryBuilder](src/main/java/net/neoforged/neoforge/registries/RegistryBuilder.java) 根据是否设置默认键选择注册表实现。默认项注册成功后保存对应的 Holder 引用。数字 ID 随同步快照重排时，按该引用指向的对象取得当前 ID。R196 仍通过受保护的构造器传递预声明的数据包键、同步配置和最大 ID。公共表在生成同步快照前校验默认项，客户端表在冻结后校验。26.4 在内置表的 `BuiltinRegistryBuilder` 中执行此检查，当前宿主尚未采用该构建流程。

| 缺失时的调用 | 默认注册表的结果 |
| --- | --- |
| `getValue(Identifier)`、`byId(int)` | 默认对象 |
| `getKey(T)`、`getId(T)` | 默认键、默认对象当前的数字 ID |
| `getValue(ResourceKey)`、`getKeyOrNull(T)` | null |
| `getOptional`、按键或数字 ID 取 Holder | 空 Optional |

分配器和旧槽位绑定用 `get(int)` 判断占用。存档校验主槽位的 Holder 身份，保留 R196 多槽指向同一对象的规则。世界预览、统计和物品组件校验使用精确查询。默认项不得掩盖存档缺失或未注册的实例。

### 1.3 游戏对象与 R196 槽位

通过 [HighwayConstructors](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java) 所在的共用变换链，同时更新增强编译包和运行时类。新增 `net.minecraft.world.level.ItemLike`，由原有 Item、Block 和两个 Deferred 类型实现。保持 `DeferredBlock`、`DeferredItem` 可继承，构造器为 protected，`asItem()` 的声明返回类型均为 Item。

- `Item.asItem()` 返回自身，`DeferredItem.asItem()` 返回 `get()`，`DeferredBlock.asItem()` 委托 `get().asItem()`。按基准，`Block.asItem()` 首次调用时缓存 `Item.byBlock(this)` 的结果。注册阶段内部不能为了诊断提前访问这个缓存。缺少映射时 `Item.byBlock` 返回 `Items.AIR`。仅靠相同 ID、名称或数字槽位都不能建立关联。
- [vanilla.tsv](vanilla.tsv) 与 [generateVanillaBindings](build.gradle) 继续定位 R196 已创建的实例。用 `minecraft:bed` 方块与 `minecraft:bed_block` 物品验证异名关联。原生数组只在接入这些实例及执行 R196 操作时使用。禁止生成器另建对应表。
- [RegistrationBatch](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/RegistrationBatch.java) 仍为直接调用 `Highway.registerBlock` 的路径在同一次构造中执行两个工厂。[ConstructionContext](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/ConstructionContext.java) 的 `expectBlockItem()` 也依赖同一次方块分配。`DeferredRegister` 已分开调用 `registerBlockOnly` 和 `registerItem`，不经过上述配对路径。方块先占用自身槽位，物品事件另行分配物品槽位。构造方块物品时，父类 Item 使用该物品槽位减去 `ITEM_OFFSET`，实例保存的 `blockID` 仍来自真实方块。禁止重跑方块构造器。
- 物品成功加入后更新 R196 所需的槽位关联。在物品事件全部结束后，按最终映射判定无物品方块，更新 `RegistryReport.validate()` 和 `formId` 的使用点。允许多个方块指向同一物品，反向放置仍使用物品自己的主方块。失败时终止启动，不能继续冻结或输出半成品。

**AIR 注册与原生零槽**

- [Blocks.AIR](src/main/java/net/minecraft/Blocks.java) 和 [Items.AIR](src/main/java/net/minecraft/Items.java) 分别由 AirBlock、AirItem 构造。游戏和生成共用 RegistryBootstrap，先按 `minecraft:air` 注册这两个对象，再发布 vanilla.tsv 中的其他实例。各自的注册 ID 是 0。Item.byBlock 使用 BY_BLOCK 和 Items.AIR，AirItem 不属于 ItemBlock。
- R196 用 `Block.blocksList[0] == null` 表示空方块，也用物品槽位 0 表示方块没有对应物品。共用构造器变换保留原生初始化和 intrusive holder 创建，拦截数组写入，零槽只允许对应的 AIR 构造流程，两个原生数组仍为空槽。RegistryReport 要求两个 AIR 的注册 ID、对象身份和数组约束同时成立。统计不为零槽创建记录。
- BlockState.AIR 持有 Blocks.AIR，默认状态与运行时状态编码 0 对应，不额外分配 16 个元数据状态。存档仍使用 minecraft:air。网络表按键包含两个 AIR，拒绝把任一零槽与非零 ID 互换。注册表名称集合发生变化，联机双方需使用相同的表。
- 对齐边界仍在宿主。AirBlock 使用 R196 的可替换、非实体、碰撞和渲染接口，缺少 26.4 的 RenderShape、VoxelShape 与 CollisionContext。AirItem 已有真实的注册项、属性与 Holder，但宿主的 ITEM_NAME 使用 String，缺少 Component 和 CommonComponents.EMPTY，尚不能实现上游的 getName(ItemStack)。空栈的 typeHolder() 已返回 Items.AIR 的引用。禁止把 AIR 当作可持久化的普通物品栈。

### 1.4 物品注册和组件绑定是两个时点

| 操作 | 生成进程中物品注册后 | 游戏完成组件绑定后 |
| --- | --- | --- |
| 读取 `get()`、`asItem()`、键、方块状态 | 可用 | 可用 |
| 读取普通物品 Holder 的 `isBound()` / `areComponentsBound()` | `true` / `false` | `true` / `true` |
| 构造及编码 `ItemStackTemplate` | 可用，保存物品 Holder、数量与组件补丁 | 可用 |
| 访问尚未绑定的 `Holder.Reference.components()` | 按基准抛 `NullPointerException`，不回填空表 | 返回绑定的组件 |
| 默认实现的 `getDefaultInstance()` 和 `toStack()` | 构造实际栈需要组件，不能作为生成前提 | 从绑定的默认组件创建独立物品栈 |

26.4 的 Item 构造器向 `BuiltInRegistries.DATA_COMPONENT_INITIALIZERS` 登记初始化器。注册表冻结、`VanillaRegistries.createWorldLookup()` 和生成事件均不负责应用组件。组件报告 `RegistryComponentsReport` 调用 `build(registries)` 后逐项读取待应用结果，不调用 `apply()`。正常服务端在 `ReloadableServerResources` 中准备和应用组件，客户端同步走 `RegistryDataCollector`。Highway 已移除 `ModifyDefaultComponentsEvent.bind`。原生字段和子类型继承信息由内部 NativeItemDefaults 管理。构建待应用结果时只记录本轮写入的类型，apply 时才发布继承信息和 Holder 组件。

生成配方时用 `ItemStackTemplate` 和 `Item.CODEC`。模板的 `MAP_CODEC` 数量范围是 1 到 99，默认值为 1，空补丁省略，物品不能为 AIR。模板构造器直接检查零数量和 AIR。模板的 `get(type)`、`create()` 需要读取默认组件，不能仅因模板可编码就提前调用。对齐 `ItemInstance`、`ItemInstanceExtension`、`Item.CODEC_WITH_BOUND_COMPONENTS`，保留模板与实际栈的区别。

组件绑定后，`Item.getDefaultInstance()` 默认创建 `new ItemStack(this)`。两种 Deferred 的 `toStack(int)` 均先调用可覆写的 `asItem().getDefaultInstance()`，若所得栈为空则抛 `IllegalStateException`，随后才 `setCount(count)`。覆盖自定义默认栈、无对应物品的方块和传入零数量。对齐 `ItemStack.EMPTY`、`isEmpty()`、`getCount()` 和 `setCount(int)`。空栈判定涵盖 EMPTY 自身、AIR 和数量不大于零。空栈的 getCount() 返回 0，恢复正数量后仍能取得原物品及组件。StackItemAccess 在交换开始时保留物品类型，临时清空不会把允许插入的类型改成 AIR。

**当前构造路径**

- [HighwayConstructors](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java) 同时向编译包与运行时注入 ItemLike 和 Holder 的单参数、双参数构造器。ItemLike 路径取得 asItem().builtInRegistryHolder()。[ItemStackMixin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/ItemStackMixin.java) 用传入的 Holder 建立组件原型，初始化时先向原生字段写入默认值。未绑定的组件会阻止该构造。
- R196 原有 Item、Block、数字 ID 构造器仍供原生初始化使用。Java 静态类型为 Item 或 Block 时会选中原生重载，不能据此推断所有构造路径都已要求绑定。Item.getDefaultInstance() 和 CreativeModeTab.Output.accept(ItemLike) 显式走 ItemLike 路径。
- R196 原生配方的描述栈允许零消耗仍引用特定物品。导入配方和计算配方键时读取其原生槽位，避免按空栈规则误解析为 AIR。此约定仅用于导入 R196 原生配方。
- `ItemStack(Holder<Item>, int, DataComponentPatch)` 使用传入 Holder 的原型并应用补丁。模板 apply 先用调用者的补丁构造，再应用模板补丁。同一个组件以模板为准。模板 create 和 apply 使用 ItemStack.validateStrict 检查堆叠上限、损坏状态和容器内容物数量。宿主缺少上游的收纳袋和已装填弹射物组件。R196 的组件写入校验仍可能提前拒绝非法补丁。
- Item.CODEC 使用注册表的 holderByNameCodec 并拒绝 AIR，Item.CODEC_WITH_BOUND_COMPONENTS 另行检查组件绑定。DataComponentPatch.CODEC 按类型分派，前缀 `!` 表示移除，持久化时省略临时组件。模板的 STREAM_CODEC 依次处理物品、数量和补丁，补丁按新增与移除分组。FishLoader 的 ByteBufCodecs.registry 和 holderRegistry 使用注册名，26.4 使用同步后的数字 ID。目前只验证宿主内往返，不能据此认定跨版本网络协议一致。

**组件登记与待补齐的能力**

- `Item.Properties.component`、`delayedComponent`、`delayedHolderComponent` 按调用顺序组合初始化器。构造时保存声明，延迟值在 build 时从上下文取得。R196 的原生栈在初始化阶段仍需要即时声明快照。物品注册回调仅为未声明的组件补原生默认值。不能在注册期间执行延迟工厂。
- 26.4 的 finalizeInitializer 会补入文本名称、模型和组件校验器。目前 ITEM_NAME 仍使用 String，宿主只完成声明链，默认组件的完整集合和校验时点仍有差异。游戏侧首次绑定仍在 RegistryBootstrap.startGame。R196 启动资源、配方与现有 setup 监听器在世界加载前就会读取物品栈组件。要移动首次绑定，需要先拆开启动资源和世界资源的消费时点。
- 游戏侧 DataComponentModifiers.init 收集一次 ModifyDefaultComponentsEvent。modify 接收 ItemLike，同一物品的修改按声明顺序合并。DataComponentInitializers.build 先执行声明，再对同一个 Builder 应用直接修改和按顺序匹配的条件修改。谓词接收 DataComponentGetter，能看到先前的写入。datagen 跳过 init。
- 服务端完整重载使用带待应用标签的 lookup 构建组件，ReloadableServerResources 在标签事件后应用。客户端同步对收到的视图重新构建物品组件，断开时恢复启动快照。仅重载数据映射不重建组件。与 26.4 一样，待应用视图能查询本轮标签名，Holder 的成员关系要到 apply 才更新。测试用例用 probe:component_overlay 标签的增删切换延迟值，并检查直接修改与条件修改的执行顺序。
**ItemInstance 扩展**

- ItemStack 和 ItemStackTemplate 通过 ItemInstance 共同继承 [ItemInstanceExtension](src/main/java/net/neoforged/neoforge/common/extensions/ItemInstanceExtension.java)。canPerformAction、getCraftingRemainder 和单项附魔查询直接传递当前实例。能力实现若要读取组件，仍需等到组件绑定。原生工具默认能力仍按 R196 物品类判断，宿主缺少上游对应的完整工具标签。
- Item.Properties.craftRemainder 接收 Item 或 ItemStackTemplate。Item.getCraftingRemainder() 返回声明的模板，R196 数字构造物品通过原生容器字段提供余料。Recipe 和 CraftingPlan 在计算余料时调用 create()，保留数量与组件。R196 的空槽仍使用 null。
- getTagEnchantments 读取 ENCHANTMENTS。单项查询接收 Holder<Enchantment>，批量查询接收 RegistryLookup<Enchantment>。EventHooks 使用 GetEnchantmentLevelEvent 和 ItemEnchantments.Mutable 分发单项及批量查询。这里的 Enchantment 为 R196 注册表中的原生类。游戏逻辑从 minecraft:enchantment 读取原生与数据包的 EnchantmentDefinition。ItemEnchantments 按标识符持久化和同步，转换 Mutable 时保留未解析项。
- EnchantmentHelper.getTagEnchantmentLevel 只读生效附魔。getEnchantmentsForCrafting、setEnchantments 和 updateEnchantments 用 getComponentType 选择附魔书的 STORED_ENCHANTMENTS 或其他物品的 ENCHANTMENTS。附魔书默认声明空的 STORED_ENCHANTMENTS 和 ENCHANTMENT_GLINT_OVERRIDE。混合附魔书读写时验证未加载的标识符不会丢失。

### 1.5 注册生命周期

游戏与生成共用 [RegistryBootstrap](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/RegistryBootstrap.java) 的注册流程。ModEntrypoints 完成主入口和物理端入口后才允许派发注册事件。服务端选择 RegistryManager，客户端选择 ClientRegistryManager。生成进程完成静态注册后不得再次 beginDataGeneration 或进入 finish。各步骤与 26.4 的差异见第 2.1.2 节，尤其是初始冻结、解冻和注册后处理。

### 1.6 Loader 与 FishLoom 的双端注册验收

在 Loader 工程或已启用 `fishLoom.dataGeneration` 的外部工程运行 `./gradlew checkDataRegistration`。单端可用 `checkServerDataRegistration` 和 `checkClientDataRegistration`。每端启动独立 JVM，工作目录为 `build/data-registration/<side>`。逐行比较两端的 `registration.txt`，内容为物品和方块的注册名、数字 ID 及方块对应的物品。客户端专用注册表不参加公共表比较。

- 发布元数据的 `datagen.registrationMain` 指向 [DataRegistration](../../src/bootstrap/java/net/xiaoyu233/fml/relaunch/DataRegistration.java)。外层通过 Bootstrap.launchData 传递启动意图，跳过 FishLoader.setup 和 VideoOption.initialize 中的本地配置读写，游戏启动仍正常加载。生成状态仍由 Knot 内的 RegistryBootstrap 持有。[DataRegistrationCheck](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/DataRegistrationCheck.java) 检查目标 Mod 是否发现、静态注册是否完成、Holder 身份、组件未绑定状态及方块物品映射。
- Loader 使用无生成物的 highwayRegistrationModJar 与 eventPeerJar。FishLoom 直接使用 main 编译目录、原始 src/main/resources 和运行依赖，通过 fabric.classPathGroups 归到同一 Mod。只在客户端加入图形库。此路径不依赖 processResources、runData 或生成结果。外部工程的 modId 应为 Mod 描述中的真实 ID。
- R196 使用 `org.moddedmite:intermediary:196:v2` 保留原包名。实测 Loader 夹具两端均为 695 个物品和 232 个方块。独立 FishLoom 示例注册 raw_ore、同名方块物品和 ingot，两端均为 670 个物品和 223 个方块。数量是本次运行记录，不作为固定阈值。另测 Yarn 196+build.1 时，FakePlayer.tick 与 onUpdate 映射后的方法冲突，发生在 Loom 配置阶段，未修改映射。
- 检查到静态表冻结为止，不分发 GatherDataEvent，不构造替代查询，不输出资源。正式生成切换必须连同第 2.3 节的任务和第 3 节的查询一起验收。不能将注册清单用作生成输入。

## 2. 启动与事件

### 2.1 每个物理端独立启动

```text
net.minecraft.data.Main                    net.minecraft.client.data.Main
DatagenModLoader.beginServer               ClientDatagenModLoader.beginClient
                 └──────────────┬──────────────┘
                     DatagenModLoader.begin
                 Bootstrap.bootStrap + 分端初始化
                    CommonModLoader.begin
                  完成 Mod 注册和注册后处理
                      创建世界注册表查询
              GatherDataRegistryEntriesEvent  所有 Mod
                  汇总世界、维度和可重载数据
             GatherDataEvent.Server 或 .Client  目标 Mod
                       DataGeneratorConfig.runAll
```

- 启动外层继续使用 FishLoader 正式的 Bootstrap、Knot、变换和 Mixin。让游戏类、Highway、Mod、生成代码在同一套类加载规则下解析。复用 [HighwayProbe](../../src/main/test/probes/java/smoke/HighwayProbe.java) 验证过的启动路径，禁止启动游戏主循环、创建世界、窗口、渲染或音频设备。
- 对齐 `net.neoforged.neoforge.data.loading.DatagenModLoader.isRunningDataGen()`。在 Mod 构造前置位。`net.neoforged.neoforge.client.loading.ClientDatagenModLoader` 负责客户端 bootstrap 与客户端注册表。服务器进程不能解析客户端专用类。客户端也有公共注册表。
- 拆开 [RegistryBootstrap.finish()](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/RegistryBootstrap.java) 的注册与运行时启动逻辑。以 `net.neoforged.neoforge.internal.CommonModLoader.begin` 和 `load` 的行为为边界。游戏与 datagen 共用一次注册流程，只有游戏继续执行 `load`。
- Datagen 仅执行注册阶段。不得通过调用完整 `finish()` 后提前退出实现。跳过本地配置加载、网络会话、完整游戏资源重载、common/sided setup 和 load complete。用独立工作目录验证无玩家配置读写。
- 使用实际 `ModContainer` 和已初始化的 Mod 总线，按 Loader 依赖顺序分发。删除 `DataEntrypoint`、服务描述符、`DataMain` 的独立总线及 `registerConditions` 旁路。条件序列化器随普通注册事件绑定。独立 source set 如需保留，仅承担编译和装载隔离，监听器仍归属真实 Mod。

#### 2.1.1 从 Loader 进入注册阶段

1. 分端任务通过 [Bootstrap.launch](../../src/bootstrap/java/net/xiaoyu233/fml/relaunch/Bootstrap.java) 选择真实 Main 和物理端。显式传入 `-Dminecraft.path` 指向游戏 JAR。[LaunchDelegate](../../src/main/java/org/moddedmite/fishloader/launch/LaunchDelegate.java) 默认按 Main 所在文件查找游戏，Highway 提供的 Main 会让该推断失效。外层启动器只传类名和参数，禁止父加载器预加载游戏类型或另持一份 datagen 状态。
2. Knot 完成发现和变换准备后，在目标加载器内进入相应 Main。Mod 生成分支由 `DatagenModLoader.begin` 置位，再调用 `Bootstrap.bootStrap()`。区分这里的 Minecraft Bootstrap 与外层 FishLoader Bootstrap。服务端经 `CommonModLoader.beginServer` 选择 `RegistryManager.INSTANCE`。客户端依次调用 `ClientBootstrap.bootstrap()`、`ClientModLoader.beginClient(..., true)` 和 `ClientHooks.initClientRegistries()`，中间一步选择 `ClientRegistryManager.INSTANCE`。
3. 将 [ModEntrypoints](../../src/loader-compat/java/net/xiaoyu233/fml/relaunch/ModEntrypoints.java) 的真实总线创建、主入口和相应物理端入口接入公共初始化流程，保留 `READY → MAIN → CLIENT/SERVER → INITIALIZED` 及失败保护。进入注册分发前满足当前 Loader 的 `INITIALIZED` 检查。不要手动置位或由 Main 与游戏 Mixin 各调用一次。物理端入口与 FML 的 sided setup 分属两个阶段。
4. 从 `initializeCommon()` 分离配置声明与文件加载。当前两条路径 `createModConfig().register()` 和 `createConfig() → reloadConfig()` 均会直接读盘。生成进程跳过 Loader 主动发起的本地加载，同时跳过 `ModConfig.loadLocal`。真实 Mod 若在自有入口直接打开窗口或读写配置，报告具体入口，不能静默略过该 Mod 继续验收。

#### 2.1.2 按 26.4 的事件顺序拆分

| 阶段 | 两端共享的工作 | 仅客户端附加的工作 |
| --- | --- | --- |
| `postNewRegistryEvent()` | `NewRegistryEvent` → 注册新增表 → `NewDatapackRegistryEvent` 并处理 → `ModifyRegistriesEvent`。`DatapackRegistries.INSTANCE.collect` 已前移至修改事件前 | 公共声明完成后依次处理 `NewClientRegistryEvent`、注册表加入客户端根表、`ModifyClientRegistriesEvent` |
| `validateRegistries()` | 查出创建后未注册的表，阻止进入条目注册 | 已知表集合还包括客户端表 |
| `postRegisterEvents()` | 解冻公共表。按 `ATTRIBUTE`、`DATA_COMPONENT_TYPE`、`PARTICLE_TYPE` 优先，再按原版顺序与剩余键的 `Identifier.compareNamespaced` 顺序去重分发。先 BLOCK 后 ITEM。处理属性、冻结公共表、记录同步快照 | 公共冻结完成后才解冻客户端表，按客户端原版顺序和新增键顺序分发并冻结。两端共用公共表分发，客户端表单独分发 |
| `RegistryManager.runPostRegistrationTasks()` | 核对出生位置事件、`BlockEntityTypeAddBlocksEvent`、创造栏排序、游戏规则分类、物品提示和 `RecipePropertySetManager.init()`。缺失的宿主能力单列，不能用空实现通过 | 同一轮公共后处理只执行一次 |
| 结束 `begin` | datagen 跳过配置加载，启动 NeoForge 事件总线 | `ClientHooks.initClientRegistries()` 仅触发一次 `InitializeClientRegistriesEvent`。现有 `BuiltInClientRegistries.declarations()` 还触发按键、渲染层等事件，不能整包调用 |

R196 在公共冻结前确认 legacy 物品与方块事件完成，校验数组和实例一致，关闭数字槽位写入。保留状态定义和必要的状态索引构建。冻结时执行 `bindAllTagsToEmpty()`，避免未绑定标签导致冻结失败。现有 `StartupTags()` 会调用 `HighwayResourceManager.discover(null)`，不能直接在生成启动中扫描游戏包或上次输出。数据生成所需的资源来源由第 2.2 节控制。

**游戏专属阶段**包括本地配置、common/sided setup、`RegistrationEvents.init()`、IMC、load complete、网络锁定和游戏资源重载。按上游将 `CapabilityHooks.init()`、`ForcedChunkManager.init()`、`RegistryManager.initDataMaps()`、`DataComponentModifiers.init()` 归入 setup 之后的注册事件。生成进程不触发 `RegisterDataMapTypesEvent` 或 `ModifyDefaultComponentsEvent`。不能为了满足现有 Provider 对全局状态的依赖，提前调用这些事件。

### 2.2 选择生成目标与资源

| 行为 | 目标 |
| --- | --- |
| `--mod a,b` | 所有已加载 Mod 参与注册和收集，仅 a、b 收到该端的生成事件并输出。支持重复参数。 |
| 无 `--mod` | 跟随对应 Main 的原版生成逻辑。开发任务显式传入本项目 Mod ID，不能默认为所有 Mod。 |
| 单个目标、多个目标 | 单个目标平铺。多个目标按 Mod ID 分目录，`--flat` 可合并。仅指定 minecraft 走原版分支。 |
| `--input`、`--existing` | 前者由 `getInputs()` 暴露，后者加入资源包栈。两者都不能创建注册对象。 |
| `--validate`、`--uncached` | 前者控制数据校验，后者选择 `DataGenerator.Uncached`。检查生成物是否过期另由构建任务比较。 |
| 客户端资产 | 对齐 `--assetsDir`、`--assetIndex` 和原版资源来源。服务端支持 `--dev` 与 `--reports`。 |

`net.neoforged.neoforge.data.event.DataGeneratorConfig` 分别创建 `PackType.SERVER_DATA` 和 `CLIENT_RESOURCES` 的 ResourceManager。按原版、显式 existing 包、非生成目标 Mod 资源的顺序组装。排除目标 Mod 打包的旧输出，手写资源通过 existing 明确提供。删除 `ExistingFileHelper.registrationLookup()`、`--dependencies`、`dataDependencies` 和示例清单。缺失的强引用必须由真实上下文、Codec 或对应校验器发现。保留上游可选引用与条件跳过语义。

### 2.3 构建接入

[datagen.gradle](../../gradle/dev/datagen.gradle)、发布时的 runtime metadata 和 FishLoom 的 `org.moddedmite.loom.api.FishDataGeneration` 同步切换。删除仅支持协议 1 的单一 Main 配置。分端启动信息属于 Fish 工具链内部，公开入口和参数使用上表约定。

- `runServerData` 与 `runClientData` 分别依赖对应端的生成任务。`runData` 依赖两个生成任务并一次性发布。当前工具链在 `build/datagen-workers/Main/{server,client}` 使用独立的工作目录、资源目录和归属清单。检查任务使用 Check，世界夹具使用 Fixture。内部 DataMain 只接受一个端标志，最终两个上游 Main 的 `--all` 各自只覆盖本端。
- 两端都会收集数据包注册项，客户端运行也可能写入 data。聚合时相同路径相同内容只保留一份，内容冲突报告来源并失败。单端运行不能清理另一端文件。成功后再发布合并目录。
- 以编译后的 Mod classes、原始资源、Mod 描述和运行依赖作为输入。避免 `processResources → runData → jar → processResources`。测试 Mod 也必须先构造无生成物的输入，再打包最终产物。
- [SharedOutput](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/SharedOutput.java) 校验每份清单和文件摘要，合并相同内容并记录双方归属。单端清理只释放该端的归属。同路径不同内容在写入前报错。未被清单管理的手写文件不会被接管或删除。
- `checkGeneratedResources` 在单独的检查目录重新生成，比较新增、变化和删除，保持发布目录和发布清单只读。禁止把待验证输出加入生成输入。

## 3. 注册表分层与 Provider 归属

### 3.1 上游类型和调用顺序

| 包 | 需要对齐的类型 |
| --- | --- |
| `net.minecraft.core.registries` | `SingleRegistryBootstrap`、`MultiRegistryBootstrap`、`MultiRegistryBootstrap.BootstrapGetter` |
| `net.minecraft.data.worldgen` | `BootstrapContextAccess`、`BootstrapContext<T>`，含带条件的注册方法 |
| `net.minecraft.data.registries` | `VanillaRegistries.createWorldLookup()`、`createReloadableLookup(...)` |
| `net.neoforged.neoforge.data.event` | `GatherDataRegistryEntriesEvent`、`GlobalDatapackRegistryGatherer`、`DatapackRegistryGatherer`、`DatapackRegistrySets<T>`、`GatherDataEvent`、`PackGatherer` |
| `net.neoforged.neoforge.data.loading` | `DatapackRegistryGathererImpl`、`RegistryPackGatherer`、`ModIdAwarePackOutput` |
| `net.minecraft.data` | `DataGenerator.Cached`、`DataGenerator.Uncached`、`DataGenerator.PackGenerator`、`DataProvider`、`PackOutput`、`CachedOutput`、`HashCache` |

1. 从冻结的静态注册表建立查询。原版世界 bootstrap 继承真实物品、方块、实体、组件类型和序列化器。物品的默认组件仍遵循第 1.4 节。
2. 所有 Mod 通过 `GatherDataRegistryEntriesEvent` 声明条目。自定义数据包注册表事先通过 `NewDatapackRegistryEvent` 声明。移除 `add(key, codec, bootstrap)` 和手写 Codec 白名单。单注册表按声明分层，多注册表先检查所有请求属于同一层，未知键、静态键或跨层组合立即失败。
3. 先合并世界与维度层，再基于这个结果创建原版可重载查询，最后加入 Mod 可重载条目。使用 `DatapackRegistrySets<CompletableFuture<HolderLookup.Provider>>`，两个访问器为 `worldAndDimension()` 和 `reloadable()`。保留前向引用，构建完成后检测未绑定引用。
4. 区分全局查询和按目标输出。使用 `DatapackBuiltinEntriesProvider.forWorldLayer` 与 `forReloadableLayer`。`gatherFor("other")` 返回独立收集器，输出是否启用取决于调用者，不能污染后续默认命名空间。bootstrap 允许被全局和输出构建分别调用，不得依赖一次性副作用。
5. `GatherDataEvent.registries()` 返回最终可重载查询。对齐 `getModContainer()`、`getGenerator()`、`getInputs()`、`getResourceManager(PackType)`、`includeDev()`、`includeReports()`、`validate()`。覆盖 `subpack(String|PackOutput)` 及各自带 `Consumer<GlobalDatapackRegistryGatherer>` 的重载。子包继承父查询，新增条目仅本子包可见。
6. 按输出目录合并生成器，保留各自 Provider ID、顺序和重复检测。所有写入 future 均需等待，异常传回任务。删除以单一 `RegistryGathererState`、立即完成的空查询和自定义 scope 代替这些行为的代码。

### 3.2 条件和注册表补丁

按 `net.minecraft.data.registries.RegistryPatchGenerator.createWorldLookup` 和 `createReloadableLookup` 构建补丁。实现 `RegistrySetBuilder.buildPatch(context, fallbackProvider, clonerFactory)`，补齐 `RegistrySetBuilder.PatchedRegistries` 和 `RegistrySetBuilderPatchedRegistriesExtension`。区分三种结果。

- `full()` 提供合并后的查询，供其他 bootstrap 与 Provider 引用。
- `patches()` 只含增量。通过 `patchesWithConditions()` 接入 `RegistriesDatapackGenerator`，避免将父层、依赖或原版内容复制到输出。
- `conditionsByRegistry()` 先按注册表键再按条目键保存条件。具体的 bootstrap 上下文必须覆写 `BootstrapContextExtension.register` 的带条件重载，默认实现会丢弃条件。普通 `build` 遇到非空条件应报错。

验收用例让两个注册表使用相同的条目 ID、不同的条件，检查条件不会串用。再加入一条引用父层的数据，验证输出目录没有父层副本，依赖缺失时按条件跳过。

### 3.3 Mod 应该在哪里注册

| 生成内容 | 监听事件和方法 |
| --- | --- |
| 配方 | `GatherDataRegistryEntriesEvent.recipe(...)` |
| 独立进度、战利品表 | 同一事件的 `advancement(...)`、`lootTable(...)`。需要指定必需表时用 `add(Registries.LOOT_TABLE, new LootTableProvider(...))` |
| 世界生成、群系修改器、结构修改器 | 同一事件的 `add(...)`，使用实际注册键 |
| 全局战利品修改器、配方优先级、标签和数据映射 | `GatherDataEvent.Server.addProvider(...)` |
| 模型、粒子描述、图集来源、语言和声音定义 | `GatherDataEvent.Client.addProvider(...)` |

上表中的分端归属按项目推荐写法划分，事件本身不会根据文件目录自动选择 Provider。示例中的类均由 Mod 提供。

```java
static void registries(GatherDataRegistryEntriesEvent event) {
    event.recipe(ExampleRecipes::new)
         .add(NeoForgeRegistries.Keys.BIOME_MODIFIERS, ExampleWorld::biomes)
         .add(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, ExampleWorld::structures);
}

static void server(GatherDataEvent.Server event) {
    event.addProvider(ExampleLootModifiers::new);
    event.addProvider(ExamplePriorities::new);
}

static void client(GatherDataEvent.Client event) {
    event.addProvider(ExampleModels::new);
    event.addProvider(ExampleParticles::new);
    event.addProvider(ExampleSounds::new);
    event.addProvider(output -> new ExampleLanguage(output, "zh_cn"));
}
```

### 3.4 Provider 名称和缓存

`DataGenerator.PackGenerator.addProvider` 使用 `providerPrefix + "/" + provider.getName()` 构造标识。名称、空格和大小写影响重复检测及缓存。已移除示例中为延续旧输出而覆写的 `getName()`。

| 类型 | 基准 `getName()` |
| --- | --- |
| `ModelProvider` | `Model Definitions` |
| `ParticleDescriptionProvider` | `Particle Descriptions` |
| `SpriteSourceProvider` | `atlases generator for <modid>` |
| `LanguageProvider` | `Languages: <locale> for mod: <modid>` |
| `SoundDefinitionsProvider` | `Sound Definitions` |
| `RecipePrioritiesProvider` | `Recipe Priorities` |
| `GlobalLootModifierProvider` | `Global Loot Modifiers : <modid>` |

## 4. 配方、独立进度和优先级

### 4.1 配方必须进入注册表

[RecipeProvider](src/main/java/net/minecraft/data/recipes/RecipeProvider.java) 通过注册表生成。其他 bootstrap 可以按注册键查到配方，统一由 DatapackBuiltinEntriesProvider 写盘。

R196 的配方不需要解锁。生成配方只用 `Registries.RECIPE`。独立进度通过 `minecraft:recipe_crafted` 的 `recipes` 和可选 `ingredients` 记录合成行为。进度模型、Builder 和 Codec 按 26.4 提供 `rewards.recipes`。宿主无法执行配方解锁时，在加载阶段明确报告，完成进度不会改变可用配方。

- `RecipeProvider` 构造器接收 `BootstrapContext<Recipe<?>>`，另一个重载增加可空的 `String defaultModId` 与 `ICondition... conditions`。保留受保护字段 `output` 和无参 `buildRecipes()`。
- `DatapackRegistryGatherer.recipe(...)` 通过 `RecipeProvider.asBootstrap` 注册单个配方注册表的 bootstrap。
- `RecipeOutput` 通过 `accept(ResourceKey<Recipe<?>>, Recipe<?>, ICondition...)` 将配方和条件一起注册，保留上下文查询和作用域包装。

- 标准及自定义配方通过 `BuiltInRegistries.RECIPE_SERIALIZER` 与 `Recipe.DIRECT_CODEC` 分派。区分 `Recipe.CODEC` 的 Holder 引用、`KEY_CODEC`、`LIST_CODEC` 和网络 `STREAM_CODEC`。删除 `acceptEncoded`、临时传入 MapCodec 的输出重载、`ComponentData` 与基于 `RecipeDefinition` 的生成路径。同步改造游戏侧 RecipeManager、同步数据及配方显示，不能再按旧 DTO 读回。
- `net.minecraft.data.advancements.AdvancementProvider` 和 `net.minecraft.data.loot.LootTableProvider` 分别实现 `SingleRegistryBootstrap<Advancement>` 和 `SingleRegistryBootstrap<LootTable>`。对齐 `AdvancementSubProvider.Factory`、`LootTableSubProvider.Factory`、`LootTableProvider.SubProviderEntry`、`ContextKeySet` 和条件下发。原来的直接写盘示例一起删除。

```java
final class ExampleRecipes extends RecipeProvider {
    ExampleRecipes(BootstrapContext<Recipe<?>> recipes) {
        super(recipes, "example");
    }

    @Override
    protected void buildRecipes() {
        var ingot = ModItems.COPPER_INGOT.get();
        shapeless(RecipeCategory.MISC, ModItems.COPPER_NUGGET.get(), 9)
                .requires(ingot)
                .save(output, "nuggets_from_ingot");
    }
}
```

验收时应得到 `data/example/recipe/nuggets_from_ingot.json`，不生成附带进度。验证新玩家可以直接合成。

### 4.2 Builder 与上下文

| 基准类型，均在 `net.minecraft.data.recipes` | 迁移要求 |
| --- | --- |
| `RecipeBuilder`、`RecipeCategory` | 对齐 `defaultId()`、三种 `save`、`group`、配方书分类和通知。 |
| `ShapedRecipeBuilder`、`ShapelessRecipeBuilder` | 对齐 `HolderGetter<Item>`、`ItemLike`、`ItemStackTemplate`、`Ingredient`、标签和计数重载。校验形状、符号与原料。组件变更通过结果模板保存。 |
| `SimpleCookingRecipeBuilder`、`SingleItemRecipeBuilder` | 覆盖 generic、smelting、blasting、smoking、campfireCooking、stonecutting。保留经验、时间、分类与结果重载。不得将不同类型统一降级成熔炼。 |
| `BrewingProvider`、`BrewingRecipeBuilder` | 覆盖容器登记、药水 Holder、`brewingMix`、`brewingContainerTransform` 和容器转换展开。 |
| `SmithingTransformRecipeBuilder`、`SmithingTrimRecipeBuilder`、`TransmuteRecipeBuilder` | 同步实现模板、纹饰引用、转换配方及对应序列化器和运行时行为。 |
| `SpecialRecipeBuilder`、`CustomCraftingRecipeBuilder` | 按各自工厂和保存签名实现。不能给全部 Builder 套用同一套校验。 |

`net.neoforged.neoforge.common.data` 中的 `RecipeContextBuilder`、`RecipeOutputWrapper`、`ScopedRecipeOutput` 必须复现以下语义。

- `output.withContext(...)` 对已有 wrapper 压栈，作用域内继续向原 `output` 写入也生效。`close()` 恢复上一层，异常退出同样恢复。`withConditions(...)` 返回独立包装，不污染后续配方。
- 外层、内层和本次 `accept` 的条件依次合并。条件字段统一使用 `ConditionalOps.DEFAULT_CONDITIONS_KEY` 的 `neoforge:conditions`。非对象值使用 `neoforge:value` 包装。
- `RecipeBuilder.save(output)` 和 `save(output, String)` 通过 `RecipeOutputWrapper.modifyKey` 应用当前命名空间，仅保留路径。显式 `ResourceKey` 路径按基准传递。覆盖无法推导默认键、冗余默认名、嵌套 `forMod` 和 `forMod(null)`。

### 4.3 配方优先级

已接入 `net.neoforged.neoforge.common.data.RecipePrioritiesProvider(PackOutput, CompletableFuture<HolderLookup.Provider>)`。从输出获取 Mod ID。覆写 `start()`，支持 `replacing()` 和 `add(Identifier|ResourceKey<Recipe>|String, int)`。这里的 `ResourceKey<Recipe>` 按本地基准原签名保留。字符串参数是当前 Mod 下的路径。

输出 `data/neoforge/recipe_priorities.json`，包含 `entries` 对象，只有请求替换时写入 `replace: true`。运行时 `net.neoforged.neoforge.common.crafting.RecipePriorityManager` 遍历资源栈，遇到替换先清空，再应用当前层，交给 RecipeManager。验证同一输入的实际匹配结果。这个文件和全局战利品修改器的优先级无关。

### 4.4 阶段 3 验收范围

| 路径 | 结果与边界 |
| --- | --- |
| RecipeProvider | 已支持有序、无序合成以及转换、压缩、储存、木材和部分建筑方块辅助方法。SpecialRecipeBuilder 使用 Supplier，CustomCraftingRecipeBuilder 的工厂接收 CommonInfo 和 CraftingBookInfo。两者保存字符串 ID 时直接解析完整标识符。 |
| 条件 | 注册键为 `neoforge:condition_codecs`。内置的 always、never、mod_loaded、registered、tag_empty、and、or、not 统一使用 neoforge 命名空间。第三方类型保留注册名。旧资源包需重新生成或更新条件字段和内置类型 ID。R196 有 FeatureFlagSet，但缺少 FeatureFlags 注册表、Codec 和世界启用状态，未注册 feature_flags_enabled。 |
| 生成结果 | `runData` 和 `checkGeneratedResources` 通过。检查 60 份数据 JSON，其中有 4 条 example 配方、2 条 workshop 配方、6 张战利品表和 3 个独立进度。条件字段排在对应对象首位。战利品表的 random_sequence 与表 ID 相同，进度没有配方奖励。 |
| 运行时 | 68 个定向单元测试和 9 个启动用例通过，覆盖双端注册、条件、重载、组件模板、实际合成、优先级切换、进度同步和战利品表。没有进行跨仓库同源码全量编译。 |
| 未通过完整 26.4 验收的部分 | 烹饪、酿造、切石、锻造、转换配方和完整方块族仍依赖缺失的游戏类型或行为。配方网络同步沿用 R196 公开清单，独立进度的 API 差异见 [签名验收](ADVANCEMENT_MIGRATION.md)，战利品子表和世界随机序列仍有上文列出的差异。配方解锁已明确排除。 |

## 5. 三类修改器

### 5.1 群系和结构

已删除 ModifierData、RegisterModifierTypesEvent、私有类型表和旧路径扫描。群系和结构修改器通过各自的注册表分派，数据生成和运行时共用相同的 MapCodec。

| 职责 | 群系 | 结构 |
| --- | --- | --- |
| `NeoForgeRegistries` 静态序列化器表 | `BIOME_MODIFIER_SERIALIZERS` | `STRUCTURE_MODIFIER_SERIALIZERS` |
| `NeoForgeRegistries.Keys` 世界注册键 | `BIOME_MODIFIERS` | `STRUCTURE_MODIFIERS` |
| 注册 ID | `neoforge:biome_modifier` | `neoforge:structure_modifier` |
| 条目目录 | `data/<ns>/neoforge/biome_modifier/` | `data/<ns>/neoforge/structure_modifier/` |
| 接口与构建对象 | `BiomeModifier`、`ModifiableBiomeInfo.BiomeInfo.Builder` | `StructureModifier`、`ModifiableStructureInfo.StructureInfo.Builder` |

类型位于 `net.neoforged.neoforge.common.world`。两张静态表的值为相应的 `MapCodec<? extends ...>`，通过正常注册事件发布。两个动态注册表在 `NewDatapackRegistryEvent.worldRegistry` 用各自的 `DIRECT_CODEC` 声明。补齐 `REFERENCE_CODEC`、`LIST_CODEC` 和 `codec()`。目录由 `Registries.elementsDirPath` 和 `FileToIdConverter.registry` 推导。

以下名称为嵌套 record。注册 ID 使用 `neoforge` 命名空间，同名的群系与结构类型分别注册。

| 所有者 | 具体类型 | 类型路径 |
| --- | --- | --- |
| `BiomeModifiers` | `AddFeaturesBiomeModifier`、`RemoveFeaturesBiomeModifier` | `add_features`、`remove_features` |
| `BiomeModifiers` | `AddCarversBiomeModifier`、`RemoveCarversBiomeModifier` | `add_carvers`、`remove_carvers` |
| `BiomeModifiers` | `AddSpawnsBiomeModifier`、`RemoveSpawnsBiomeModifier` | `add_spawns`、`remove_spawns` |
| `BiomeModifiers` | `AddSpawnCostsBiomeModifier`、`RemoveSpawnCostsBiomeModifier` | `add_spawn_costs`、`remove_spawn_costs` |
| `StructureModifiers` | `AddSpawnsStructureModifier`、`RemoveSpawnsStructureModifier`、`ClearSpawnsStructureModifier` | `add_spawns`、`remove_spawns`、`clear_spawns` |

- 输入按上游 record 使用 `HolderSet`、`PlacedFeature`、`WorldCarver`、`WeightedList<SpawnerData>`、`MobSpawnSettings.MobSpawnCost` 和枚举集合。按 `NeoForgeMod` 的 Codec 处理单个或多个 spawner、`step` 与 `steps`、可省略的 `categories` 等。单项编码和省略值也列入对照。
- 生成阶段只注册实例。服务器按 `ServerLifecycleHooks.runModifiers` 从真实注册表按加载顺序取值，对每个目标按 `BEFORE_EVERYTHING → ADD → REMOVE → MODIFY → AFTER_EVERYTHING` 遍历，每个阶段执行全部修改器。`modify` 接收 `RegistryAccess`、目标 Holder、对应 Phase 及 Builder。
- 在 R196 的群系装饰、结构刷怪与自然生成路径验证结果。重建世界注册表时从未修改的基线构建，防止同一效果叠加。普通资源重载和世界注册表重建分别测试，不能把世界层误归到可重载层。

### 5.2 全局战利品修改器

**删除 `data/neoforge/loot_modifiers/global_loot_modifiers.json` 的生成与解释。** 本地 26.4 的 `IGlobalLootModifier` 仍有旧注释，实际 `GlobalLootModifierProvider.run` 只写逐项文件，`LootModifierManager` 直接扫描目录。以两端执行代码为准。

- `net.neoforged.neoforge.common.data.GlobalLootModifierProvider` 使用公开双参构造器 `(PackOutput, CompletableFuture<HolderLookup.Provider>)`。Mod ID 来自 `getModIdOrThrow()`。覆写 `start()`，公开泛型 `add(String, T, List<ICondition>)` 和变参形式。同名定义按上游 Map 写入语义处理。删除旧的第三个参数及 `replace(boolean)`。
- 通过 `IGlobalLootModifier.CONDITIONAL_CODEC` 和真实 lookup 保存 `data/<ns>/loot_modifiers/<path>.json`。`neoforge:conditions` 决定文件能否加载。条目内单数 `condition` 是掉落时求值的 `Optional<Holder<LootItemCondition>>`，两者各自测试。
- `net.neoforged.neoforge.common.loot` 下对齐 `IGlobalLootModifier`、`LootModifier.codecStart`、`LootModifier.apply`、`doApply`、`priority()`、`AddTableLootModifier` 和 `LootModifierManager`。使用 `NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS` 的有界 MapCodec 表。优先级默认 `1000`，数值高的先运行，同分顺序未定义。支持 `getSortedModifiers()`、`getId(...)`、`getModifier(...)`。
- `neoforge:add_table` 通过当前 LootContext 查找子表，使用原始掉落路径和堆叠拆分逻辑。子表不能再次触发全局链，追加结果需要能被后续修改器处理。
- 一并删除 `GLM_INDEX`、索引合并、旧资源、Gradle 打包匹配、诊断及测试中的清单假设。验证只提供单个条目即可生效，覆盖包可以覆盖同 ID 条目。

### 5.3 阶段 4 的实现边界

[GlobalLootModifierProvider](src/main/java/net/neoforged/neoforge/common/data/GlobalLootModifierProvider.java) 使用输出所属模组和条件 Codec。同名键由后一次 add 覆盖。已移除索引、replace 入口和条件数组。旧包需要移除索引文件，多条件使用 `condition` 下的 `minecraft:all_of`。序列化器表与键都限定为 `MapCodec<? extends IGlobalLootModifier>`。NeoForgeRegistries 的包名不变，声明移到能引用游戏类型的 main 源集。API 源集提前使用的条件、附件和 HolderSet 注册表由 SharedRegistries 持有，两侧使用相同实例。

[LootPacks](src/main/java/org/moddedmite/fishloader/builtin/highway/game/loot/LootPacks.java) 先建立本轮战利品表、谓词和物品修改器注册表，再用合并后的 lookup 解码全局修改器。ModifierPacks 收集同路径的最终文件及来源，最高层条件为假时屏蔽下层。[LootModifierManager](src/main/java/net/neoforged/neoforge/common/loot/LootModifierManager.java) 保存双向映射与降序列表，随整轮 GameData 发布。解码失败保留上一轮数据。R196 仍缺少上游 SimpleJsonResourceReloadListener 和独立的 LOOT_MODIFIERS_KEY 监听器接入，堆叠拆分使用宿主版本。

[LootChecks](../../src/main/test/probes/java/smoke/LootChecks.java) 对铜矿元数据 2 验证优先级 1500 的 add_table 先产出一组 3 个铜粒，引用独立谓词的第三方修改器以优先级 500 追加 1 根木棍。元数据 3 单独验证默认优先级的第三方修改器。打包检查要求存在逐项文件且不存在旧索引。

[WorldgenRegistries](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenRegistries.java) 的 CARVER 已保存 WorldCarver。PLACED 已保存 PlacedFeature，编译结果由 BoundPlacement 持有。Biome.CODEC、Biome.LIST_CODEC 和 Structure.CODEC 已接入现有宿主类型。群系生成设置已接入放置特征的 HolderSet，修改器通过 ModifiableBiomeInfo 构建当轮结果。

### 5.4 已接入的刷怪模型

[MobSpawnSettings](src/main/java/net/minecraft/world/level/biome/MobSpawnSettings.java) 和 [MobSpawnSettingsBuilder](src/main/java/net/neoforged/neoforge/common/world/MobSpawnSettingsBuilder.java) 使用 26.4 的类别、带权列表、数量提供器和费用模型。未定义类别与已定义的空列表意义不同。MobSpawnCost 构造器的参数顺序是 energyBudget、charge。MISC 对应的猪从已注册的 minecraft:pig 取得。Weighted 的网络编解码使用 R196 的 StreamCodec.IO。MobCategory 未接入 FML 枚举扩展。

内置注册表 minecraft:int_provider_type 注册 constant、uniform、biased_to_bottom、very_biased_to_bottom、clamped、weighted_list、clamped_normal、trapezoid。群系和结构的 add_spawns 使用 WeightedList<SpawnerData>，单项可直接编码为对象。count 使用 IntProviders.CODEC，固定值写整数。刷怪、清除类别和刷怪成本类型 ID 统一使用 neoforge 命名空间。结构的 add_spawns 不再接收 bounding_box。

R196 的 SpawnListEntry 只能表达固定数量和均匀区间，沿用宿主的 1 至 128 数量限制。其他分布可以由 IntProviders 编解码，转换到原生刷怪表时明确拒绝，不能取上下界替代其采样语义。[ReloadChecks](../../src/main/test/probes/java/smoke/ReloadChecks.java) 检查原生刷怪表、费用字段、构建器副本和不支持的分布导致的重载回滚。

### 5.5 结构修改器的运行边界

[WorldgenData](../../src/main/test/datagen/java/example/WorldgenData.java) 从 BootstrapContext 查询结构和实体 Holder，通过 NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS 注册 AddSpawnsStructureModifier。生成路径为 `data/example/neoforge/structure_modifier/post_pigs.json`。已删除 ModifierData.STRUCTURE、registerStructure 和旧目录的扫描逻辑。第三方序列化器通过 DeferredRegister 注册到 STRUCTURE_MODIFIER_SERIALIZERS。

[DatapackRegistries](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/DatapackRegistries.java) 在结构和结构标签绑定后解码修改器。26.4 用 worldRegistry。R196 的结构本身随重载重建，因此使用 reloadableRegistry 让修改器与结构的 Holder 在同一轮更新。修改器和结构都不向客户端同步。失败时上一轮继续生效。

[StructureRules](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/modifier/StructureRules.java) 按注册顺序对每个结构调用 ModifiableStructureInfo.applyStructureModifiers，在五个阶段完成后将刷怪覆盖转换为原生 SpawnListEntry。移除最后一个生物会留下空覆盖，清除类别会恢复群系刷怪。默认使用结构片段范围，第三方可以修改为整个结构范围。原版沼泽小屋使用空怪物列表，模组提供非空列表时根据实际列表重新构建，并缓存最近一次结果。

宿主结构由 WorldgenRegistries.Structure 和原生沼泽小屋表示。修改后的信息由当轮 StructureRules 消费。R196 的结构定义没有 26.4 的群系集合，初始设置传入空集。已保存的地形生成计划不能从刷怪重载中改写。修改器改变群系、生成阶段、地形适配或指定不支持的刷怪类别时会报错。只支持可映射到 GenerationStep.Decoration 的结构阶段。

### 5.6 群系刷怪与环境属性

[EnvironmentAttributeMap](src/main/java/net/minecraft/world/attribute/EnvironmentAttributeMap.java) 保存 Entry 的参数和修改器。直接填写属性值等同于 override。gameplay/natural_mob_spawns 使用 mob_spawn_settings 类型，支持 [MobSpawnSettingsModifier.overlay()](src/main/java/net/minecraft/world/attribute/modifier/MobSpawnSettingsModifier.java)。上层只替换明确列出的类别，空列表清除该类别，未列出的类别沿用下层。成本按实体类型合并。该属性不向客户端同步。

[TimelineReload](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/TimelineReload.java) 按维度、群系位置、时间轴和天气的顺序构建两端属性。参见[环境属性与同步](ENVIRONMENT_ATTRIBUTES.md)。位置层通过当前重载快照查询群系，避免持有上一轮的修改器。群系成本先由 MobSpawnSettingsBuilder 按阶段增删，再作为 overlay 应用。移除群系费用会露出下层同类费用。候选生物和附近生物分别读取所在位置的成本。R196 仍遍历已加载的生物计算刷怪预算。DFU 8 缺少 MapCodec.dispatch，AttributeTrack 在同一张表中读取可选的 modifier 和对应类型的关键帧。

[BiomeRules](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/modifier/BiomeRules.java) 把 R196 的 monster、animal、ambient 和 aquatic 四组原生条目转换为带权 SpawnerData，保留原列表的类别、权重和数量区间。原生空组不定义类别。移除最后一个已有条目会留下显式空组。按群系 ID 和原生群系对象缓存本轮属性。首次查询后直接改动原生列表要等下次资源重载才会生效。无法绑定实体类型或只绑定为 MISC 的原生条目会报错，以免被 SpawnerData 替换成猪。

[BiomeSpawnsMixin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/runtime/BiomeSpawnsMixin.java) 在主世界生成器取得查询坐标。自定义维度通过 ChunkGeneratorFactory 和 Dimensions.Provider 按三维坐标读取区块群系，区块不可用时查询生成器的 BiomeManager。结构覆盖优先，显式空覆盖阻止刷怪，清除覆盖后查询该位置的 NATURAL_MOB_SPAWNS。BiomeEdits 只保留地形计划。R196 其他原生生成器和直接调用 BiomeGenBase.getSpawnableList 的路径不在本次接入范围内。

[GameTests.costs](../../src/main/test/mods/gametest/GameTests.java) 绑定时间轴后检查主世界生成器返回的猪群数量、空怪物列表、继承的费用和解除绑定后的恢复。维度属性在解码时检查宿主可表示的刷怪配置，时间轴在注册表校验时逐帧检查，避免发布不可执行的数量分布。

[WorldgenRegistries.Biome](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenRegistries.java) 的 attributes 使用 EnvironmentAttributeMap.CODEC_ONLY_POSITIONAL。不能按位置取值的属性会导致数据包加载失败。[WorldgenData](../../src/main/test/datagen/java/example/WorldgenData.java) 生成的 example:karst 包含雾色和带权猪群。[WorldgenMod](../../src/main/test/mods/worldgen/WorldgenMod.java) 在 FMLCommonSetupEvent 读取示例包，此时环境属性、实体类型和数量提供器已注册。地形修改保留原始属性。[Biome.NETWORK_CODEC](src/main/java/net/minecraft/world/level/biome/Biome.java) 同步气候、特殊效果和允许同步的环境属性，省略刷怪表、特征与雕刻器。

服务端按注册表中声明的属性创建位置层，重载成功后重新收集属性键。原生群系投影从 R196 的刷怪列表构建初值。数据包群系没有声明 natural_mob_spawns 时从空设置开始。声明 overlay 时，按 26.4 的 ModifiableBiomeInfo.Builder 使用参数中的刷怪设置作为初值，未定义的类别继承维度层。直接赋值为 override 时保留整份设置，群系刷怪和成本修改器不会将它改写为 overlay。运行时计算与注册表原始值分开，保存和生成不会把修改器效果写回原始定义。位置层按单点采样，未实现空间插值。

### 5.7 群系气候和特殊效果

数据包的 worldgen/biome 条目必须提供 has_precipitation、temperature、downfall、effects.water_color、features 和 carvers。temperature_modifier 默认是 none。缺少必填字段的旧条目需要重新生成，读取旧存档内嵌的同类定义也受此限制。R196 的原生群系仍使用宿主投影，降水取 hasRainfall() 或 getEnableSnow()，基础温度、降水量和水色分别取 temperature、rainfall 和 waterColorMultiplier。原生水色乘数与现代水色的渲染含义有差异。

[Biome](src/main/java/net/minecraft/world/level/biome/Biome.java) 使用 26.4 的 ClimateSettings、TemperatureModifier 和 Precipitation。冻结区域和雪线计算复用宿主的 SimplexNoise、NoiseStack 和 WorldgenRandom，按查询位置与海平面计算，不缓存温度。[BiomeSpecialEffects](src/main/java/net/minecraft/world/level/biome/BiomeSpecialEffects.java) 读取水色、草色、树叶和干树叶颜色覆盖，以及 none、dark_forest、swamp 三种草色修改器。STRING_RGB_COLOR 接受六位十六进制、整数和三个浮点分量，输出 #rrggbb。宿主没有接入 FML 枚举扩展。

[WorldgenData](../../src/main/test/datagen/java/example/WorldgenData.java) 使用 ClimateSettingsBuilder 和 BiomeSpecialEffectsBuilder 构建示例群系。example:karst 使用 frozen 温度修改器并覆盖草色。[ChunkGeneratorFactory](src/main/java/org/moddedmite/fishloader/builtin/highway/game/dimensions/ChunkGeneratorFactory.java) 在自定义维度投影高度按数据群系 ID 查询基础温度和降水量。缺少注册表条目时沿用原生投影数据。原生天气、结冰积雪和客户端着色路径尚未替换。

BiomeGenerationSettings 和 PlacedFeature 已接入，群系各部分的修改由 ModifiableBiomeInfo 统一构建。

### 5.8 高度和浮点提供器

[HeightProvider](src/main/java/net/minecraft/world/level/levelgen/heightproviders/HeightProvider.java) 与 HeightProviderType 使用 minecraft:height_provider_type 分派 constant、uniform、biased_to_bottom、very_biased_to_bottom、trapezoid 和 weighted_list。常量直接编码成垂直锚点。独立地形编译与游戏启动共用同一个注册表实例。已删除 HeightProviderData 和 WorldgenPacks.height 手写分派。洞穴、峡谷和 HeightRangePlacement 持有 HeightProvider，运行时直接使用解码后的实例。

[VerticalAnchor.Context](src/main/java/net/minecraft/world/level/levelgen/VerticalAnchor.java) 包含 minY、height 和 seaLevel，支持 absolute、above_bottom、below_top 和 relative_to_sea_level。密度梯度、地表规则、放置高度、方块谓词及雕刻器都按生成设置解析锚点。密度图按三个字段共同缓存。R196 的生成器接口没有统一的 getSeaLevel，构建管线时从噪声设置传入海平面。独立放置含高度采样的特征时需通过 PlacementContext.wrap 提供上下文。

[FloatProviders](src/main/java/net/minecraft/util/valueproviders/FloatProviders.java) 使用 minecraft:float_provider_type 分派 constant、uniform、clamped_normal、trapezoid，支持按允许范围校验。

### 5.9 雕刻器和区块掩码

[WorldCarver](src/main/java/net/minecraft/world/level/levelgen/carver/WorldCarver.java) 使用 DIRECT_CODEC 分派类型，CODEC 和 LIST_CODEC 分别读取 Holder 和 HolderSet。WorldCarverTypes 注册 cave 和 canyon。独立地形编译与游戏共用雕刻器、浮点和整数提供器的类型注册表。自定义雕刻器直接向 BuiltInRegistries.CARVER_TYPE 注册 MapCodec。数据生成、存档地形计划和服务端重载均使用 Registries.CARVER。已删除 CarverData、WorldgenTypes.Carver 和 Dimensions.registerCarver。旧配置缺少 26.4 必填字段时需要重新生成，存档内嵌配置也受影响。

CaveWorldCarver 和 CanyonWorldCarver 使用 26.4 的参数、随机采样和隧道算法。ChunkPos 提供雕刻所需的区块和方块坐标换算。[WorldgenPipeline](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/scheduler/WorldgenPipeline.java) 按 X、Z 顺序遍历以目标区块为中心的 17×17 个来源区块，在每个来源区块中按雕刻器索引重设种子。CarvingMask 用区块内 X、Z 和世界 Y 寻址。掩码下界取生成范围与物理范围交集的最低 Y 加一，上界取最高 Y 减七。内置椭球雕刻排除下界，包含上界。

R196 没有区块升级与 Blender 过滤流程，沿用新生成区块的顶部保护范围。最终方块写入和不可雕刻方块保护仍由 ChunkTerrainBuilder 负责。已保存的生成计划继续独立于服务端重载。群系条目中的 carvers 已通过 WorldCarver.LIST_CODEC 接入 HolderSet。

### 5.10 放置修改器

[PlacementModifierTypes](src/main/java/net/minecraft/world/level/levelgen/placement/PlacementModifierTypes.java) 按 26.4 的顺序注册全部 18 个内置类型。PlacementModifier.CODEC 通过 minecraft:placement_modifier_type 分派。数据生成、地形加载和自定义类型注册共用同一组 MapCodec。自定义类型通过 RegisterEvent 或 DeferredRegister 注册，直接实现 modify、modifyXzDomain 和 codec。删除 PlacementModifierData、PlacementModifierTypes.Definition、Dimensions.registerPlacementModifier 以及 WorldgenPacks 的 JSON 分派。旧 fish:offset 和 xz_spread、y_spread 配置需重新生成。minecraft:offset 分别从 x、y、z 三个 IntProvider 采样。

[FeaturePlacer](src/main/java/net/minecraft/world/level/levelgen/placement/FeaturePlacer.java) 使用 BlockPos，按 26.4 的位置栈和修改器索引栈遍历。地形装饰调用 placeWithBiomeCheck，独立调用 place 遇到 BiomeFilter 会报错。随机分支中的谓词随地形计划绑定，存档缺失类型检查也遍历这些分支。水平范围使用 fish-resource 的 InclusiveRange。

宿主差异仍集中在执行上下文。R196 用 GenerationRegion、BlockInfo 和群系集合提供方块、流体、高度图和群系查询。环境扫描及方块谓词过滤仍依赖 BlockPredicateData 和宿主状态解析器。逐层放置使用宿主的流体判定，MOTION_BLOCKING_NO_LEAVES 暂时和 MOTION_BLOCKING 共用判定。直接创建含谓词的 PlacedFeature 需提供已绑定的谓词，数据包加载时由 WorldgenPacks 完成绑定。

26.4 的 PlacedFeature.feature 是 Holder<Feature>。R196 使用 Holder<FeatureData>，执行前还要解析方块状态、模板、处理器和子特征。PlacedFeature 的四种 Codec 已接入，群系生成设置已使用 LIST_OF_LISTS_CODEC，详见第 5.16 和 5.17 节。

26.4 的 FeatureTypes 注册 59 个类型，R196 当前声明其中 18 个。即使标识符一致，字段也有差异。以 simple_block 为例，26.4 使用 BlockStateProvider.CODEC 读取 to_place，现有实现读取 state。矿石替换使用宿主区域查询，树木支持下表中的组件。

#### 3D 世界生成数据迁移

重新运行数据生成器并更新存档内嵌的地形计划。旧版维度和特征文档不再兼容。26.4 的注册表路径仍为 `worldgen/feature`、`worldgen/carver` 和 `worldgen/block_state_provider`。

| 数据 | 26.4 字段及 R196 执行范围 |
| --- | --- |
| 维度 | 只写 type 和 generator。噪声生成器使用宿主种子和已注册结构集。原点放置类型为 minecraft:dimension_origin。 |
| 超平坦 | generator.settings 内写 layers、biome 和可选的 structure_overrides。层从维度最低 Y 开始，block 为方块 ID。宿主只生成无装饰层，拒绝启用湖泊、特征或非空结构覆盖。 |
| 矿脉和散矿 | targets 内每项包含 target 和 state。按顺序执行 predicate_type 规则，另需 size 和 discard_chance_on_air_exposure。 |
| 模板 | templates 内每项包含 weight 和 data。data.id 引用模板，data.rotations 可限制旋转。processors 可引用处理器列表。 |
| 树 | trunk_placer 支持 straight_trunk_placer，foliage_placer 支持常量半径和偏移的 blob_foliage_placer，minimum_size 支持 two_layers_feature_size。提供 trunk_provider、foliage_provider、below_trunk_provider 和空 decorators。当前不支持根系和装饰器。 |
| 地表噪声 | data/minecraft/worldgen/noise 下的 surface.json 和 surface_secondary.json 可由高优先级包覆盖。存档保存选中的参数，重载时使用该快照。 |

### 5.11 方块状态编解码

[BlockState](src/main/java/net/minecraft/world/level/block/state/BlockState.java) 的 FULL_CODEC 按方块注册表的 id 分派。StateDefinition.propertiesCodec 按属性名排序，用 Property.valueCodec 逐项构建状态，缺失或无效的值回退到方块注册的默认值。CODEC 还允许用方块标识符表示默认状态。R196 的状态是值对象，编码时按值比较。没有状态定义的原生方块仅能表示 metadata 0，编码其他 metadata 会报错，避免丢失状态。

独立地形编译时尚未绑定游戏方块，BlockStateData 保留标识符和属性名值。超平坦层、地形材料和特征共用这个引用格式。完整 JSON 改为 `{"id":"test:pillar","properties":{"axis":"y"}}`。旧 JSON 和含旧格式的地形计划需要重新生成。结构 NBT 调色板仍读取 Name 和 Properties。宿主地形加载时仍会严格拒绝未知属性和值，和游戏 BlockState.FULL_CODEC 的默认值回退有差异。

### 5.12 方块状态提供器

[BlockStateProvider](src/main/java/net/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProvider.java) 通过 BLOCK_STATE_PROVIDER_TYPE 注册表按 type 分派 MapCodec。DIRECT_CODEC 用 xor 区分完整方块状态和带 type 的提供器，简单提供器写成完整方块状态。CODEC 使用 RegistryCodecs.holder，字符串引用 BLOCK_STATE_PROVIDER 注册表条目。例子中 example:stone 生成 {"id":"minecraft:stone"}，example:copy_stone 生成 {"type":"minecraft:copy_properties","source":"example:stone"}。启动加载先把待绑定的注册表加入查询上下文，同一注册表内可以前向引用。重载后引用应指向新一批条目。

[BlockStateProviderTypes](src/main/java/net/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProviderTypes.java) 按 26.4 顺序接入 copy_properties、dual_noise、noise、noise_threshold、random_block、randomized_int、rotated、rule_based、simple 和 weighted。randomized_int 利用 R196 IntegerProperty 连续取值的约束检查两个端点。rotated 使用 AXIS、FACING 和 HORIZONTAL_FACING。提供器从 RegionView<BlockState> 读取现有方块，宿主没有 LevelAccessor。rule_based 使用第 5.13 节的 BlockPredicate。

数据生成和服务端动态注册表已经使用新提供器。独立地形计划还在使用 BlockStateProviderData、TerrainStateSampler 和 RuleBasedSampler，旧特征字段里的字符串仍代表方块。第 5.14 节已解决计划保存和恢复时的提供器引用。特征执行仍需随 Feature 字段一起切换。

### 5.13 方块谓词

[BlockPredicateType](src/main/java/net/minecraft/world/level/levelgen/blockpredicates/BlockPredicateType.java) 在 minecraft:block_predicate_type 注册 14 个类型。BlockPredicate.CODEC 按 type 分派。matching_blocks 和 matching_fluids 使用 HolderSet，matching_block_tag 使用 TagKey。matching_biomes 将区域返回的群系标识符与 Holder 键比较。流体的 source 和 level 来自 R196 FluidState。solid 和 replaceable 取宿主材质属性，高度与群系查询依赖 PlacementContext。volume_match 校验每轴偏移和上下界，按 X、Z、Y 顺序遍历闭区间。

[RuleBasedStateProvider](src/main/java/net/minecraft/world/level/levelgen/feature/stateproviders/RuleBasedStateProvider.java) 按声明顺序检查规则。命中后若 then 没有返回状态则继续，所有规则都未提供状态时采样 fallback。无结果时 getOptionalState 返回 null，getState 返回原处方块。示例 example:clear_column 检查当前位置和上方是否均为空气，命中后引用 example:stone。

缺少按面支撑、方块存活和实体碰撞查询，新注册表未接入 has_sturdy_face、would_survive 和 unobstructed。独立地形计划仍用 TerrainPredicate 和 BlockPredicateData。旧包使用 has_sturdy_face 时会在解码阶段报错。放置修改器的临时绑定表需等地形计划能解析游戏方块及标签后删除。单独编译时使用的 example:air 等地形标识符不一定存在于 BLOCK 注册表。

### 5.14 地形计划的注册表绑定

[WorldgenPacks](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPacks.java) 将 worldgen/block_state_provider 纳入地形计划。完成包优先级和条件过滤后，RegistryBuilder 按入选的键预先创建所有地形注册表。解码时共用 RegistryOps，先查本次计划的注册表，再查内置注册表。所有条目注册完成后绑定标签并冻结。前向引用可以直接取得 Holder，缺失引用在发布前报错。保存的仍是入选文件和标签，恢复时重新绑定。读取维度布局所需的 LEVEL_STEM、DIMENSION_TYPE 和 SETTINGS 保留独立读取路径，以便在模组缺失时判断维度是否应离线。

[VerifyWorldgen](../../src/main/test/datagen/java/example/VerifyWorldgen.java) 验证 copy_stone 引用稍后注册的 stone、覆盖 stone 后原计划仍指向石头、存档经过 JSON 往返后恢复原引用、缺失引用不替换已发布计划。启动前另检查内联提供器和组合谓词中缺失的类型。自定义类型的私有字段由其自身 Codec 校验。

这里保存了提供器注册表，旧 FeatureData 的执行路径仍需接入该注册表。26.4 的 SimpleBlockFeature 还依赖 canSurvive、双格植物、苔藓地毯和 scheduleTick。DiskFeature 需要可选状态采样和 markAboveForPostProcessing。R196 的 GenerationRegion 只有方块读写和范围查询，缺少这些行为时不能宣称相关特征完整对齐。

### 5.15 特征引用和执行绑定

[PlacedFeature](src/main/java/net/minecraft/world/level/levelgen/placement/PlacedFeature.java) 通过 RegistryCodecs.holder 读取 feature。引用形式解析为当前快照的 Holder.Reference，内联对象解析为 Holder.Direct。数据生成用 ctx.lookup 获取特征引用。保存计划时仍写入原始入选文档，恢复时重新绑定。缺失的放置引用在解码时失败。

[WorldgenPacks.FeatureBinding](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPacks.java) 直接编译注册表返回的对象，按对象身份复用结果并检测循环。18 种内置特征和旧方块状态提供器不再从原始文档二次解析。树木组件类型、数值类型和范围检查保留在解码或绑定阶段。自定义特征仍由原有 Definition 编译，解析其自定义字段时可访问当前快照的 RegistryOps。

### 5.16 嵌套放置和选择器

PLACED 注册表使用 PlacedFeature.DIRECT_CODEC。CODEC 读取单个放置特征，LIST_CODEC 读取集合或标签，LIST_OF_LISTS_CODEC 保留分步列表。加载时允许前向引用，在注册表冻结前绑定放置特征标签。生成示例 example:marker_sequence 引用 example:marker 对应的放置特征。getFeatures() 按声明顺序递归列出所有分支，保留重复引用。

SequenceFeature、SimpleRandomSelectorFeature、RandomSelectorFeature 和 WeightedRandomSelectorFeature 的子项及植被斑块的 vegetation_feature 都引用 PlacedFeature。每个子项从传入的原点执行自己的修改器。序列遇到失败立即停止，已写入的方块保留。普通随机选择器逐项检验 chance，全部未命中才执行 default。加权列表为空时返回失败。嵌套放置不继承顶层群系检查。

R196 在 FeatureBinding 中把 PlacedFeature 编译为 BoundPlacement，复用同一快照内的绑定结果，拒绝循环引用。组合特征的 MapCodec 仍由 FeatureData 分派，叶子特征和自定义类型仍依赖宿主的编译路径。26.4 的 Feature 类型注册和 WorldGenLevel 执行接口尚未整体接入。

### 5.17 群系生成设置

[BiomeGenerationSettings](src/main/java/net/minecraft/world/level/biome/BiomeGenerationSettings.java) 使用 WorldCarver.LIST_CODEC 读取 carvers，使用 PlacedFeature.LIST_OF_LISTS_CODEC 读取 features。两项都必须提供，无内容时写空数组。每个生成步骤可以引用标签或使用列表，空步骤保留原有序号。网络 Codec 不传输生成设置，接收端使用 EMPTY，R196 原生群系投影以 EMPTY 为初值。

datagen 使用 Builder 从当前注册表解析键，PlainBuilder 可直接添加 Holder。加载时先绑定标签，执行时从 Holder 取得雕刻器和放置特征。hasFeature 只查询顶层放置特征。存档恢复前的类型检查也扫描内联雕刻器、特征和放置修改器。

[BiomeGenerationSettingsBuilder](src/main/java/net/neoforged/neoforge/common/world/BiomeGenerationSettingsBuilder.java) 从原始设置复制可修改的列表，每轮按阶段应用修改。独立维度通过 BiomeEdits.Plan 保存已命名条目的增删。R196 未接入 26.4 的骨粉催生执行链路，本阶段省略 getBoneMealFeatures 和对应的标签缓存。

### 5.18 群系修改器注册与执行

[BiomeModifier](src/main/java/net/neoforged/neoforge/common/world/BiomeModifier.java) 提供 DIRECT_CODEC、REFERENCE_CODEC 和 LIST_CODEC。[BiomeModifiers](src/main/java/net/neoforged/neoforge/common/world/BiomeModifiers.java) 提供第 5.1 节列出的八种内置实现。第三方通过 DeferredRegister 向 NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS 注册 MapCodec。[WorldgenData](../../src/main/test/datagen/java/example/WorldgenData.java) 使用 NeoForgeRegistries.Keys.BIOME_MODIFIERS 注册 AddFeaturesBiomeModifier，输出 data/example/neoforge/biome_modifier/plain_ore.json。旧路径和旧类型 ID 不再读取。

[DatapackRegistries](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/DatapackRegistries.java) 在启动和重载时先预留特征、放置特征、雕刻器、群系和结构的键，绑定条目及标签后解码修改器。R196 每轮重载重建这些注册表。修改器与目标使用同一轮的 Holder。缺失目标会导致本轮加载失败。

[ModifiableBiomeInfo](src/main/java/net/neoforged/neoforge/common/world/ModifiableBiomeInfo.java) 缓存原始信息和执行五个阶段后的结果。同一个群系实例只执行一次。数据包编码读取原始值，运行时和网络编码读取修改结果。网络仍排除生成设置和服务端刷怪属性。测试模组 example:cool_biome 通过自定义序列化器修改气温，重载后从原始温度重新计算。

本地 26.4 源码中的 AddSpawnCostsBiomeModifier 和 RemoveSpawnCostsBiomeModifier 只判断阶段，没有调用 biomes.contains。这里保留该行为。两者要求提供 biomes，但会对所有可修改刷怪设置的群系执行。

R196 的独立维度仍冻结创建时的生成计划。BiomeRules 比较修改前后的结果，将具名特征和雕刻器的增删写入计划，原生矿物沿用 NativeOre。计划无法表达新增或移除内联对象，遇到这类修改会报错。单纯重排与重复次数不在计划支持范围内。原生渲染和天气仍受 R196 自身实现限制。

### 5.19 阶段 4 收尾审计

对照 26.4 源码和仓库内调用点，保留供模组调用的公开接口。例如 BiomeGenerationSettings.hasFeature、RemoveFeaturesBiomeModifier.allSteps 和 ModifiableStructureInfo.getModifiedStructureInfo。MobSpawnSettingsBuilder.disablePlayerSpawn 与本地 26.4 一致，只返回构建器本身，没有禁用刷怪的效果。

清理宿主中没有调用方的辅助方法，合并方块掉落参数构建逻辑。ModifierPacks 只负责准备当轮战利品修改器，测试与服务端共用 prepare。生效版本由 GameData 持有。ModifierReport 直接按注册表顺序记录生效条目和来源，类型从资源文件读取。

阶段 4 按 R196 可支持的范围收尾。第 5.13 至 5.18 节中的宿主限制仍然存在，尤其是按面支撑判断、独立维度的生成计划和原生群系行为。

## 6. 客户端资源

阶段 5 已完成 R196 可执行范围内的收尾。两个示例 JAR 均包含全部 11 份生成资产，通过了无窗口加载和重载检查。现代模型烘焙、结构化聊天组件和字幕 HUD 尚未接入，真实 GL 上传和音频设备播放未验证。各批实现范围及测试见 [5.6 收尾记录](DATAGEN_CLIENT_RESOURCES.md#56-示例打包和收尾)。

下列 6.1 至 6.4 描述 26.4 目标。Fish 当前的 `ModelProvider` 仍为抽象类，示例见 [ExampleData](../../src/main/test/datagen/java/example/ExampleData.java)。

### 6.1 模型和方块状态

`net.minecraft.client.data.models.ModelProvider` 是可实例化类，实现 `DataProvider` 和 `net.neoforged.neoforge.client.extensions.IModelProviderExtension`。公开构造器只有 `ModelProvider(PackOutput)`，公开只读字段 `modId` 来自 `output.getModIdOrDefault()`。移除显式 namespace 构造器。恢复默认 `registerModels` 行为、`modLocation` 和 `mcLocation`。

```java
final class ExampleModels extends ModelProvider {
    ExampleModels(PackOutput output) {
        super(output);
    }

    @Override
    protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
        blocks.createTrivialCube(ModBlocks.COPPER_ORE.get());
        items.generateFlatItem(ModItems.COPPER_INGOT.get(), ModelTemplates.FLAT_ITEM);
    }
}
```

- `getKnownBlocks()` 和 `getKnownItems()` 分别返回 `Stream<? extends Holder<Block>>` 和 `Stream<? extends Holder<Item>>`。默认遍历对应 BuiltInRegistries，匹配当前 Mod 命名空间。允许覆写以划分多个 Provider。
- 恢复上游模型模板、纹理槽、方块状态生成器、物品模型和收集器。方块状态按真实状态定义构建。缺失或重复定义报错。物品有显式定义时保留，未显式定义且未指定复制的 ItemBlock 使用对应方块模型。再处理复制和 donor 缺失，最终检查全部已知物品。允许独立命名的客户端物品定义。
- 验证 `blockstates/`、`models/block/`、`models/item/`、`items/` 的引用关系和实际模型加载。没有物品形态的方块不能凭同名 ID 生成物品。

### 6.2 粒子和图集

`net.neoforged.neoforge.client.data.ParticleDescriptionProvider` 保留受保护构造器 `(PackOutput)`、`protected final Map<Identifier, List<String>> descriptions`、`protected abstract void addDescriptions()`。以下均为受保护的实例方法，单帧也走 `spriteSet`。

```java
void spriteSet(ParticleType<?> type, Identifier baseName, int numOfTextures, boolean reverse)
void spriteSet(ParticleType<?> type, Identifier texture, Identifier... textures)
void spriteSet(ParticleType<?> type, Iterable<Identifier> textures)
```

用 `BuiltInRegistries.PARTICLE_TYPE.getKey(type)` 取得输出 ID。未注册类型抛 `NullPointerException`，非正帧数、空迭代或同一粒子重复定义抛 `IllegalArgumentException`。保留帧顺序和重复帧。生成 `assets/<ns>/particles/<path>.json`，键为 `textures`。例如基名 `example:spark`、3 帧、反向播放时生成以下内容。

```json
{"textures":["example:spark_2","example:spark_1","example:spark_0"]}
```

- 已删除 `sprite(Identifier, ...)` 和以粒子 ID 为首参的重载。[ParticleResources](src/main/java/net/minecraft/client/particle/ParticleResources.java) 和生成器均已移除 256 帧限制。验收包含 257 帧、资源重载后帧替换，以及帧龄到精灵的选择。
- 区分描述文件和图集来源。`net.neoforged.neoforge.client.data.SpriteSourceProvider` 继承 `JsonCodecProvider<List<Optional<WithConditions<SpriteSource>>>>`，构造器接收输出与 lookup future。用 `atlas(id).addSource(...)` 及其带条件重载写入 `assets/<ns>/atlases/<path>.json` 的 `sources`。图集使用 `net.minecraft.client.renderer.texture.atlas.SpriteSource` 的实际类型与 Codec。
- 客户端通过 `DependentDeferredRegister.createParticleProviders(...).registerSpriteRegistration(...)` 关联注册类型，调用 `ParticleResources.instantiateSpriteParticleRegistration`，按 `ParticleDescription.fromJson` 和图集解析帧。26.4 的 Provider 注释仍提到旧注册事件和 PNG 校验，实际注册与生成逻辑以方法体为准。数据生成不需要实例化渲染器。缺纹理在真实资源加载测试覆盖。

### 6.3 语言

`net.neoforged.neoforge.common.data.LanguageProvider` 使用公开构造器 `(PackOutput, String locale)`，Mod ID 取自 `getModIdOrThrow()`。通过 `addTranslations()` 填充按键排序的 `Map<String, Component>`，使用 `Codec.unboundedMap(Codec.STRING, ComponentSerialization.CODEC)` 输出 `assets/<modid>/lang/<locale>.json`。空表不写文件，重复键抛 `IllegalStateException`。

| API | 必须保留的语义 |
| --- | --- |
| `add(String, String)`、`add(String, Component)` | 字符串转 literal，普通文本仍可编码成字符串。复合文本保留结构、样式、参数和兄弟节点。 |
| `add(Block|Item|MobEffect|EntityType<?>|Fluid, String)` | 使用对象的 `getDescriptionId()`，补齐 `addBlock`、`addItem`、`addEffect`、`addEntityType`、`addFluid` 的 Supplier 形式。 |
| `add(TagKey<?>, String)`、`addTag` | 使用 `Tags.getTagTranslationKey`，覆盖非原版注册表与多级路径。 |
| `addDimension`、`addBiome`、`addKey` | 使用 `ResourceKey<Level>`、`ResourceKey<Biome>` 等基准签名和语言键规则。 |
| `add(GameRule<?>, ...)`、`add(GameRuleCategory, ...)`、`addGameRule` | 覆盖描述、分类和 Supplier 重载。`addTranslatableComponent` 只接受包含 `TranslatableContents` 的键。 |
| `addConfigCategory`、`addConfigValue` | 分类生成主键、button 与 tooltip。配置无翻译键时跳过，有注释时补 tooltip。 |

删除 `add(Object, String)`、以 Identifier 猜对象翻译键的快捷方法和 `addSubtitle`。字幕使用普通字符串键。统一 `net.minecraft.network.chat.Component` 和 `ComponentSerialization.CODEC`。按 `net.minecraft.locale.Language.loadFromJson` 的双消费者逻辑同时保留字符串视图和 Component 视图。客户端与服务端都要能读取复合翻译。验证 `en_us` 回退、`zh_cn` 覆盖、格式占位、资源包叠加和重载后移除旧键。

### 6.4 声音定义

公开类型统一到 `net.neoforged.neoforge.common.data.SoundDefinitionsProvider`、`SoundDefinition`、`SoundDefinition.Sound` 和 `SoundDefinition.SoundType`。移除 Highway API 的同名 record、`Builder` 和 `SoundBuilder`。运行时使用客户端声音注册与解析类型，不能让 datagen 的可变构建对象充当包读取模型。

- `protected SoundDefinitionsProvider(PackOutput)` 从 `getModIdOrThrow()` 取命名空间。`public abstract void registerSounds()` 注册条目。删除 ExistingFileHelper 参数。
- `definition()`、`sound(Identifier|String)`、带 `SoundType` 的两个重载均为受保护静态方法。`add` 支持 `Holder<SoundEvent>`、`SoundEvent`、`Identifier` 和 `String`。事件键仅取路径，文件归属输出 Mod。重复路径或空声音定义抛 `IllegalStateException`。没有事件时不生成文件。
- `SoundDefinition.definition().replace(...).subtitle(...).with(...)` 返回定义自身，支持单项与变参。声音用 `SoundDefinition.Sound.sound(Identifier, SoundType)` 创建。`SoundType.SOUND` 对应 `file`，`EVENT` 对应 `event`。
- `volume`、`pitch` 具备 float 和 double 重载，默认 1。两者及 `weight` 必须为正，权重默认 1。`stream()`、`preload()` 均有 boolean 重载，默认 false。`attenuationDistance(int)` 默认 16，输出字段为 `attenuation_distance`。
- 输出 `assets/<modid>/sounds.json`。默认文件声音用字符串简写，非默认值用对象，省略默认参数。只对声音名去掉 `minecraft:` 前缀。默认不写 `replace` 和空缺的 subtitle。

```java
@Override
public void registerSounds() {
    add(ModSounds.COPPER, definition()
            .subtitle("subtitles.example.copper")
            .with(sound("example:copper_hit"),
                  sound("example:copper_echo").weight(2).attenuationDistance(24)));
    add("tap", definition().with(sound("example:copper", SoundDefinition.SoundType.EVENT)));
}
```

此例假定 `ModSounds.COPPER` 为 `Holder<SoundEvent>`，对应 `example:copper`。语言 Provider 使用 `add("subtitles.example.copper", "铜锭碰撞")`。预期输出如下。

```json
{
  "copper": {
    "subtitle": "subtitles.example.copper",
    "sounds": ["example:copper_hit", {"name":"example:copper_echo","weight":2,"attenuation_distance":24}]
  },
  "tap": {"sounds":[{"name":"example:copper","type":"event"}]}
}
```

[ClientSounds](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/sound/ClientSounds.java) 要按 `SoundManager`、`SoundEventRegistration` 与实际声音类型的语义读回简写和对象。资源栈先合并同名事件，遇到 replace 才替换。再解析文件与跨命名空间事件引用。验证音量、音调、权重、字幕、流式、预加载和衰减距离确实传入后端。R196 后端尚未接通的字段要列为未完成。

本地 `SoundDefinitionsProvider.validate` 在检查 EVENT 时用当前事件名查询本地 Map，无法据此保证发现悬空引用。对照测试记录实际生成行为，另在资源加载测试覆盖缺失事件、缺失文件和循环引用，不给公开生成器附加不同的拒绝规则。

## 7. 实施顺序和验收

| 顺序 | 同批修改 | 进入下一步前的验证 |
| --- | --- | --- |
| 1 | 保留游戏包名，落实真实游戏对象、Loader 与 Loom 分端启动、注册阶段拆分、真实 Mod 夹具 | 两端独立启动。原版、MITE、目标 Mod 和依赖 Mod 对象身份正确。组件绑定时点符合第 1.4 节。无 setup、窗口和重复注册。正常游戏启动回归通过。 |
| 2 | RegistrySetBuilder、世界与可重载层、条件、资源管理器、生成器及子包 | 多 Mod 查询、输出过滤、跨层拒绝、前向引用、未绑定失败、子包隔离、缓存清理与两端合并通过。 |
| 3 | 配方、进度、战利品表、配方优先级及运行时读取 | 进度按 [Advancement 设计](ADVANCEMENT_MIGRATION.md) 第 6 节使用同一份 Mod 源码在两侧编译。配方解锁行为见第 4.1 节，其余按第 1.1 节处理 import。对照 Builder 的文件、条件和失败行为，验证实际合成、独立进度和优先级覆盖。 |
| 4 | 世界修改器、战利品修改器及执行路径 | 覆盖全部内置类型和各一个第三方 Codec。无索引加载、修改顺序、子表只执行一次、重建无叠加。 |
| [5](DATAGEN_CLIENT_RESOURCES.md) | 客户端包栈、音效、图集、粒子、模型、语言 | 使用生成的包启动实际客户端资源加载。分别核对生成、加载与后端行为，按宿主能力列出未完成项。 |
| 6 | 外部 Mod、发布物、示例与旧代码清理 | 在无旧生成目录、无依赖清单的环境重复运行，比较输出、发布 API 和实际消费结果。 |

**顺序 1 的实施边界**

1. 已保留原生 ItemBlock，接入构造期 intrusive holder、两张默认表与 AIR。已实现 ItemLike 和默认栈入口。继续跟踪形状、文本组件和 R196 原生栈构造的宿主缺口。
2. 在正常游戏里分离两次注册与组件绑定，再让两端生成进程共享已验证的注册阶段。不能用单独的生成模式开关改变同一个物品工厂的含义。
3. 同一次真实夹具运行收集事件顺序、工厂次数、对象身份和组件状态。选取异名方块物品、无物品方块、同名普通物品、依赖 Mod 的物品各一例。生成时验证模板可编码，游戏内验证自定义默认栈。顺序 1 在完成注册后观察静态表，最终分层查询与 Provider 输出留给顺序 2，不搭建临时生成器。

### 7.1 迁移交付物

- 用一个真实的示例 Mod 覆盖上述路径。迁移 [ExampleContent](../../src/main/test/datagen/java/example/ExampleContent.java)、[ExampleData](../../src/main/test/datagen/java/example/ExampleData.java) 和 [WorldgenData](../../src/main/test/datagen/java/example/WorldgenData.java)，去掉复制声明和手工构建事件。另设依赖 Mod 验证未被选择输出时仍可被引用。
- 重写 `Datagen264Test`、`ContentProviderTest`、条件测试、世界生成夹具、修改器测试和启动探针中的旧预期。保留覆盖面，增加同源码的基准对照。不能因为旧测试按简化 API 编写就继续保留旧 API。
- 更新 [Gradle 测试打包规则](../../gradle/dev/tests.gradle)、公开类型导出、类加载边界、编译视图、依赖锁、发布元数据与文档。重点核对 Loader 发行包、增强后的游戏编译包和 Loom 外部消费三者是否能解析同一签名。
- 生成两份可审查结果。一份列出基准与目标公开 API 的差集，另一份按测试用例列出产物差异和读回结果。缺失的游戏类型、未实现的 Builder、只保留字段但未生效的功能都计入未完成项。基准无对应物的 R196 玩法另列专属回归用例。

### 7.2 基准源码索引

以下相对路径均位于 `NeoForge-26.4.x`，便于实施时逐项核对。该工作区副本没有 Git 元数据。开始实现前记录基准文件摘要，避免快照漂移。

| 基准根目录 | 优先核对 |
| --- | --- |
| `src/main/java/net/neoforged/neoforge/` | `internal/CommonModLoader.java`、`data/loading/`、`data/event/`、`common/data/`、`common/extensions/IRecipeOutputExtension.java`、`common/conditions/ConditionalOps.java` |
| 同上 | `registries/NeoForgeRegistries.java`、`common/NeoForgeMod.java`、`common/world/`、`server/ServerLifecycleHooks.java`、`common/loot/`、`common/crafting/RecipePriorityManager.java` |
| 同上 | `registries/RegistryManager.java`、`registries/NeoForgeRegistryCallbacks.java`、`registries/DeferredRegister.java`、`registries/DeferredHolder.java`、`registries/DeferredBlock.java`、`registries/DeferredItem.java`、`internal/RegistrationEvents.java`、`internal/DataComponentModifiers.java` |
| `src/client/java/net/neoforged/neoforge/client/` | `loading/ClientDatagenModLoader.java`、`data/ParticleDescriptionProvider.java`、`data/SpriteSourceProvider.java`、`extensions/IModelProviderExtension.java` |
| 同上 | `registries/ClientRegistryManager.java`、`loading/ClientModLoader.java`、`ClientHooks.java` |
| `projects/neoforge/src/main/java/net/minecraft/` | `data/Main.java`、`data/DataGenerator.java`、`data/registries/VanillaRegistries.java`、`core/RegistrySetBuilder.java`、`data/recipes/`、`data/loot/`、`data/advancements/`、`world/item/crafting/`、`locale/Language.java` |
| 同上 | `core/registries/BuiltInRegistries.java`、`core/DefaultedMappedRegistry.java`、`world/level/ItemLike.java`、`world/level/block/Block.java`、`world/item/Item.java`、`world/item/BlockItem.java`、`world/item/ItemStack.java`、`world/item/ItemStackTemplate.java`、`core/component/DataComponentInitializers.java`、`data/info/RegistryComponentsReport.java`、`server/ReloadableServerResources.java` |
| `projects/neoforge/src/client/java/net/minecraft/client/` | `data/Main.java`、`data/models/`、`particle/ParticleDescription.java`、`sounds/SoundManager.java`、`resources/sounds/SoundEventRegistration.java` |
| `tests/src/main/java/net/neoforged/neoforge/debug/` | `VanillaDataGenTest.java`、`ConditionalRecipeTest.java`、`data/registries/DatapackEntryTests.java`、`loot/GlobalLootModifiersTest.java` |
