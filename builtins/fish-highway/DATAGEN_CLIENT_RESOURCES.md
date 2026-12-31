# 阶段 5 设计 · 客户端资源生成与加载

客户端、服务端和 Datagen 的包发现、过滤、语言加载及 R196 限制见[资源加载审计 R0–R8](RESOURCE_LOADING_AUDIT.md)。

**5.0 已接入客户端包栈，5.1 已完成声音生成和 R196 可执行部分。5.2 已接通图集生成、包栈和 R196 拼接，物品模型类型表受烘焙接口阻塞。5.3 已接通粒子描述生成和帧集重载。5.4 已接通基础模板、材质、普通模型收集器、条件解析、资源发现、覆盖校验和 ItemBlock 自动补全，完整状态与物品定义仍受烘焙接口阻塞。5.5 已接入纯文本生成、客户端翻译和独立服务端英文重载，完整组件和字幕显示未接入。5.6 已完成仓库内清理和示例装包验证。** 本文细化[迁移计划第 6 节](DATAGEN_MIGRATION.md#6-客户端资源)。对照 FishLoader 的 `b9becab4` 和本地 NeoForge 26.4.x 的 Minecraft 26.4.1 补丁后源码。保留 R196 游戏包名和 `ItemBlock`。新 API 以基准的类型、方法、泛型、可见性和行为为准，删除对应旧入口和调用。阶段 5 不改映射、不重写游戏渲染器、不改阶段 4 的服务端数据重载。

本阶段要让一个真实 Mod 只注册一次内容，生成客户端资源，装包后在游戏里直接消费。示例使用铜矿的两种亮度状态、铜锭、火花粒子、敲击声和两种语言。切换覆盖包再撤下，逐项检查结果。**生成成功、读回成功、游戏实际生效分别记账**。某层缺少宿主能力时，保留已验证的上游实现，明确停在哪一层，继续独立项。不能为通过示例手写同名简版类、空方法或替代格式。

## 实施顺序

| 批次 | 集中改动 | 本批结束时应该能看到的结果 |
| --- | --- | --- |
| 5.0 | 复用 fish-resource，接通客户端当前包栈、来源和生命周期 | 同一覆盖包下，单文件、整栈、目录枚举和实际打开的流一致。撤包后资源消失 |
| 5.1 | 声音生成、注册表、事件合并与 R196 播放 | 用实际 `sounds.json` 播放铜声，跨包引用、追加和替换生效。逐项标记音频后端缺口 |
| 5.2 | 客户端 Codec 注册、图集来源与拼接 | `minecraft:particles` 接受 Mod 提供的别名和过滤。移除来源后别名消失 |
| 5.3 | 粒子描述、关联注册、重新绑定 | 删除示例手写描述。真实粒子实例在重载后使用新帧，保留顺序、重复和缺图位置 |
| 5.4 | 模型模板、状态分派、物品定义、收集器与实际渲染 | 通过注册对象生成四类文件。铜矿状态、异名 ItemBlock、扁平物品与部分状态覆盖可观察 |
| 5.5 | 语言生成、文本组件及两端读取 | 逐项验证类型化重载和双端翻译。完整聊天组件是独立前提，受阻时明确保留缺口 |
| 5.6 | 示例发布、端到端验证和删除旧入口 | 交付 API 差异、产物与运行结果。外部发行矩阵留到阶段 6 |

5.0 是所有运行时读取器的共同前提。声音先验证包栈，不依赖 GL。图集与粒子共享精灵加载，模型再复用图集。5.1 的字幕展示依赖 5.5，先验收事件携带的字幕键。5.2 的图像处理受阻时，仍可独立推进粒子描述和模型生成。每一批同时更新对应示例与探针，避免最后一次性更换全部输入。

## 5.0 让生成端和游戏端读取正确的资源

### 5.0 实施记录

[SimpleResourceManagerMixin](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/mixin/SimpleResourceManagerMixin.java) 在追加包和清空时失效缓存。[ClientPackResources](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/ClientPackResources.java) 逐包适配目录、借用的 ZIP、Mod 根、原版和外置文件索引。[ClientResources.of](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/ClientResources.java) 通过 `ClientPackSource` 获取本轮视图。fish-resource 在首次请求时构造 `MultiPackResourceManager`，调用方只借用它。普通 R196 ResourcePack 只提供存在性查询和打开流，缺少枚举来源时给出警告。入口要求传入带有该 Mixin 的原生管理器。

声音读取已切换到这一视图。打开 Paulscode URL 时按当前包栈重新查询，避免继续持有撤下的 ZIP。5.1 已将 sounds.json 切换为逐层读取。下面的读取表列出后续各消费者的目标。

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 使用真实 R196 管理器、目录、ZIP 和默认包，检查追加前后的缓存、优先级、整栈、目录枚举、元数据、越界条目、纯过滤包、完整重载后撤包、外置文件和 Mod 资产。[SoundChecks](../../src/main/test/probes/java/smoke/SoundChecks.java) 检查 OGG 解码和清空后旧 URL 失效。checkBuiltinBoundaries 与 LaunchTest.highwayBeforeGameWithoutLegacy 双端通过。探针使用无窗口客户端，未验证音频设备播放期间的重载。客户端优先加载 Item 的探针还暴露了注册表经 BlockState.AIR 提前构造 ItemBlock 的循环，已将 ItemCodecs 的注册表访问延迟至首次使用。

### 来源与边界

- **生成端**沿用 `DataMain`、`GatherDataEvent.Client`、`PackOutput` 和阶段 2 的 `CLIENT_RESOURCES` 管理器。使用注册完成后的同一对象和 lookup。分清实际容器 `highway_example` 与输出命名空间 `example`。保留目标 Mod 排除、原始输入和依赖包可见性。禁止读取上次生成目录。服务端生成不加载客户端模型、音频、粒子工厂或 GL。
- **游戏端**以 [SimpleResourceManagerMixin](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/mixin/SimpleResourceManagerMixin.java) 记录的本轮包列表为准。`fishloader$clientResources().listPacks()` 从低到高。原生纹理查找和存在性检查使用同一视图，具体规则见[资源加载 R7](RESOURCE_LOADING_AUDIT.md)。沿用原版、Mod 和用户选择包的实际顺序。`ResourcePackLoader.openModPacks` 有生成目标排除和 `pack.mcmeta` 筛选，不能用它重新发现客户端已启用的包。
- **复用位置**见[资源审计](RESOURCE_LOADING_AUDIT.md)。fish-resource 的 API 保留 `PackResources`、`ResourceManager`、路径和元数据接口。其游戏侧掌握 R196 的包实例、打开流、目录或 ZIP 条目及原生纹理路径。fish-resource 负责从 R196 已挂载的包构造 `MultiPackResourceManager(PackType.CLIENT_RESOURCES, ...)`。Highway 的游戏侧使用 `FileToIdConverter` 和条件 Codec 消费资源。适配只放在这两个模块的游戏侧，不让父加载器或 fish-resource 反向引用 Highway。
- **包与路径**优先让有真实根的包提供现有 `PathPackResources` 或 `FixedPathPackResources` 视图。`ModResourcePack` 保留每个根、已公开命名空间和顺序。`packRoots()` 提供包根，读取 assets 时再拼接目录。目录、ZIP、内置、外置资产分别核实可枚举来源。借用 R196 包的适配器按包读，不能把合并后的 `manager.getResource` 复制到每一层。重复包名需要在诊断中区分来源。
- **无法枚举的包**仍可按已知路径查询文件和资源栈。`DirectoryLister`、未知文件发现和任意命名的物品定义必须能列举真实条目。只有 `resourceExists` 和 `getInputStream` 时报告该包不支持枚举，不能从注册表猜文件清单。按已有规则检查越界路径、ZIP 和过滤元数据。对照单查、列举、栈、仅 filter 的包以及 PNG 与 `.mcmeta` 配对。
- **生命周期**每次重载取一份包顺序，读取期间不重新扫描 Mod。只关闭自己打开的流和自有包，不能关闭其他监听器借用的包。播放 URL、延迟纹理加载要验证重载后的有效期。若音频后端仍在读取旧流，先结束对应播放或保留该代资源至释放。沿用 [ModelAtlasMixin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/ModelAtlasMixin.java) 的单图集准备、拼接、发布和失败恢复。没有跨所有监听器的原子回滚保证。

### R0 用户资源包重载

R196 的 `SimpleReloadableResourceManager.reloadResources` 会清空入参，只放回 Default 和可选的 MITE 包。`SimpleResourceManagerMixin` 为这一步提供独立列表，保留本次调用的选择，在宿主开始清理旧资源前恢复用户选择。后续 [R3](RESOURCE_LOADING_AUDIT.md#r3-客户端选择与挂载) 已改用仓库统一展开 Mod 和内置包，删除在 Default 挂载后递归注入 Mod 的逻辑。最终顺序从低到高为 Default、Mod、MITE（如存在）、用户包。用户包按仓库顺序挂载，界面最上方优先。`ResourceLocation.exists()` 也检查已挂载目录包和 ZIP。

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 从临时 `config/fish-resourcepacks.json` 恢复目录包和 ZIP，经 `Minecraft.refreshResources()` 验证原生查询和现代视图，覆盖交换顺序、撤包回退、移除后存在性检查以及无 MITE 包的情形。探针使用无窗口客户端，未操作图形界面。

### 读取规则

第一项实现从 `SimpleResourceManagerMixin.clearResources` 与 `reloadResourcePack` 的现有记录点开始。包列表变化时使旧视图失效，监听器第一次读取时按当前包序构建视图。检查初次启动、追加单包和完整重载三条路径。先用一个底包和一个 ZIP 覆盖包证明下面的查找规则，再迁移第一个生产消费者 `ClientSounds`。这一批不替换原生资源管理器，也不让模型、语言、声音各自维护包索引。

| 资源 | 26.4 读取方式 | 覆盖包验收 |
| --- | --- | --- |
| `models/**`、`items/**`、`particles/**` | `listMatchingResources`，每个文件取最高有效来源 | 上层整个文件获选。解析失败按各加载器处理，不回读低层同名文件 |
| `blockstates/**` | `listMatchingResourceStacks`，逐文件解码、匹配状态，再逐状态覆盖 | 上层只定义 `lit=true` 时，`false` 仍来自下层 |
| `atlases/**` | 指定图集的 `getResourceStack`，依次执行所有来源 | 新增、替换、过滤和再次添加均按来源顺序 |
| `lang/**` | 语言顺序、命名空间、同文件包栈、逐键写入 | 下层其他键保留。另验 R196 的 `.lang`、MITE 和语言回退 |
| `sounds.json` | 各命名空间完整包栈，逐事件追加或替换 | 一个事件被替换不影响同文件其他事件 |
| `textures/**`、`sounds/**` | 按实际引用定位优先资源，目录扫描以有效文件为准 | 只替换 PNG 或 OGG 也要生效 |

保留 `WorkerOutput` 的路径安全、重复产物和缓存检查。删除各旧 Provider 自加的 `cache.file` 和按文件名推断注册键的 `cache.registry`。生成时由上游收集器与 Codec 做本职校验，悬空模型、缺贴图和缺声音在实际资源加载中验收。不能让打包器把 `assets/minecraft/atlases/particles.json` 重写成输出 Mod 命名空间。

## 5.1 声音

**基准**为 `common/data/SoundDefinitionsProvider`、`SoundDefinition`、`client/resources/sounds/SoundEventRegistrationSerializer`、`client/sounds/SoundManager.Preparations` 和 `WeighedSoundEvents`。生成 API 及输出示例见[第 6.4 节](DATAGEN_MIGRATION.md#64-声音定义)。

1. 同批迁移 `ExampleData`、`Datagen264Test` 和 `ClientSounds`，删除 `highway.api.SoundDefinition` 及其 Builder、运行时 Codec 和选声逻辑。用已注册的 `example:copper` 的 Holder 测 `add`。`String` 先 `Identifier.parse`，最终只以路径为事件键。空 Provider 无文件，空定义在序列化时失败。`attenuationDistance(int)` 在该基准直接赋值。保留上游 EVENT 校验的实际行为，不提前拒绝悬空引用。
2. [ClientSounds](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/sound/ClientSounds.java) 原先按 `SoundBindings.namespaces()` 读单个文件，逐命名空间分库。改为按资源管理器发现命名空间，先列出 OGG，再构建一个以完整事件 ID 为键的表。删除只服务于发现的 `SoundBindings.enable` 调用与集合。`BuiltInRegistries.SOUND_EVENT` 仍负责游戏事件身份。保留原生无命名空间音效的 SoundPool 路径。
3. 每层按上游简写和对象形式解析。首次声明或 `replace=true` 创建新 `WeighedSoundEvents` 并确定字幕。普通追加仅加候选，不能覆盖已有字幕。无效定义文件按来源报告，缺文件跳过该候选。事件引用延迟查询最终表，允许跨命名空间和向前引用，缺事件权重为零。
4. 引用参与抽取时用**目标事件总权重**。抽中后音量、音调逐层相乘，`stream` 取逻辑或，`preload` 和衰减距离沿用被选中的文件，返回的声音权重取引用项权重。字幕取发起播放的事件。无字幕的 `tap` 引用有字幕的 `copper` 仍无字幕，现有 `SoundChecks` 的继承断言要改。用固定候选边界验证分支，避免随机抽样推断权重。
5. 上游递归查询权重和预加载，未见环检测。R196 在运行时对递归回边给出引用链诊断并跳过该边，作为明确的宿主防护差异。不能在 Provider 拒绝整个包，也不能让坏分支影响其他事件。
6. `SoundEventMixin` 现有接点是选取条目、`setPitch` 和 `setVolume`。继续验证 OGG URL 可重开且实际解码，检查各播放入口。分别核实 Paulscode 的流式源、预加载时机和距离参数。`SoundEvent.getRange` 与文件的 `attenuation_distance` 分开。只有真实接点可用才接入。`SoundEventRegistration.getSubtitle()` 返回聊天 Component，若 5.5 阻塞，内部可保留原始字幕键，不能发布返回 String 的同名替代方法，也不能宣称字幕已显示。

### 5.1 实施记录

[SoundDefinitionsProvider](src/main/java/net/neoforged/neoforge/common/data/SoundDefinitionsProvider.java) 和 [SoundDefinition](src/main/java/net/neoforged/neoforge/common/data/SoundDefinition.java) 取自补丁后 26.4 源码，去掉本地不可用的 Nullable 注解。示例直接取得已注册的铜声 Holder。旧 Highway 类型和 SoundBindings 已删除。生成期不要求 OGG 存在。

[ClientSounds](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/sound/ClientSounds.java) 合并所有层后解析引用并一次发布。按有效文件列表查找，无法枚举的原生包允许按路径查询。缺文件或事件跳过该候选，循环只跳过回边并报告引用链。OGG 完整性由播放解码器负责。[SoundEventMixin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/SoundEventMixin.java) 在 R196 异步创建 SoundSystem 之前发布新表，在系统赋值时提交去重后的文件预加载。按文件或事件的 stream 选择流式源。音量先乘引用链倍率，再由原生入口计算距离和音量上限。位置音效和实体音效应用文件衰减距离，FX 及长距离音效保留宿主原有的无衰减源与专用音量逻辑。

**与 26.4 的差异**。R196 缺少客户端 SoundEngine，未移植 Weighted.preloadIfRequired(SoundEngine)，预加载直接使用宿主后端。缺少聊天 Component，SoundEventRegistration 暂存字幕键，WeighedSoundEvents 只负责加权选取，字幕键跟随最外层事件，未提供 getSubtitle() 或 HUD 显示。5.5 已接通字幕键的纯文本翻译。没有引入模拟的 SoundEngine 或 Component。

**验收**。Datagen264Test 覆盖短写、默认字段省略、跨命名空间路径冲突、空定义、空 Provider 和悬空事件的生成行为。SoundChecks 用生成包、覆盖包和确定性随机源验证追加、替换、前向引用、跨命名空间、循环及缺失分支、字幕归属和真实 OGG 解码。调用实际经过 Mixin 的 SoundManager.playSound，使用记录参数的 Paulscode 后端验证流式源、预加载、音量、音调与衰减距离。未连接真实音频设备，未运行独立 26.4 客户端作双端音频对照。

## 5.2 图集与客户端注册表

### 已接通的路径

1. [客户端注册表](src/main/java/net/minecraft/client/core/registries/BuiltInClientRegistries.java) 通过 `SpriteSources.bootstrap` 依次登记 `single`、`directory`、`filter`、`unstitch`、`paletted_permutations`。客户端 datagen 与游戏共用 `minecraft:sprite_source_type`、Mod 注册事件和冻结流程。示例在两端用 `example:custom` 验证同一 MapCodec 的名称分派。
2. [SpriteSourceProvider](src/main/java/net/neoforged/neoforge/client/data/SpriteSourceProvider.java) 的 `atlas(id)` 首次调用时把来源列表交给 `unconditional`，随后追加。写端使用 `ConditionalOps.createConditionalCodecWithConditions(SpriteSources.CODEC)`，读端使用 `SpriteSources.FILE_CODEC`。示例连续添加条件为假、为真的两个别名，生成 `assets/minecraft/atlases/particles.json`。只有后一个生效。
3. [SpriteSourceList](src/main/java/net/minecraft/client/renderer/texture/atlas/SpriteSourceList.java) 先运行 R196 缺少的基础目录来源，粒子使用 `DirectoryLister("particle", "")`，方块与物品各保留 `block/`、`item/` 前缀。接着按 fish-resource 包栈顺序追加文件。单包解码失败记录包名，替换或过滤时调用旧加载器的 `discard`。裁剪和调色通过 `LazyLoadedImage` 共享并释放原图。
4. [AtlasSprites](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/model/AtlasSprites.java) 把 `SpriteContents` 的像素和校验后的动画序列交给 R196。按原图行列切帧，保留帧时长，把播放首帧对应到宿主首次上传的槽位 0。保留原生已登记的图标。粒子借用方块图集，物理名称中的 `__fish_particle/` 只在此处转换。模型和粒子按拼接结果查找，不再凭引用登记 PNG。[ModelAtlasMixin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/ModelAtlasMixin.java) 在 `Stitcher.doStitch` 前加入这些精灵，沿用原有单图集发布和失败恢复。

### 验收与边界

[ClientPackChecks](../../src/main/test/probes/java/smoke/ClientPackChecks.java) 从示例 Mod 读取生成结果，核对 `example:copper_spark` 与 `example:spark_alias` 的像素。覆盖包只过滤别名，撤包后别名恢复。探针还检查第三方来源、单字符命名空间、方块和物品目录、原生名称保留、水平动画图与别名的元数据、裁剪、带透明度的调色，以及 R196 `Stitcher` 的实际排布。无窗口探针未验证 GL 上传、屏幕显示和 GPU 失败恢复。

- R196 没有 STB 和 RenderPearl。保留 26.4 的来源、元数据、动画校验、颜色和透明度计算。CPU 端 `NativeImage` 使用 ImageIO 解码和 JDK 共享 Arena 存储 RGBA，按图像生命周期关闭。未移植 GPU 接口、现代 mipmap 生成和动画插值。未提供其他原版图集、特殊方块来源、盔甲纹饰调色表等整套原版资产。
- **物品模型类型表阻塞**。26.4 的 `ITEM_MODEL_TYPE` 存储 `MapCodec<? extends ItemModel.Unbaked>`。其 `bake` 依赖 `ModelBaker`、`SpriteGetter`、`EntityModelSet` 和现代 `ItemModel.BakingContext`。当前 `ItemPlan` 无法实现该契约。本批没有建空表或用旧模型解析器替代。烘焙接口的限制见 5.4.4。

## 5.3 粒子

### 已接通的路径

- [ParticleDescriptionProvider](src/main/java/net/neoforged/neoforge/client/data/ParticleDescriptionProvider.java) 的三个 `spriteSet` 重载都以已注册的 `ParticleType<?>` 为首参。按 26.4 保留顺序、重复帧、反向编号和异常类型，不校验 PNG。[ExampleData](../../src/main/test/datagen/java/example/ExampleData.java) 使用本次注册的 `example:copper_spark`，生成 `assets/example/particles/copper_spark.json`，依次引用原精灵和 5.2 的别名 `example:spark_alias`。已删除手写文件。
- [DependentDeferredRegister](src/main/java/net/neoforged/neoforge/client/registries/DependentDeferredRegister.java) 通过关联 Holder 解析路径和命名空间。`registerProvider` 接受普通工厂，`registerSpriteRegistration` 调用 `ParticleResources.instantiateSpriteParticleRegistration`。按 `PARTICLE_PROVIDER` 的 ResourceKey 保存可变帧集，按已注册粒子类型对象查工厂。已移除 `ParticleSprites.bind` 及旧注册重载。
- [ParticleResources](src/main/java/net/minecraft/client/particle/ParticleResources.java) 使用 `FileToIdConverter.json("particles")` 扫描当前包栈，只解析已登记精灵工厂的描述。拼接成功后按逻辑精灵 ID 重新绑定同一个 `SpriteSet`。缺图时保留该位置，缺少 `textures` 或数组为空时绑定一张缺失精灵。R196 在移除整份描述时清空旧帧，避免继续引用已释放的 GL 纹理。这一点与上游只处理扫描到的文件不同。
- `SpriteSet` 使用宿主包名的 `TextureAtlasSprite`，支持 `first()`、`size()`、`get(RandomSource)` 和 `get(index, max)`。后者按 `index * (size - 1) / max` 取帧。调用者负责有效范围和非零分母。`ParticleProvider.createParticle` 使用独立的 `RandomSource`。宿主仍使用 `World` 和 `EntityFX`。

### 验收与边界

[ParticleChecks](../../src/main/test/probes/java/smoke/ParticleChecks.java) 从装包后的生成文件加载帧集，通过注册工厂创建示例 `Spark`。验证两帧序列的 9/10 和 10/10 取值、随机选取、反向生成和 257 帧、重复帧、缺图占位、无关描述跳过、覆盖包撤销、整份描述移除和帧集恢复。重载后对同一个 `EntityFX` 调用 `onUpdate` 并核对其实际图标。

本批对照本地 26.4 源码。R196 的资源监听器缺少 `SharedState`、`PreparationBarrier` 和 `AtlasManager.PENDING_STITCH`，因此由 `ModelAtlasMixin` 同步准备、拼接后绑定、失败时恢复。未移植现代粒子引擎、`SingleQuadParticle`、原版粒子全集和 GPU 绘制。无窗口验证不覆盖屏幕画面。

## 5.4 模型与方块状态

### 5.4.1 状态和材质实施记录

- [StateDefinition](src/main/java/net/minecraft/world/level/block/state/StateDefinition.java) 的 `getProperty` 返回已声明的属性对象。`getPossibleStates` 首次调用时按完整索引生成不可变列表，同一定义再次遍历时复用列表和元素。这样 variants 与 multipart 可以按对象身份匹配，世界状态仍按 metadata 和 extension 计算完整索引。未改变 `BlockState.fromIndex` 的全局构造行为。客户端仍在枚举前检查 65536 个模型状态的上限。
- [模型模板](src/main/java/net/minecraft/client/data/models/model) 已迁移 `ModelInstance`、`ModelTemplate`、`ModelTemplates`、`ModelLocationUtils`、`TextureSlot`、`TextureMapping` 和 `TexturedModel`。方块与物品共用每轮新建的 `SimpleModelCollector`，按模型 ID 拒绝重复，保存时才求值。删除了旧嵌套模板及直接拼接模型纹理 JSON 的方法。示例用注册的方块和物品生成铜矿、亮起的铜矿及铜锭，状态选择器从实际的 `lit` 属性取值。
- [Material.CODEC](src/main/java/net/minecraft/client/resources/model/sprite/Material.java) 支持普通字符串及含 `sprite`、`force_translucent` 的对象。[ModelResolver](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/model/ModelResolver.java) 沿父模型和槽引用解析材质。内置几何、元素、OBJ 与平面物品在映射到图集前保留每个槽位的渲染层。两个槽位引用同一张贴图时可以只有一个走半透明渲染。
- [Datagen264Test](src/test/java/net/minecraft/data/Datagen264Test.java) 验证父槽、强制槽、材质编解码、共享收集器和重复模型。[ModelChecks](../../src/main/test/probes/java/smoke/ModelChecks.java) 验证铜矿的四个组合、实例复用、旋转后的半透明面和正常面。无窗口检查到了渲染几何，未验证屏幕混合效果。

**本批范围**。缺少 `BedPart` 或对应现代方块常量的 `bed`、`snifferEgg`、`driedGhast`、`candleCake`、`cauldron`、`sculkShrieker` 未迁移。已接入 `IModelProviderExtension` 和 `ITexturedModelExtension`。`ModelTemplate.extend()` 依赖 `ExtendedModelTemplateBuilder`、`UnbakedModel`、`ItemDisplayContext` 和现代元素构建器，未引入该扩展。

**后续依赖**。`Variant` 实现 `BlockStateModelPart.Unbaked`，需要 `ModelBaker` 和 `SimpleModelWrapper`。`BlockStateModel.Unbaked.CODEC` 还依赖 `BlockStateModelHooks`、自定义模型类型及加权模型。`ClientItem.CODEC` 依赖 5.2 记录的物品烘焙接口。目前 `blockstates/` 与 `items/` 仍由原有实现输出，两类强类型收集器尚未完成，加载端进度见 5.4.3。不能以普通模型生成成功推断这两条路径已对齐。

### 5.4.2 按上游生成和校验

**已接入**。[ModelProvider](src/main/java/net/minecraft/client/data/models/ModelProvider.java) 的 getKnownBlocks 和 getKnownItems 默认按 modId 过滤内置注册表，每次返回新 Stream。写入前先检查方块状态，再为无显式定义的 ItemBlock 从 getBlock() 取得模型位置，按物品键补全文件，最后检查物品。方块生成方法不再接收 inventory 参数，也不再隐式输出同名物品。铜矿示例限定为真实注册的铜矿、方块物品和铜锭，用 PropertyValueList 生成有序状态键。

**验证**。[ExampleData](../../src/main/test/datagen/java/example/ExampleData.java) 在客户端生成探针里分别遗漏方块和物品，确认校验失败前没有写出文件。另用仅含 separate_form 的范围验证只生成 items/separate_form.json，模型指向 example:block/separate_source。模板单测不启动游戏注册表，显式声明空的已知对象集合。

**剩余差异**。当前覆盖检查针对旧输出路径。物品复制、独立 ID 生成与注册物品分表校验依赖 ItemModelOutput 和 ClientItem。PropertyDispatch.initial 需要 MultiVariant，modify 需要 VariantMutator，modifyUnbaked 需要 UnbakedMutator。这些接口依赖尚未接入的模型契约，未提供简化重载。

**完整目标**

`ModelProvider.run` 每次新建三个收集器。`registerModels` 接收共享输出的 `BlockModelGenerators`、`ItemModelGenerators`。默认实现依次调用两者的 `run()`。原版生成清单依赖大量现代 Blocks 和 Items，单列原版默认生成缺口，禁止用循环生成全部立方体或空 `run()` 代替。优先完成 Mod 覆写 `registerModels` 的真实路径。

| 收集器 | 注册与检查 | 保存 |
| --- | --- | --- |
| `BlockStateGeneratorCollector` | 按 Block 拒绝重复。先检查 `getKnownBlocks()` 是否全部覆盖 | `BlockModelDefinitionGenerator.create()` 到 `BlockStateModelDispatcher.CODEC`，按 Block Holder 键写 `blockstates/` |
| `SimpleModelCollector` | 按模型 ID 拒绝重复，延迟求值 `ModelInstance` | `Supplier.get` 写 `models/`，允许多个模型服务同一个对象 |
| `ItemInfoCollector` | 物品与独立 ID 分表。处理 ItemBlock、复制、缺失定义 | `ClientItem.CODEC` 分别写两类 `items/`，独立文件不要求存在同名 Item |

`getKnownItems()` 每次返回新 Stream。先跳过已声明复制的接收方，再为无显式定义的 `ItemBlock` 从 `getBlock()` 得到模型位置，按物品自己的键输出。随后处理 `copy(donor, acceptor)`，缺 donor 或重复注册报错，最后检查已知物品。独立 ID 不替代物品定义。没有物品形态的方块不触发补全。同名独立输出和物品输出落在相同路径时，另记录 Fish 的重复路径保护。覆盖范围和 Provider 名称唯一性分别核对。

**铜矿目标调用**位于 `registerModels` 中。`ore`、`ingot` 和 `lit` 来自真实注册对象及其状态定义，下面展示 26.4 的调用关系。

```java
var normal = ModelTemplates.CUBE_ALL.create(ore, TextureMapping.cube(ore), blocks.modelOutput);
var active = ModelTemplates.CUBE_ALL.createWithSuffix(ore, "_active",
        TextureMapping.cube(TextureMapping.getBlockTexture(ore, "_active")), blocks.modelOutput);
blocks.blockStateOutput.accept(MultiVariantGenerator.dispatch(ore).with(
        BlockModelGenerators.createBooleanModelDispatch(lit,
                BlockModelGenerators.plainVariant(active), BlockModelGenerators.plainVariant(normal))));
items.generateFlatItem(ingot, ModelTemplates.FLAT_ITEM);
```

用真实 Holder 覆写示例的 `getKnownBlocks`、`getKnownItems`，限定本 Provider 负责的铜矿、方块物品和铜锭。另设小型完整命名空间用例验证默认遍历和漏项失败。示例不能把 [ExampleContent](../../src/main/test/datagen/java/example/ExampleContent.java) 为共享名称保留的注册声明再次挂到总线。已删除 `blocks.cube`、`ModelProvider.ModelTemplate` 和单参数 `generateFlatItem`。5.6 已删除 `Weighted` 和 `Part`。铜矿仍使用 `variants` 和 `Variant`。

### 5.4.3 真实加载与渲染边界

**已接入的加载路径**

- [ClientModels](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/model/ClientModels.java) 通过 fish-resource 枚举方块状态的资源栈和最高优先级的物品定义。文件夹、ZIP、模组和默认包可以参与发现。仅支持按路径打开的自定义包不能枚举新定义。忽略未注册的方块。每包先匹配 variants，再用 multipart 补齐其余状态，最后按状态覆盖下层。格式错误的层独立跳过。
- [VariantSelector 和 multipart 条件](src/main/java/net/minecraft/client/renderer/block/dispatch) 对真实属性取值。R196 没有通用的 StateHolder，谓词直接接收 BlockState。生成端的 ConditionBuilder 和运行时共用 Condition.CODEC。支持嵌套 AND、OR、单项否定和多值条件。无效 variant 选择器不会阻断同文件的其他选择器。
- 物品定义按资源 ID 查找，允许 ITEM_MODEL 引用没有对应注册物品的文件。ItemBlock 用实际关联方块绑定背包模型。仍受宿主方块和物品图集分离的限制。已删除普通模型手动开关、RegisterBlockModelsEvent 旧广播和调用。ModelBindings 仅保留弓帧。26.4 同名事件用于 BuiltInBlockModels.Builder，R196 缺少这套特殊模型注册能力。
- Datagen264Test 覆盖条件编解码、排序去重与重复属性。ModelChecks 使用生成资源和文件夹覆盖包检查部分状态覆盖、混合分派、无效选择器、重复键、独立物品模型和卸载。无窗口探针使用模拟图标，未验证显卡绘制。

**尚未接入的接口**

ModelBaker 直接引用 ResolvedModel、MaterialBaker 和 BakedQuad.MaterialInfo。现有 ModelResolver 和 ItemPlan 仍负责宿主几何，无法承担完整的 26.4 烘焙契约。

- **注册表依赖**逐项对照 `BlockStateModelHooks`。整个定义通过 `neoforge:definition_type` 和 `NeoForgeClientRegistries.BLOCK_STATE_MODEL_DISPATCHER_TYPE` 分派，单个模型依赖 `BLOCK_STATE_MODEL_TYPE`。未指定自定义类型时走基准原版 Codec。当前 `UNBAKED_MODEL_LOADER` 存的是 `ModelEvent.Loader`，上游存的是 `UnbakedModelLoader<?>`，三张表不能互用。接入哪条分派就验证对应第三方注册、序列化和加载。若只支持原版分派，明确标出扩展缺口，不用原版 Codec 冒充完整分派。
- **状态分派**按 `PropertyDispatch`、`MultiVariant`、`MultiVariantGenerator`、`MultiPartGenerator`、`renderer.block.dispatch.Variant` 与 `VariantMutator` 迁移。覆盖权重、旋转、UV 锁定、组合条件、重复属性和不完整分派。`BlockStateModelDispatcher` 允许 variants 和 multipart 同时存在，先匹配 variants，multipart 补剩余状态。不同包的分派各自实例化，再按状态合并。用柱、台阶、楼梯和交叉模型保留旧测试覆盖，改为上游实际签名和真实状态，不保留旧快捷方法。
- **物品定义**按 `ItemModelOutput`、`ItemModelOutputExtension`、`ItemModelUtils`、`ClientItem.Properties`、`ItemModels.CODEC` 迁移。先核实 `CuboidItemModelWrapper.Unbaked` 依赖的变换和着色，以及 `ItemModel.Unbaked` 的模型解析与烘焙接口。逐项核对 `model`、`empty`、`composite`、`condition`、`select`、`range_dispatch` 和属性表。`special`、`bundle/selected_item` 与缺失的现代渲染上下文单列。禁止把不支持的分支退化为首个模型。
- **停止条件**若 `BlockStateModelDispatcher.CODEC`、`ClientItem.CODEC` 或模板扩展需要完整现代模型烘焙、特殊渲染或整套图形库，按依赖分别列为阻塞。可先交付互相独立的真实类型和可验证链路。禁止用手写 JSON 输出器继续冒充这些 Codec，也不为 datagen 启动现代渲染引擎。

### 5.4.4 烘焙依赖审计与纹理槽

**纹理槽已接入**。[TextureSlots](src/main/java/net/minecraft/client/resources/model/sprite/TextureSlots.java) 和 ModelDebugName 直接用于宿主加载。按 26.4 的 ResolvedModel.findTopTextureSlots 顺序，从当前模型到父模型逐层 addLast，最后一起解析。子层的值可以覆盖父层引用，子层的引用也可以覆盖父层值。未解析的槽会列出所属模型及引用关系。R196 的必需面仍缺纹理时按原有模型错误路径处理。第三方 ModelEvent.Loader 仍接收未解析的纹理 JSON。

[ModelResolver](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/model/ModelResolver.java) 先查当前资源包，只有文件不存在才使用宿主已有的原版父模型几何。模型文件和已解析的纹理表在本轮图集准备期间复用。模板、元素和 OBJ 读取同一套槽。物品支持 minecraft:builtin/generated，按 ItemModelGenerator.LAYERS 连续读取 layer0 至 layer4，遇到缺层停止。ModelChecks 使用覆盖包替换 minecraft:block/orientable，验证跨层多级引用、半透明面与旋转，另覆盖 minecraft:item/generated 检查缺层。

| 26.4 调用位置 | 继续迁移所需能力 | R196 边界 |
| --- | --- | --- |
| Variant.bake → SimpleModelWrapper.bake | ResolvedModel、UnbakedGeometry、ModelState、QuadCollection，检查所有面的图集 | 现有 Geometry 按宿主状态和 ModelData 提供面，缺少现代几何烘焙和材质标志 |
| ModelBaker.materials → MaterialBaker | 方块和物品两份 SpriteLoader.Preparations、缺失精灵、精灵所属图集 | 两张 TextureMap 分别拼接，无法提供同一批次的两份准备结果 |
| ModelBaker.Interner → BakedQuad.MaterialInfo | 现代 TextureAtlasSprite、透明度与渲染层、法线和颜色 | Icon 与现有 RenderMaterial 无法满足上述接口 |
| ItemModel.Unbaked.bake → ItemModel.BakingContext | EntityModelSet、SpriteGetter、PlayerSkinRenderCache、缺失模型与待加载动画 | ItemPlan 只能选择宿主可绘制的图标及几何 |

**停止范围**。不为 datagen 重写图集拼接与绘制系统。保留已在使用的 R196 几何与物品路径。完整 BlockStateModelDispatcher、ClientItem、两套强类型收集器及特殊模型注册继续列为阻塞。5.5 的语言生成可以单独推进。

## 5.5 语言与字幕

### 5.5.1 纯文本生成和客户端加载实施记录

- [LanguageProvider](src/main/java/net/neoforged/neoforge/common/data/LanguageProvider.java) 使用公开构造器 `LanguageProvider(PackOutput, String)`，从输出取得 Mod ID，保留 locale 大小写。Fish 仍校验路径段。示例显式传入 `en_us` 和 `zh_cn`。空表不写文件，重复键抛 `IllegalStateException`。与 26.4 一样，实例保留已经添加的翻译，另起一轮生成应新建 Provider。
- 现有 datagen 编译视图已包含增强后的游戏类。已接入 Block、Item、EntityType、TagKey 及 Supplier 重载，使用对象的 getDescriptionId 或 [Tags.getTagTranslationKey](src/api/java/net/neoforged/neoforge/common/Tags.java)。addBiome 使用 ResourceKey<Biome>，addKey 直接调用标识符的 toLanguageKey。配置翻译从 getSpec() 读取键与注释，未指定翻译键时跳过。删除三参构造、add(Object, String)、addSubtitle 和按 Identifier 猜键的入口。
- [LanguageLoader](../fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/language/LanguageLoader.java) 保留语言顺序、逐包覆盖、旧 .lang、MITE 和 languageReload 入口。JSON 文本沿用 26.4 的数字格式转换，保留参数序号和 %% 。对非原版 JSON 拒绝 menu.custom_options、menu.custom_screen_info 前缀。通过 KnownPack.isVanilla 判断原版来源。客户端和独立服务器使用 LanguageFile.appendFrom 读取过滤后的 JSON 栈，详见[资源加载 R5](RESOURCE_LOADING_AUDIT.md)。旧 .lang 文件保持原行为。
- [ContentProviderTest](src/test/java/net/minecraft/data/ContentProviderTest.java) 检查实际文件名、空表、重复键和路径越界。[Datagen264Test](src/test/java/net/minecraft/data/Datagen264Test.java) 检查多级自定义标签、注册键及配置翻译。[HighwayProbe](../../src/main/test/probes/java/smoke/HighwayProbe.java) 从生成包读取中文方块、物品、实体和字幕，覆盖英文回退、数字参数、菜单保护、重载和旧名称回退。[SoundChecks](../../src/main/test/probes/java/smoke/SoundChecks.java) 使用实际选出的音效字幕键查两种语言的字符串表。

**当前缺口**。生成端只编码字符串。客户端遇到结构化翻译仍会拒绝该文件。没有引入 Component 替身或字幕 HUD。R196 的 Potion.getName() 缺少 MobEffect.getDescriptionId() 契约，Fluid 缺少 getExtendedProperties().getDescriptionId()，宿主也没有对应的 Level、GameRule<?> 和 GameRuleCategory 翻译接口。这些重载暂缺。

### 5.5.2 独立服务端英文翻译

- [HighwayResourceManager](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/HighwayResourceManager.java) 在独立服务端首次发现与完整重载时，从已选 Mod 包、事件包、存档目录包和 ZIP 包索引 `assets/<namespace>/lang/en_us.json` 及包元数据。使用 SERVER_DATA 仓库的启用顺序，只有 assets 的 Mod 也作为 mod_data 子包参与。不会扫描其他语言或将资源混入 data 索引。语言文件上限 8 MiB，元数据 1 MiB，二者合计上限 128 MiB。
- [ServerLanguages](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/ServerLanguages.java) 按 26.4 LanguageHook 的方式，用原包列表建立 CLIENT_RESOURCES 视图，经 MultiPackResourceManager 应用过滤规则，逐命名空间从低到高读取，不关闭借用的包。两端共用 fish-resource 的 [LanguageFile](../fish-resource/src/api/java/org/moddedmite/fishloader/builtin/resource/api/LanguageFile.java)，跳过无法解码的文件。模块检查仅为该读取类放行 Gson 的 JsonElement 和 JsonObject，公开签名使用 JDK 和 fish-resource 共享的资源类型。
- [HighwayResourceReload](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/HighwayResourceReload.java) 在准备阶段得到不可变翻译表，成功提交后才写入 StringTranslate，StatCollector 直接消费。数据映射单独重载时沿用现有表。物理客户端的集成服务器不改写用户语言。
- **与 26.4 的差异**。宿主以原生 MITE.lang 和 en_US.lang 为底表。26.4 通过 putAll 叠加，旧键可能残留。这里在原生实例锁下先恢复本模块上一轮覆盖的键，再应用本轮翻译，退出存档恢复启动快照。服务端只接入字符串，未移植组件表和 FML I18nManager。
- [HighwayProbe](../../src/main/test/probes/java/smoke/HighwayProbe.java) 验证原生格式化、仅加载英文、目录与 ZIP 覆盖、过滤和停用资源包、失败回滚、删除旧键及关档恢复，并检查服务端没有加载客户端语言类。

### 5.5.3 完整 Component 的前提和接入位置

当前 `highway.game.serialization.ComponentSerialization` 读写物品组件补丁 NBT，与 `net.minecraft.network.chat.ComponentSerialization.CODEC` 无关。R196 的 `ChatMessageComponent` 也无法直接承担 26.4 的内容、样式、兄弟节点与交互事件。按[资源审计](RESOURCE_LOADING_AUDIT.md)的依赖结论，完整聊天组件目前是**已知阻塞**。若需要迁移 Dialog、现代档案、字体和整套交互组件，留给独立任务。本阶段不做同名简化组件、不公开原始 JSON 代用品、不把组件压扁后算作完整支持。

真正的组件可用后，按以下顺序接通。

1. `LanguageProvider` 使用 `TreeMap<String, Component>` 和 `Codec.unboundedMap(Codec.STRING, ComponentSerialization.CODEC)`。`add(String, String)` 委托 `Component.literal`，普通文本仍可简写。`addTranslatableComponent` 只提取 `TranslatableContents` 的键，其他内容抛 `IllegalArgumentException`。
2. `Language.loadFromJson` 处理对象或数组时依次提交 `component.getString()` 和完整组件。普通值只走字符串消费者并处理不支持的数字格式。`TranslatableContents.decompose` 优先检查当前语言的组件，再走字符串模板。用嵌套翻译、带样式的兄弟节点、`%1$s`、`%2$d` 和 `%%` 分别验证。
3. 客户端在 Highway 游戏侧接入 `ClientLanguage`。由 fish-resource 在当前加载位置交出 JSON 流和来源，使用内部回调或既有游戏侧接点，避免模块反向依赖。一次加载只解码一次，字符串表和组件表使用同一轮来源。`en_us` 先于用户语言。检查受保护的 `menu.custom_options` 和 `menu.custom_screen_info` 前缀、原版来源身份及旧 `.lang` 优先级。
4. 区分同轮覆盖和重新加载。基准中低层对象被高层字符串覆盖时，字符串消费者不会清除旧组件，组件查询仍可能返回低层对象。为此单列对照，不自行补删除逻辑。重新加载时客户端从新表开始。服务端 `LanguageHook` 重新创建 Mod 表后合入默认表，另测移除旧键，记录与客户端的差异。
5. 服务端在现有英文资源视图上接入完整组件表，再接回 `SoundEventRegistration.getSubtitle()`。当前已验证音效键对应的双语字符串，未实现字幕 HUD。

## 5.6 示例、打包和收尾

### 资源从哪里来

| 来源 | 处理 |
| --- | --- |
| [ExampleData.gatherData(Client)](../../src/main/test/datagen/java/example/ExampleData.java) | 注册五类 Provider，读取冻结的真实对象。`SpriteSourceProvider` 使用带 lookup 的工厂。保留对原始输入与依赖包的检查 |
| [示例手写资产](../../src/main/test/mods/highway/assets/example) | 继续提供原始 PNG、OGG 和 R196 `.lang`。已删除 `particles/copper_spark.json` 手写文件。相同输出路径只有一个来源 |
| [Gradle 测试装包](../../gradle/dev/tests.gradle) | 在 `generateWorldgenFixture` 的已有消费规则加入 `assets/example/particles/**/*.json` 和目标 `assets/minecraft/atlases/particles.json`。区分夹具 Mod 与 Loader 发行包，不放宽 `DistributionProbe` 对 Loader 内原版资产的限制 |
| [LaunchTest](../../src/main/test/launch/java/org/moddedmite/fishloader/LaunchTest.java) | 检查生成文件确实进入示例 JAR，注册专用 JAR 继续不带预生成资源。加载端真正挂载生成包和一个可撤销的覆盖包 |
| [ModelChecks](../../src/main/test/probes/java/smoke/ModelChecks.java)、[SoundChecks](../../src/main/test/probes/java/smoke/SoundChecks.java)、[HighwayProbe](../../src/main/test/probes/java/smoke/HighwayProbe.java) | 主用例消费装包后的资源。手工 JSON 只用于有意构造的覆盖或错误。替身 Icon 和 OGG 解码可验证局部行为，不能证明 GL 上传和设备播放 |

### 5.6 验收结果

| 批次 | 已接通 | R196 限制与验证边界 |
| --- | --- | --- |
| 5.0 | 启用的 Mod、目录和 ZIP 包栈，过滤与覆盖 | 无法枚举的自定义包只支持按路径读取 |
| 5.1 | 声音定义、事件合并、加权选声、OGG 解码及 Paulscode 衰减、流式播放和预加载调用 | 保留字幕键，缺少字幕 HUD，未验证设备播放 |
| 5.2 | 五种图集来源、条件生成、CPU 解码及 R196 拼接 | 未接入现代 GPU mipmap、插值和 `ITEM_MODEL_TYPE` |
| 5.3 | 粒子描述、关联注册、活跃 `EntityFX` 帧集重绑 | 使用宿主粒子系统，无现代 `ParticleEngine` |
| 5.4 | 模板、材质、纹理槽继承、模型发现、逐状态覆盖校验、`ItemBlock` 补全 | 仍由 `ModelResolver` 和 `ItemPlan` 消费。缺少完整 `ModelBaker`、`BlockStateModelDispatcher`、`ClientItem` 和 `ItemModelOutput` |
| 5.5 | 纯文本生成、客户端翻译和独立服务端已启用数据 Mod 的 `en_us` 重载 | 未接入结构化组件及依赖宿主缺失类型的翻译重载 |

**调用点清理**。删除 `ItemModelGenerators` 的手写 JSON 节点构造器，将 `ModelProvider.item` 收为私有。删除 `weightedVariants`、`multipart`、`Weighted`、`Part` 和仅用于测试的模型快捷方法。柱体、交叉面、朝向、台阶和楼梯测试直接使用 `ModelTemplates` 和 `TextureMapping`。补入基准的 `condition`、`and`、`or` 并验证组合条件编解码。铜矿仍用 `variants` 和 `Variant` 写出两态，复杂模型继续由资源 JSON 提供。保留基准已有的 `createWithOverride`、`copyForced` 等公开方法，以及宿主仍调用的资源适配。

**生成和装包**。`runData` 和 `checkGeneratedResources` 使用独立输出目录 `build/datagen-56-verification`，得到 11 份客户端 JSON 和 63 份数据 JSON。`LaunchTest.generatedClientAssets` 遍历生成资产，逐项核对仓库构建的 `highwayMod` 和 `worldgenMod`，每个路径各出现一次且字节一致。注册专用 JAR 不含资产。外部指定的 worldgen JAR 仅检查约定路径，不要求与本地样例逐字节相同。

**验证**。`checkBuiltinBoundaries`、29 个定向单元测试和 7 个启动测试通过。覆盖旧输出清理、跨生成任务的路径冲突与回滚、包覆盖及撤下、独立服务端重载。[ParticleChecks](../../src/main/test/probes/java/smoke/ParticleChecks.java) 将替换精灵送入 1×1 图集，确认 `StitcherException` 后旧帧集和活跃粒子保持原状态。改用 2048×2048 重试后核对新别名、各帧和恢复结果。此项验证发布前失败和帧集恢复，未执行 GL 上传或设备故障恢复。外部发行矩阵留在阶段 6。

**基准快照**。本地 26.4.x 目录无 Git 元数据，下表记录收尾时源文件的 SHA-256 前 16 位。仅核对源码，未运行上游同输入差分测试。

| 文件 | SHA-256 前缀 |
| --- | --- |
| `SoundDefinitionsProvider.java` | `844c57270bc1b84f` |
| `SoundDefinition.java` | `4840afc1cd5620d8` |
| `SpriteSourceProvider.java` | `400ae51edce3f69a` |
| `ParticleDescriptionProvider.java` | `2dc7b3410aa07025` |
| `ModelProvider.java` | `d3af7581c219701d` |
| `BlockModelGenerators.java` | `e4b02fdf936691d1` |
| `ItemModelGenerators.java` | `51c5a8e3377a68a9` |
| `LanguageProvider.java` | `daf41d54c4aaa027` |
| `LanguageHook.java` | `07ff89fe02041995` |

### 参考源码

路径相对本地 `NeoForge-26.4.x`。对照实际执行体，避免按旧注释或另一快照命名。

| 根目录 | 重点文件或目录 |
| --- | --- |
| `src/main/java/net/neoforged/neoforge/` | `common/data/{LanguageProvider,SoundDefinitionsProvider,SoundDefinition,JsonCodecProvider}.java`、`common/conditions/ConditionalOps.java`、`server/LanguageHook.java` |
| `src/client/java/net/neoforged/neoforge/client/` | `registries/{DependentDeferredRegister,NeoForgeClientRegistries}.java`、`data/{ParticleDescriptionProvider,SpriteSourceProvider}.java`、`extensions/{IModelProviderExtension,ItemModelOutputExtension,SpriteSourceExtension}.java`、`event/RegisterBlockModelsEvent.java`、`model/block/BlockStateModelHooks.java` |
| `projects/neoforge/src/main/java/net/minecraft/` | `data/AtlasIds.java`、`locale/Language.java`、`network/chat/ComponentSerialization.java`、`network/chat/contents/TranslatableContents.java` |
| `projects/neoforge/src/client/java/net/minecraft/client/` | `core/registries/`、`data/AtlasProvider.java`、`data/models/`、`renderer/texture/atlas/`、`particle/{ParticleResources,ParticleDescription,SpriteSet}.java` |
| 同上 | `renderer/block/dispatch/`、`renderer/item/`、`resources/model/{BlockStateModelLoader,ClientItemInfoLoader,ModelManager}.java`、`resources/model/sprite/Material.java` |
| 同上 | `resources/language/ClientLanguage.java`、`sounds/{SoundManager,WeighedSoundEvents}.java`、`resources/sounds/` |
