# R196 资源加载与 26.4 的依赖审计

审计后的实施进度见[迁移文档](DATAGEN_MIGRATION.md)。仓库双端生成已接入第 4 步并完成第 5 步的仓库内验证。外部 FishLoom 协议 2 的独立生成流程尚未切换。基准为工作区 NeoForge-26.4.x 的 Minecraft 26.4.1 补丁后源码，以及 FishLoader 当前工作树和已有构建产物。上游路径中的 MC 指 `projects/neoforge/src/main/java/net/minecraft`，Neo 指 `src/main/java/net/neoforged/neoforge`。

## 决策

**保留父加载器上的资源接口。优先完成无界面的包读取，聊天展示单独排期。** 允许的适配集中在包身份与展示、Loader 提供的包来源。版本选择、资源覆盖、过滤、元数据和生命周期继续按 26.4 实现。先让 Datagen 消费这条链，游戏侧两套现有读取器暂不替换。

撤回把整套资源接口移到 Highway 游戏侧的建议。决定可见性的是类加载器和源集，单纯换模块不会解决问题。也不建议为包标题实现一套同名的精简 Component。

## 一、哪些类型不能直接搬动

| 依赖 | 在当前代码中查到的事实 | 影响 |
|---|---|---|
| 资源入口 | [Resource](../fish-resource/src/api/java/net/minecraft/server/packs/resources/Resource.java) 从 PackResources 读取 packId 和 knownPackInfo。ResourceManager.listPacks 直接暴露 PackResources | 资源身份可以脱离标题和聊天链接工作 |
| 标签与注册表 | [TagLoader](src/api/java/net/minecraft/tags/TagLoader.java) 的加载方法接收 ResourceManager。[Registry](src/api/java/net/minecraft/core/Registry.java) 和 MappedRegistry 的 prepareTagReload 接收 TagLoader.LoadResult，TagNetworkSerialization 也引用该嵌套类型 | 整体下移会继续牵动注册表。FileToIdConverter 及其扩展也直接引用 ResourceManager |
| 模块边界 | [BuiltinBoundaries](../../src/builtinTools/java/org/moddedmite/fishloader/builtin/BuiltinBoundaries.java) 检查父加载器导出引用。Highway 的 API 可以直接依赖 fish-resource 的 API，反向不通。游戏实现由 Knot 加载 | 父接口的方法签名不能直接引用游戏侧的 Component，也不能靠增加 Gradle 编译依赖解决 |
| 聊天展示 | MC/server/packs/PackLocationInfo.java 和 repository/PackSource.java 要求 Component、翻译、颜色、插入文本和 HoverEvent。MC/network/chat/Style.java 还涉及 ClickEvent、FontDescription，其下有 Dialog、ResolvableProfile、EntityType、ItemStackTemplate | 已有的 TextColor 与 ChatFormatting 只能表示颜色和格式。R196 的 ChatMessageComponent 无法保留完整语义 |
| 包描述 | MC/server/packs/metadata/pack/PackMetadataSection.java 的正常和回退编解码均依赖 ComponentSerialization.CODEC | 延迟显示可行，完整的组件校验仍然缺失，不能宣称元数据完全对齐 |

对已有 `build/modules/{fish-highway,fish-resource}/classes/java/api` 的 class 文件做了静态引用扫描。将内部类归到外部类，按 Minecraft 和 NeoForge 类名反向遍历，从 PackResources 可达 233 个顶层类型中的 134 个（含自身）。这是评估改动范围的保守指标，包含签名和嵌套类引用，不代表需要修改 134 个文件或它们都会在启动时加载。上表中的关键依赖已逐项核对源码。

## 二、建议的兼容边界

### 1. 保留资源包身份，延迟显示

- 在 fish-resource 的 API 源集中提取上游 PackMetadataResources 的根文件、元数据、isHidden 和关闭契约。把现有 packId、knownPackInfo 保留在这一层。暂缓 location()、PackLocationInfo、PackSource.decorate 和 createChatLink。明确这是**签名差异**，期间不保证与上游编译产物二进制兼容。
- AbstractPackMetadataResources 直接移植上游按需读取和缓存逻辑。只在构造和身份委托处改用现有的包 ID、可选 KnownPack。OverlayedPackResources 从主包取得身份、根文件和元数据。不要引入第二套资源查询接口。
- PathPackResources、FilePackResources 的查找、命名空间枚举、列举、前缀、惰性打开及 SharedZipFileAccess 生命周期按 MC/server/packs 同名类移植。保留上游目录大小写调试检查与开发环境差异的待办。读包类不引用 Highway 的 SharedConstants、Pack.Metadata 或游戏对象。由 Highway 负责根据版本选择 overlay 并组装供应器。上游嵌套供应器的签名暂缓，记录在 API 差异清单中。
- 在 Highway 内部读取 pack 节时保留 description 的原始 JSON 结构，禁止转为纯字符串、丢弃翻译参数或伪造空标题。区分字段缺失、JSON null 和已提供内容。不把 JsonElement 公开成上游 Component 类型。此阶段只能校验元数据结构、格式和覆盖规则，不能判断所有组件是否合法。若需要展示或生成聊天链接，留给完整组件实现。不要以原始 JSON 作为可执行聊天事件输入。
- 退出条件为真正的 Component、ComponentSerialization、PackSource 与 PackLocationInfo 在同一可见边界可用。届时恢复 location()，把 packId 和 knownPackInfo 还原为默认方法，恢复标准构造器和 Pack.ResourcesSupplier，删除内部描述暂存。仅移植一个 Component 类并不能满足退出条件。

### 2. Loader 只负责给出真实包根

[ModResourceManager](../../src/loader-compat/java/net/xiaoyu233/fml/ModResourceManager.java) 已经有注册顺序和内置模块身份。assetRoots 和 dataRoots 返回的是包内目录，不能直接传给 PathPackResources，因为它会再拼接 assets 或 data。也不能只按这两个目录筛选，只有 filter 的包仍然会影响低优先级资源。

| 来源 | 应提供的根与打开方式 |
|---|---|
| 独立目录 | 指向包含 pack.mcmeta、assets 或 data 的目录，交给 PathPackResources |
| 独立物理 ZIP/JAR | 能取得真实归档文件时使用 FilePackResources。管理器关闭时释放自己打开的归档 |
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

1. **R4 先验证真实目录和 ZIP。** 在 fish-resource 提取上述元数据契约，直接移植 AbstractPackMetadataResources、PathPackResources 和 FilePackResources 的读取逻辑。用同一批文件分别从目录、物理 ZIP 和挂载 ZIP 读取。验证根文件、命名空间、无目录项 ZIP、单文件与列举一致、元数据缓存、打开失败、两层覆盖、关闭后可替换归档。挂载 ZIP 的文件系统应继续可用。不要为验证读包提前改变客户端对旧资源路径的处理。
2. **R5 版本。** [WorldVersion](../fish-resource/src/api/java/net/minecraft/WorldVersion.java) 与 KnownPack 已同属 fish-resource，启动和生成调用 SharedConstants.tryDetectVersion。R196 身份与目标格式分开，资源格式为 104.0，数据格式为 129.0。
3. **R5 归档与包发现。** [内置打包脚本](../../gradle/modules/builtins.gradle) 已包含模块私有 pack.mcmeta 和归档检查。[启动测试脚本](../../gradle/dev/tests.gradle) 为依赖 Mod 加入元数据，注册专用目标 JAR 仍不带生成产物。保留无元数据的 only_data 反例。ModResourceManager.packRoots 返回真实包根，ResourcePackLoader 负责严格读取和目标排除。该入口暂不替代游戏的宽松加载规则。
4. **R6 仓库生成任务已切换。** [DataMain.Registered](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/DataMain.java) 在 Knot 内完成注册，按实际 ModContainer 派发事件。ServiceLoader 仍负责发现生成入口。静态注册表叠加生成条目后交给两个分端事件。每个进程各自创建 CLIENT_RESOURCES 和 SERVER_DATA 管理器。原版来源只覆盖 R196 挂载游戏根，未接入客户端外置资产。
5. **R6 仓库内消费端验证。** 两侧 GatherDataEvent 都检查原版包顺序、依赖 Mod 配方来源、手写纹理、目标排除和真实注册对象身份。保留 SharedOutput 及当批引用检查。generateWorldgenFixture 在两端检查纯过滤包、existing 与依赖包同名标签、原版和 NeoForge 两层覆盖，分别核对单查、列举与资源栈。同一 Mod 多根优先级和格式回退由 ResourcePackLoaderTest 单独覆盖。DataGeneratorConfigTest 检查构造和 Provider 失败时逐包关闭及异常保留。SharedOutputTest 检查发布中断后恢复旧文件、手写文件及清单。
6. **R7 单独评估游戏重载。** [HighwayResourceManager](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/HighwayResourceManager.java) 拥有按次冻结的 JSON 字节、来源诊断、链接与 ZIP 路径检查、条目及字节上限、世界存档包选择。其 IndexedPack.files 每个 ID 只保存最后一份，stacks 却保留多份。不能直接把 listPacks() 转交 MultiPackResourceManager 并假定重载行为等价。必须先验证同名资源栈、诊断、回滚和限制仍然成立。原生客户端的语言、纹理和音效另行接入。

**下一步评估外部 FishLoom 启动协议。** 先核对独立生成进程的游戏类路径、注册专用 Mod 来源及生成入口发现方式。游戏侧读取器维持现状。
