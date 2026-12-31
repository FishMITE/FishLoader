# R196 资源加载与 26.4 的依赖审计

R0–R8 的结果按下方各节记录。生成侧进度见[迁移文档](DATAGEN_MIGRATION.md)。外部 FishLoom 协议 3 已接入同一启动流程。基准为工作区 NeoForge-26.4.x 的 Minecraft 26.4.1 补丁后源码，以及 FishLoader 当前工作树和已有构建产物。上游路径中的 MC 指 `projects/neoforge/src/main/java/net/minecraft`，Neo 指 `src/main/java/net/neoforged/neoforge`。

## 决策

**保留父加载器上的资源接口。优先完成无界面的包读取，聊天展示单独排期。** 允许的适配集中在包身份与展示、Loader 提供的包来源。版本选择、资源覆盖、过滤、元数据和生命周期继续按 26.4 实现。Datagen、游戏客户端和服务端都已接入共享资源管理器。

撤回把整套资源接口移到 Highway 游戏侧的建议。决定可见性的是类加载器和源集，单纯换模块不会解决问题。也不建议为包标题实现一套同名的精简 Component。

## R0 原生选择

保留 R196 已选用户包。完整刷新时使用原生选择列表恢复顺序，避免重建内置包列表时丢失目录包和 ZIP。最终挂载规则见 R3。

## R1 共享资源管理器

[MultiPackResourceManager](../fish-resource/src/api/java/net/minecraft/server/packs/resources/MultiPackResourceManager.java)、`ResourceFilterSection` 和 `IdentifierPattern` 已由 fish-resource 在父加载器导出。类名和包名保持不变。`ResourceCodecs.PATTERN` 和 `ExtraCodecs.PATTERN` 引用同一个正则 Codec。两种过滤类型的模块检查仅增加各自 `RecordCodecBuilder` 实际使用的 DFU 类型。

过滤器读取失败时，沿用 26.4 的 `DatagenModLoader.isRunningDataGen()` 判断是否报告错误。该类的生成状态移到父加载器，`RegistryBootstrap` 在注册表初始化前调用 Fish 专用的 `beginDataGeneration()` 一次。生成和游戏运行使用独立进程。此处只共享状态，注册表和生成任务仍在 Highway。

客户端由 fish-resource 在原生管理器上缓存资源视图，取消跨模块的工厂参数。Datagen 的两种包视图和独立服务器英文翻译继续复用同一个管理器实现。服务端运行时的接入见 R4。

## R2 仓库发现和选择

[PackRepository](../fish-resource/src/api/java/net/minecraft/server/packs/repository/PackRepository.java)、[Pack](../fish-resource/src/api/java/net/minecraft/server/packs/repository/Pack.java)、`RepositorySource`、`PackSelectionConfig` 和 `PackCompatibility` 由 fish-resource 的父加载器导出。`FeatureFlag`、`FeatureFlagUniverse`、`FeatureFlagSet` 随包元数据下移，依赖注册表的 `FeatureElement` 留在 Highway。原有 fastutil 的 `HashCommon` 检查随 `FeatureFlagSet` 转移。

- 发现按来源加入顺序处理，单个来源内部按 ID 排序，后续同 ID 条目替换旧对象。重扫用原来的选择 ID 重建，已消失的包退出。
- 按 26.4 的 `Pack.Position.insert` 处理固定位置和必选包。`getSelectedIds` 和 `getAvailableIds` 排除隐藏包，`getSelectedPacks`、`openAllSelected` 包含已展开的子包。`expandAndRemoveRootChildren` 放在仓库内部，避免父加载器依赖 Highway 的 `ResourcePackLoader`。
- [ResourcePackLoader](src/main/java/net/neoforged/neoforge/resource/ResourcePackLoader.java) 使用 Loader 已挂载的路径。`buildPackFinder` 跳过 minecraft，将其他 Mod 按注册顺序挂在必选的 `mod_resources` 或 `mod_data` 下。R196 没有每个 Mod 的独立显示标志，当前均按隐藏子包处理。`assets` 和 `data` 可以从同一组根读取，只有一种目录的 Mod 也能参与发现。多根目录按类型分别记录命名空间，类路径首根优先。
- Datagen 和运行时共用 `Pack.ResourcesSupplier`。Datagen 仍严格检查元数据、排除生成目标并保留注册顺序。运行时允许省略 pack 节、描述或版本，分别处理原版和 NeoForge overlay。R196 缺少功能标志注册表，非空 enabled 列表仍拒绝加载。

**接口差异**。`PackLocationInfo`、`PackSource`、聊天链接和兼容性提示依赖完整聊天组件。当前以 ID 作为包身份和供应器参数，`Pack.Metadata` 保留描述的 `Dynamic<?>` 结构，不能当作已验证的聊天组件。`OverlayMetadataSection` 依赖 Highway 的 `ConditionalOps`，读取元数据暂放在 `ResourcePackLoader`。服务端事件接口见 R4。

**接入范围**。Datagen 已使用新供应器。[仓库测试](src/test/java/net/minecraft/server/packs/repository/PackRepositoryTest.java) 和双端启动探针使用新仓库验证选择及双视图。R3 已接入 R196 目录和 ZIP 选择界面，R4 已迁移存档数据包及事件入口。

## R3 客户端选择与挂载

[ClientPacks](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/ClientPacks.java) 将 R196 实际包对象交给同一套仓库规则处理。打开界面创建独立选择草稿，完整重载根据传入的用户包与宿主提供的内置包重新解析顺序。目录和 ZIP 的发现仍由原生 `ResourcePackRepository` 负责。`ResourceLocation.exists()` 只检查实际挂载的包，界面扫描不再改写全局验证索引。

| 从低到高 | 选择规则 |
| --- | --- |
| `vanilla` | 固定、必选，显示 Default |
| `mod_resources` | 固定、必选，隐藏子包 `mod/<id>`，按 Mod 注册顺序及原生根目录顺序展开。界面显示分组，可搜索 Mod ID |
| `mite` | 仅在宿主提供 `Minecraft.MITE_resource_pack` 时固定。按对象或实际文件路径排除重复项，另一份同名目录或 ZIP 仍可独立选择 |
| `file/<name>` | 用户目录或 ZIP，列表最上方优先。现有配置只保存文件名，顺序从低到高 |

[PackSelectionModel](src/main/java/net/minecraft/client/gui/screens/packs/PackSelectionModel.java) 处理双栏、选择、移动、重扫和提交。R196 继续提供图标、描述与本地化文本。当前没有现代聊天样式、独立高对比度选项或现代格式兼容性确认。客户端原生包按宿主接纳结果处理，不将旧版 pack_format 当成 26.4 的版本号。

[ResourcePackStore](src/main/java/org/moddedmite/fishloader/builtin/highway/game/menu/ui/ResourcePackStore.java) 通过仓库解析启动选择。Esc 放弃草稿。完成时重新扫描并关闭旧选择的 ZIP 句柄，即使文件名与排序没变也重新读取非空选择。刷新成功后才写入发生变化的选择。刷新或写入抛出异常时恢复原选择并尝试重载。不能恢复被外部替换的文件内容或保证所有 GL 状态原子回滚。

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 通过原生仓库、选择模型、临时配置和 `Minecraft.refreshResources()` 验证了启动恢复、内置顺序、隐藏分组、排序、未提交草稿、同名 ZIP 替换、撤包、重载失败回退和非内置同名目录。尚未进行图形客户端鼠标与 GL 验证。客户端最终语言表见 R5。

## R4 服务端数据包选择和重载

[HighwayResourceManager](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/HighwayResourceManager.java) 从 `ModResourceManager.packRoots()` 取得 Mod 根目录。`ResourcePackLoader.buildPackFinder` 构建必选的 `mod_data` 与隐藏子包 `mod/<id>`。`AddPackFindersEvent` 传入 `SERVER_DATA`、来源接收器和 `trusted=false`，监听器用 `addRepositorySource` 注册来源。包的必选状态与位置由 `PackSelectionConfig` 决定。同名来源由仓库按发现顺序覆盖。依赖聊天组件和 `PackSource` 的 `addPackFinders` 便捷方法仍缺失。

[SavePackSource](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/SavePackSource.java) 保留 R196 的 `fish-datapacks.json`。`enabled` 只列存档文件名，按低到高排序，空列表禁用全部存档包。没有配置时按文件名选择目录包和 ZIP。显式重复、路径越界、缺失文件、符号链接和非法 ZIP 条目会中断加载。存档选择固定在顶部，事件必选包按 BOTTOM 或 TOP 插到 Mod 组之前或之后。R196 的内置数据投影始终位于底层。

目录和挂载后的 ZIP 都使用 `PathPackResources`，覆盖层按服务端包版本解析。存档 ZIP 由当前供应器关闭，Loader 的文件系统继续由 Loader 持有。`HighwayResourceManager` 在一次重载内保留有容量限制的字节快照。`MultiPackResourceManager` 负责单文件、列举、资源栈和过滤，业务侧只从过滤后可见的 JSON 层记录条件与来源。普通查询也能读取二进制资源和附属元数据。配方与进度仍按原始 Mod ID 判断是否参与加载。

完整重载重新发现仓库。只重载 Data Maps 时重开上次选择的包描述符，保留原有顺序和覆盖层选择，重新检查路径，不重发事件、不刷新语言。独立服务器从已选包读取 `assets/<namespace>/lang/en_us.json`，覆盖仅含 assets 的 Mod。世界生成的存档冻结规则保持原样。

[ServerDataReloadTest](src/test/java/org/moddedmite/fishloader/builtin/highway/game/reload/ServerDataReloadTest.java) 覆盖过滤、重开、顺序、ZIP 覆盖层和替换、非法输入与旧快照隔离。`LaunchTest.registryServerData` 验证纯资产 Mod 的英文翻译、事件来源、切换存档、连续重载和失败回滚。

## R5 客户端与独立服务器语言加载

[LanguageFile.appendFrom](../fish-resource/src/api/java/org/moddedmite/fishloader/builtin/resource/api/LanguageFile.java) 负责双端 JSON 查询和解码。按命名空间查询 `lang/<code>.json` 的资源栈，保留来源，逐文件解码成功后才提交键。无效文件跳过并记录包名和路径。两端都由共享管理器执行过滤，不再从原生包列表直接取流。

[LanguageManagerMixin](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/mixin/LanguageManagerMixin.java) 在 R196 原生预扫描后，从实际挂载的 `listPacks()` 重建语言列表。`LanguageMetadataSection` 和 `LanguageInfo` 使用 26.4 的语言代码长度、非空名称和地区、可选双向文字标志。相同代码首次声明生效。默认包根元数据由 Loader 定位到游戏本体。挂载的 Mod、目录与 ZIP 均可增加语言。已选语言撤包后回落到英语，保留宿主 MITE 层。

[LanguageLoader](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/language/LanguageLoader.java) 依次处理英语、已声明的选中语言和 MITE。按命名空间、包顺序合并，包内旧 `.lang` 先于 JSON，高层旧包仍可覆盖低层 JSON。`ClientPackResources` 先查小写路径，再回退到 R196 的 `zh_CN`、`en_US` 和 `MITE` 等文件名，过滤器匹配小写路径。JSON 的两个菜单保留前缀通过 `KnownPack.isVanilla` 判断。旧语言入口、中文视频选项和 Unicode 检查仍由宿主桥接。未实现 `ClientPackSource` 的自定义管理器使用宿主自身的 Locale 加载流程。

独立服务器继续借用已选数据包的 `CLIENT_RESOURCES` 视图，仅加载 `en_us`。完整重载成功后更新原生翻译，局部重载及失败回滚不发布候选翻译。R196 仅有字符串表，结构化聊天组件、双向排版器和 26.4 的空翻译错误界面仍缺宿主支持。

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 验证语言元数据优先级、大小写、双向标志、撤包、未声明语言、英语回退和跨格式过滤。`HighwayProbe` 与 `SoundChecks` 覆盖物品、方块、实体、字幕、菜单保留键和独立服务器重载。

## R6 服务端业务读取与诊断

[HighwayResourceManager](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/HighwayResourceManager.java) 负责捕获有大小限制的包快照，按命名空间和路径存放字节。查询交给 `MultiPackResourceManager`。删除全局 JSON 栈、优先级计数和 `FileResource` 子类。目录列举只访问该命名空间内匹配前缀的路径。

[DataFiles](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/DataFiles.java) 使用 `FileToIdConverter.json` 取得过滤后的文件和逻辑 ID，按本次重载记录条件结果。

| 使用方 | 选择规则 |
|---|---|
| 动态注册表、战利品表、谓词、物品修改器、原生矿物适配 | `listMatchingResources` 选择最终文件后再解析。条件失败不恢复低层文件 |
| 全局战利品修改器 | 保留资源栈中所有来源供诊断，仅解析最高层。被覆盖的坏 JSON 不阻止重载 |
| 标签、Data Maps | `listMatchingResourceStacks` 按同一 ID 从低到高合并。标签仍由 `TagLoader` 加载 |
| 配方、进度 | 按栈保留 Fish 的 Mod 显式启用和同名冲突检查。显式高层包覆盖下层，启动期配方延迟由 `CraftingPacks` 决定 |

[HighwayResourceReload](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/HighwayResourceReload.java) 用包 ID 和资源路径标识来源。`explain` 精确匹配路径，`dump` 保留原有来源文本。条件结果和摘要与成功的会话快照一起发布。局部重载只替换参与本次加载的 Data Maps 记录，移除已删除的层，其他记录沿用上次提交值。失败时保留上一版本。

R196 仍采用严格 JSON 校验和整轮失败回滚。与 26.4 的 `SimpleJsonResourceReloadListener.scanDirectory` 在单个文件解析失败后记录错误并继续的行为有差异。

## R7 客户端原生资源与图集

[SimpleResourceManagerMixin](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/mixin/SimpleResourceManagerMixin.java) 将可转换成 `Identifier` 的原生 `getResource` 和 `getAllResources` 请求交给本轮挂载的 `CLIENT_RESOURCES` 视图。缺失或被过滤时抛出原生调用方期望的 `FileNotFoundException`。批量打开中途失败会关闭已打开的流。`ResourceLocation.exists()` 在挂载后使用相同查询结果。R196 无法转换为现代标识符的混合大小写路径仍由宿主读取，这类请求不经过现代过滤器。

[NativeResource](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/NativeResource.java) 将选中的资源交给 R196，按需从 `Resource.metadata()` 取得指定节，再交给原生 `MetadataSerializer`。单查允许更高层的独立 `.mcmeta` 覆盖，栈查询使用各层自己的元数据。两种查询均遵循包过滤。

[AtlasTextures](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/AtlasTextures.java) 对 R196 的 `textures/items/` 和 `textures/blocks/` 查询分别检查单数、复数路径。先对两个真实路径各自执行过滤，再按来源包顺序选取，高层优先，同包优先单数路径。该适配也覆盖 `minecraft` 命名空间。删除原先的反向包列表和逐包 `resourceExists` 探测。现代图集仍由 `SpriteSourceList` 处理，R196 继续负责拼接和上传。

进度界面在资源视图变更时清空已命中和缺失的图片缓存。音效定义、文件查找与延迟播放流已经使用共享视图，沿用现有实现。

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 验证默认命名空间的路径选择、仅元数据覆盖、仅元数据过滤、整张图片过滤、原生存在性及缺失异常。`HighwayProbe` 验证高层旧路径覆盖和同包现代路径优先。无窗口测试未覆盖实际 GL 上传和渲染。

## R8 包根统一与收尾

[ModResourceManager](../../src/loader-compat/java/net/xiaoyu233/fml/ModResourceManager.java) 只通过 `packRoots()` 提供 Mod 包根，顺序与注册表一致，内置模块定位到各自的私有目录。已删除 `assetRoots()`、`dataRoots()`、`FishLoader.dataRoots()` 及对应访问授权。调用方需要自行区分包根和包内目录。

| 入口 | 包根的使用方式 |
|---|---|
| Datagen | `ResourcePackLoader.openModPacks` 严格校验依赖包，排除生成目标 |
| 客户端 | `ModResourcePack.discover` 将同一 Mod 的根逆序挂载，保证首个类路径根优先。即使没有可见资源域，也保留带 `pack.mcmeta` 的根，使过滤器能作用于低层资源 |
| 游戏服务端 | `HighwayResourceManager` 根据仓库选择建立本轮快照。独立服务器的英文翻译读取已选包的 assets，数据文件读取 data |

`LaunchTest.highwayBeforeGameWithoutLegacy` 在客户端添加仅含 Mod 描述和过滤元数据的外部 Mod。`ClientPackChecks` 检查该包已挂载、目标图片被隐藏、相邻图片仍可用。双端注册探针检查仅含 assets、仅含 data 和内置模块的根及注册顺序。

验收范围为仓库内无窗口加载与重载。R196 的混合大小写原生路径、聊天组件、图形界面操作和 GL 状态仍有 R2、R3、R7 所列限制。

---

以下为迁移前的依赖审计和旧 Datagen 实施顺序。其中的 R 编号仅用于当时的生成侧计划，当前运行时以本文上半部分为准。

## 一、哪些类型不能直接搬动

| 依赖 | 在当前代码中查到的事实 | 影响 |
|---|---|---|
| 资源入口 | [Resource](../fish-resource/src/api/java/net/minecraft/server/packs/resources/Resource.java) 从 PackResources 读取 packId 和 knownPackInfo。ResourceManager.listPacks 直接暴露 PackResources | 资源身份可以脱离标题和聊天链接工作 |
| 标签与注册表 | [TagLoader](src/api/java/net/minecraft/tags/TagLoader.java) 的加载方法接收 ResourceManager。[Registry](src/api/java/net/minecraft/core/Registry.java) 和 MappedRegistry 的 prepareTagReload 接收 TagLoader.LoadResult，TagNetworkSerialization 也引用该嵌套类型 | 整体下移会继续牵动注册表。FileToIdConverter 及其扩展也直接引用 ResourceManager |
| 模块边界 | [BuiltinBoundaries](../../src/builtinTools/java/org/moddedmite/fishloader/builtin/BuiltinBoundaries.java) 检查父加载器导出引用。Highway 的 API 可以直接依赖 fish-resource 的 API，反向不通。游戏实现由 Knot 加载 | 父接口的方法签名不能直接引用游戏侧的 Component，也不能靠增加 Gradle 编译依赖解决 |
| 聊天展示 | MC/server/packs/PackLocationInfo.java 和 repository/PackSource.java 要求 Component、翻译、颜色、插入文本和 HoverEvent。MC/network/chat/Style.java 还涉及 ClickEvent、FontDescription，其下有 Dialog、ResolvableProfile、EntityType、ItemStackTemplate | 暂缓 TextColor 与 ChatFormatting。R196 的 ChatMessageComponent 无法保留完整语义 |
| 包描述 | MC/server/packs/metadata/pack/PackMetadataSection.java 的正常和回退编解码均依赖 ComponentSerialization.CODEC | 延迟显示可行，完整的组件校验仍然缺失，不能宣称元数据完全对齐 |

对已有 `build/modules/{fish-highway,fish-resource}/classes/java/api` 的 class 文件做了静态引用扫描。将内部类归到外部类，按 Minecraft 和 NeoForge 类名反向遍历，从 PackResources 可达 233 个顶层类型中的 134 个（含自身）。这是评估改动范围的保守指标，包含签名和嵌套类引用，不代表需要修改 134 个文件或它们都会在启动时加载。上表中的关键依赖已逐项核对源码。

## 二、建议的兼容边界

### 1. 保留资源包身份，延迟显示

- 在 fish-resource 的 API 源集中提取上游 PackMetadataResources 的根文件、元数据、isHidden 和关闭契约。把现有 packId、knownPackInfo 保留在这一层。暂缓 location()、PackLocationInfo、PackSource.decorate 和 createChatLink。明确这是**签名差异**，期间不保证与上游编译产物二进制兼容。
- AbstractPackMetadataResources 直接移植上游按需读取和缓存逻辑。只在构造和身份委托处改用现有的包 ID、可选 KnownPack。OverlayedPackResources 从主包取得身份、根文件和元数据。不要引入第二套资源查询接口。
- PathPackResources 的查找、命名空间枚举、列举与路径校验按 MC/server/packs 同名类移植。保留上游目录大小写调试检查与开发环境差异的待办。读包类不引用 Highway 的 SharedConstants、Pack.Metadata 或游戏对象。由 Highway 负责根据版本选择 overlay 并组装供应器。R2 的嵌套供应器保留包 ID 适配，完整签名等待 PackLocationInfo。
- 在 Highway 内部读取 pack 节时保留 description 的原始 JSON 结构，禁止转为纯字符串、丢弃翻译参数或伪造空标题。区分字段缺失、JSON null 和已提供内容。不把 JsonElement 公开成上游 Component 类型。此阶段只能校验元数据结构、格式和覆盖规则，不能判断所有组件是否合法。若需要展示或生成聊天链接，留给完整组件实现。不要以原始 JSON 作为可执行聊天事件输入。
- 退出条件为真正的 Component、ComponentSerialization、PackSource 与 PackLocationInfo 在同一可见边界可用。届时恢复 location()，把 packId 和 knownPackInfo 还原为默认方法，恢复标准构造器和 Pack.ResourcesSupplier，删除内部描述暂存。仅移植一个 Component 类并不能满足退出条件。

### 2. Loader 只负责给出真实包根

[ModResourceManager](../../src/loader-compat/java/net/xiaoyu233/fml/ModResourceManager.java) 已经有注册顺序和内置模块身份。assetRoots 和 dataRoots 返回的是包内目录，不能直接传给 PathPackResources，因为它会再拼接 assets 或 data。也不能只按这两个目录筛选，只有 filter 的包仍然会影响低优先级资源。

| 来源 | 应提供的根与打开方式 |
|---|---|
| 独立目录 | 指向包含 pack.mcmeta、assets 或 data 的目录，交给 PathPackResources |
| 独立物理 ZIP/JAR | 当前生成入口不直接打开归档。若以后支持此输入，再接入 FilePackResources 并验证归档所有权 |
| Loader 已挂载的 ZIP 文件系统 | 使用 [ModContainer.getRootPaths](../../src/main/java/net/fabricmc/loader/api/ModContainer.java) 提供的 Path。不得把归档内部路径转成 File，也不得关闭 Loader 持有的文件系统 |
| 内置模块 | 使用 META-INF/fishloader/builtins/&lt;id&gt;/ 作为私有包根。共享 Loader 的 assets 独立处理，不能把同一 JAR 整体作为每个模块的包 |
| 同一 Mod 的多个开发根 | 保留 getRootPaths 首根优先。元数据与资源分别按相同顺序查找。组为一个逻辑包，防止同名标签进入资源栈两次。不能把开发根当作已声明的 overlay |

参考 Neo/resource/ResourcePackLoader.createPackForJarContents 的目录、归档、其他内容三路分派。FishLoader 的输入是 ModContainer，不需要复制整套 FML ModList。分组时要保留真实 Mod ID，不能根据资源命名空间决定排除对象。event_peer 可以提供 example 命名空间的配方。

## 三、Datagen 和游戏加载有不同的元数据规则

审计中影响结果最大的差异来自 MC/server/packs/repository/Pack.readPackMetadata、Neo/resource/ResourcePackLoader.readMeta 和 Neo/data/event/DataGeneratorConfig.createResourceManager 三处。

| 场景 | 26.4 行为 | FishLoader 应如何处理 |
|---|---|---|
| 显式 existing 目录 | 直接创建 PathPackResources，无需先通过 Mod 元数据筛选 | 保持该行为。不要自动附加第一个匹配 Mod 的 overlay |
| Datagen 的依赖 Mod | 调用 Pack.readPackMetadata。pack 节缺失返回 null，格式解析异常时尝试 FALLBACK_TYPE，仍失败则跳过 | 默认保持严格。优先给仓库自有依赖夹具和需要参与生成的内置包提供真实元数据，不能悄悄合成当前版本 |
| 游戏侧 Mod 包 | ResourcePackLoader.readMeta 允许缺省描述和格式，缺失元数据时可使用位置标题和兼容状态。两类 overlay 分别处理异常 | 仅用于游戏侧。不能拿游戏侧的宽松逻辑替代 Datagen 的读取规则 |
| 过滤 | MultiPackResourceManager 按命名空间加入资源包或仅过滤项。NeoForge 同一条规则同时匹配命名空间和路径 | 保留已有实现。测试过滤包时，严格 Datagen 的依赖包还要有合法的 pack 节 |

审计时检查了改动前的构建产物。build/event-peer/event-peer.jar 含 data/example/recipe/peer.json，build/worldgen-example/worldgen-example.jar 含 assets/example/sounds.json，二者当时均无根 pack.mcmeta。R5 已为这两个依赖夹具补齐元数据。作为**非生成目标的依赖**加入严格流程时会被跳过。作为生成目标则本就应排除。若要读取没有元数据的手写目录，使用明确的 existing 输入。不能把生成目标的旧输出作为补救来源。

版本选择先取原版 overlays，再追加 neoforge:overlays，随后 OverlayedPackResources 逆序查找。兼容性分类与是否打开包是两件事，不要额外按 TOO_OLD 或 TOO_NEW 过滤。非空 features.enabled 还依赖目前缺失的 FeatureFlags.CODEC，不能用空集合吞掉未知标志。

## 四、接入顺序和验收条件

1. **R4 验证目录和已挂载的 JAR。** 两者都使用 PathPackResources。用同一批文件验证根文件、命名空间、无目录项的 JAR、单文件与列举一致、元数据缓存和两层覆盖。关闭资源管理器后，借用的文件系统应继续可用。独立归档读取器的移除原因见[迁移范围审计](DATAGEN_SCOPE_AUDIT.md)。
2. **R5 版本。** [WorldVersion](../fish-resource/src/api/java/net/minecraft/WorldVersion.java) 与 KnownPack 已同属 fish-resource，启动和生成调用 SharedConstants.tryDetectVersion。R196 身份与目标格式分开，资源格式为 104.0，数据格式为 129.0。
3. **R5 归档与包发现。** [内置打包脚本](../../gradle/modules/builtins.gradle) 已包含模块私有 pack.mcmeta 和归档检查。[启动测试脚本](../../gradle/dev/tests.gradle) 为依赖 Mod 加入元数据，注册专用目标 JAR 仍不带生成产物。保留无元数据的 only_data 反例。ModResourceManager.packRoots 返回真实包根，ResourcePackLoader 负责严格读取和目标排除。该入口暂不替代游戏的宽松加载规则。
4. **R6 仓库生成任务已切换。** [DataMain](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/DataMain.java) 在 Knot 内完成注册，按实际 ModContainer 派发事件。ServiceLoader 仍负责发现生成入口。静态注册表叠加生成条目后交给两个分端事件。每个进程各自创建 CLIENT_RESOURCES 和 SERVER_DATA 管理器。原版来源只覆盖 R196 挂载游戏根，未接入客户端外置资产。
5. **R6 仓库内消费端验证。** 两侧 GatherDataEvent 都检查原版包顺序、依赖 Mod 配方来源、手写纹理、目标排除和真实注册对象身份。保留 SharedOutput 及当批引用检查。generateWorldgenFixture 在两端检查纯过滤包、existing 与依赖包同名标签、原版和 NeoForge 两层覆盖，分别核对单查、列举与资源栈。同一 Mod 多根优先级和格式回退由 ResourcePackLoaderTest 单独覆盖。DataGeneratorConfigTest 检查构造和 Provider 失败时逐包关闭及异常保留。SharedOutputTest 检查发布中断后恢复旧文件、手写文件及清单。
6. **游戏重载的后续实现。** 运行时的资源选择、语言和业务读取已分别在上文 R4、R5、R6 落地。

**外部启动已验证。** 协议 3 以主源集类目录和原始资源组成 Mod，独立生成源集通过 ServiceLoader 发现监听器。游戏侧读取器维持现状。
