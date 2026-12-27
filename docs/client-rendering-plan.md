# 阶段 48 · 模型、材质、实体渲染与粒子注册 API

**状态　48A–O 首版已接入 master 工作区。** 以 R196 为运行目标，参照本地 NeoForge 26.4.x。模组应当能在客户端入口声明模型、贴图和渲染器，在公共入口声明粒子类型，换资源包后继续使用同一组注册键。示例用铜矿、铜锭、投射物和储物方块串起整个流程。

## 现有基础

| 范围 | 已有能力 | 本阶段补齐 |
| --- | --- | --- |
| 客户端注册 | [阶段 41](menus-plan.md) 已有 `MENU_SCREEN` 和 [DependentDeferredRegister](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/client/registries/DependentDeferredRegister.java) | 实体、方块实体、粒子三张依赖表，分开校验 |
| 模型 | [ModelResolver](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/ModelResolver.java) 已处理父模型、纹理引用、状态选择、Y 轴旋转、`cube_all`、`orientable` 与单层 `generated` | 公开绑定、扩展加载器、独立模型、烘焙和染色回调 |
| 材质 | [ClientModels](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/ClientModels.java) 在拼图前登记、拼图后查询。[AtlasTextures](../builtins/fish-resource/src/main/java/org/moddedmite/fishloader/builtin/resource/game/AtlasTextures.java) 处理资源包顺序与新旧路径 | 公开精灵引用、重载通知、粒子纹理路径与失效清理 |
| 渲染器 | 已有公共类型到实现类的映射。可选的 `fish-legacy` 已向 R196 的两张类映射表写入渲染器 | 类型安全的工厂、模型层、附加绘制和旧注册冲突处理 |
| 粒子 | R196 的 `World.spawnParticle` 接受 `EnumParticle`，客户端通过 `EffectRenderer.addEffect` 管理 `EntityFX` | 自定义类型、工厂、帧序列、本地生成与服务端通知 |

## 48A–C · 客户端注册与生命周期

**48A　拆开公共表和客户端表。** 在 [RegistryBootstrap.finish](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 中替换当前追加一张表、移除最后一项的逻辑。公共表先派发，物理客户端再依次处理 `MENU_SCREEN`、`ENTITY_RENDERER`、`BLOCK_ENTITY_RENDERER`、`PARTICLE_PROVIDER`。预检覆盖全部有效声明。客户端表独立冻结，不进入公共 lookup、数据包或登录摘要。专服、数据生成入口均可在没有渲染类的环境中加载公共声明。

**48B　扩充依赖注册。** 对照上游 `client/registries/DependentDeferredRegister.java`，增加 `createEntityRenderers`、`createBlockEntityRenderers` 和 `createParticleProviders`。由公共 holder 取同名键，声明期不调用 `get()`。实体与方块实体使用 `registerRenderer`，粒子使用 `registerProvider` 或 `registerSpriteRegistration`。拒绝重复、跨命名空间误绑和缺少公共类型的声明。菜单继续做双向完整检查，实体允许继承父类渲染器，普通方块实体可没有特殊绘制，缺粒子工厂只影响对应效果。

**48C　划分注册与资源加载。** 沿用 [CutterClient](../tests/mods/worldgen/CutterClient.java) 的 `ClientModInitializer` 和模组总线。注册期只收集声明及工厂，禁止在此阶段读取 GL、当前世界或尚未建立的图集。R196 在 `Minecraft` 构造期间完成注册，`startGame` 首次调用 `refreshResources` 时两张图集尚未创建。以实际图集加载为准，首次启动和切包都应执行同一套资源回调。服务端 `/reload` 不触发客户端拼图。

## 48D–F · 模型注册与烘焙

**48D　公开模型入口。** 通过 `RegisterBlockModelsEvent` 绑定方块状态模型，提供 Fish 的物品模型绑定入口。保留原有 `ModelBindings.bindBlock/bindItem`，同键同声明去重。将方块世界外观、方块物品外观与普通物品分开解析，允许无物品形式的方块省略 `items/<id>.json`。旧模组只实现 `registerIcons` 仍能工作。

**48E　扩展模型解析。** 增加客户端 `UNBAKED_MODEL_LOADER` 注册表，按 `loader` 标识选择解析器。解析器声明所需材质并产出 R196 能绘制的六面或单层布局。支持 `block/cube` 逐面指定、`cube_bottom_top` 和 `item/handheld` 的单层贴图，手持姿态沿用 R196。用 `ModelEvent.RegisterStandalone` 登记没有对应物品或方块的模型，允许渲染器按键读取。保留父链环、纹理环、非法路径、状态重叠与缺失检查。解析缓存只在当前资源加载内共享。

**48F　提供烘焙回调。** 在图集完成后，将模型依赖解析为可用的 `Icon`，由 `ModelEvent.ModifyBakingResult` 允许替换当前图集内的结果。校验面数、状态数及精灵归属，发布只读结果后发 `ModelEvent.BakingCompleted`。两个事件均携带图集标识，明确与上游整次烘焙事件的差异。渲染时只做状态索引和查表。保留原版手持、背包、掉落物和方块物品槽位转换。

## 48G–I · 材质、图集与染色

**48G　注册和定位精灵。** 提供由图集键和贴图键组成的材质引用，以及 Fish 的拼图前登记接口。按需解析成当前 `Icon`，禁止把上一轮 UV 当作永久值。沿用 `fish-resource` 对单字符命名空间、同包新旧路径及 PNG 配套动画元数据的处理。将粒子纹理映射限于专门登记的键，避免误命中普通方块。

| 资源 | 资源包路径 | R196 绘制方式 |
| --- | --- | --- |
| 方块和流体 | `assets/<ns>/textures/block/<path>.png` | 方块图集，兼容 `blocks/` |
| 平面物品 | `assets/<ns>/textures/item/<path>.png` | 物品图集，兼容 `items/` |
| 实体、方块实体 | `assets/<ns>/textures/entity/<path>.png` | 由渲染器按 `ResourceLocation` 直接绑定 |
| 粒子序列 | `assets/<ns>/particles/<id>.json` → `textures/particle/<frame>.png` | 方块图集专用键，使用粒子层 1 |

**48H　重载和回退。** 扩展 [ModelAtlasMixin](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/ModelAtlasMixin.java)。每张图集按收集依赖、原生拼图、`TextureAtlasStitchedEvent`、模型替换、发布、完成通知的顺序执行。R196 重载会清空已上传表，但保留已登记表。追踪 Fish 独占的动态键，清理已移除的依赖时保护原生与旧模组共用的键。缺图或错误 JSON 仅回退对应外观，日志带资源路径和模型键。整张图集加载失败时丢弃待发布结果，异常退出也要清理临时引用。

**48I　染色与客户端扩展。** 对接 `RegisterColorHandlersEvent.BlockTintSources`，提供适合 R196 的物品分遍染色回调。世界内读取方块状态和位置，物品读取实际栈与绘制遍次，未提供颜色时保留原值。通过 `RegisterClientExtensionsEvent` 接入 [阶段 44](fluids-plan.md) 的 `IClientFluidExtensions`，原有直接注册继续有效，共用重复检测。流体静止图、流动图、颜色和雾效仍由同一扩展决定。

## 48J–L · 实体与方块实体渲染

**48J　实体渲染器。** 由 `EntityRendererProvider<T>` 创建 R196 `Render`，上下文提供类型、管理器、模型层和延迟材质查询。参照 [LivingAttributes](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/LivingAttributes.java) 合并原生、旧模组与 Highway 的 `collectBindings`，供两类渲染器定位实现类。旧类型的 `implementation()` 可能为空，无需为查类而创建实体。按实现类安装到 `RenderManager`，调用 `setRenderManager`。确保安装早于方块图集调用 `RenderManager.updateIcons`。原生查找会缓存父类结果，安装时区分直接声明与继承缓存，避免旧缓存盖过新绑定。

**48K　方块实体与兼容。** 由 `BlockEntityRendererProvider<T>` 创建 `TileEntitySpecialRenderer`，绑定 `TileEntityRenderer`，沿用原生世界切换和光照。为两张表安排确定的安装顺序，待原生和可选的 `fish-legacy` 注册完成后再检查直接冲突。同一实现类已有显式渲染器时报告冲突来源，不静默覆盖。不得依赖旧模块存在，保留原有 `EntityRendererRegistryEvent`、`TileEntityRendererRegisterEvent` 和 `fish-raytracing` 的世界绘制入口。

**48L　模型层与附加绘制。** 用 `EntityRenderersEvent.RegisterLayerDefinitions` 登记模型层键和 `ModelBase` 工厂，每个渲染器取得独立的可变模型。用 `AddLayers` 为 `RendererLivingEntity` 添加绘制回调，在主体姿态已应用的阶段读取动作与插值参数。保留装备、受伤效果、隐身和玩家皮肤逻辑，回调结束时恢复矩阵、颜色、混合与深度状态。资源重载更新材质引用，同一渲染器不重复追加层。

## 48M–O · 粒子与交付

**48M　公共类型和客户端工厂。** 增加 `Registries.PARTICLE_TYPE`、`ParticleOptions`、`ParticleType<T>` 和无参数的 `SimpleParticleType`。参数型粒子声明网络编解码器。客户端工厂创建 `EntityFX`，允许返回空值跳过生成。提供本地 `addParticle`，尊重距离、粒子设置和世界生命周期，复用原生队列、更新和数量限制。保留 R196 的 `EnumParticle`、`EnumEntityFX` 及其原有网络编号。

**48N　帧序列与联机。** `registerSpriteRegistration` 读取描述文件的非空 `textures` 列表，提供按年龄或随机选图的 `SpriteSet`。R196 的层 0 使用固定粒子图，层 1 和 2 分别绑定方块及物品图集。自定义序列选层 1，复用 `setParticleIcon`，切包后存活粒子按新帧表重新取图。普通工厂无需描述文件。服务端 `sendParticles` 通过可选的 [PLAY 消息](payload.md) 向同维度附近玩家发送类型键、参数、位置、数量、散布和速度。限制批量和参数长度，拒绝非有限数，未知键跳过整条效果。客户端主线程确认世界仍匹配后生成，单机也只走一次。

**48O　示例、数据生成与轻量验收。** 扩充 [ModelProvider](../builtins/fish-datagen/src/main/java/net/minecraft/client/data/models/ModelProvider.java) 并提供 `ParticleDescriptionProvider`。复用 [HighwayMod](../tests/mods/highway/HighwayMod.java) 的铜矿、铜锭、`new_shot` 与 `new_storage`，独立客户端入口注册工厂，投射物命中时发铜色粒子。补齐公共导出、事件和 Mixin 清单。只做以下针对性检查。

- 扩展 [ModelChecks](../tests/probes/java/smoke/ModelChecks.java)，检查状态切换、资源覆盖、缺图回退和移除旧帧。
- 跑一次双端注册与 Mixin 检查，确认专服不加载客户端类，旧注册可共存，菜单校验仍有效。
- 在客户端看一次实体、方块实体和粒子，切一次资源包，确认外观更新且图层和粒子没有翻倍。模拟图集检查和真实画面验证分别记录。

## 实施顺序与边界

按 A–C、D–F、G–I、J–L、M–O 推进。B 先建立粒子类型与工厂签名供依赖表使用，M 接通实际创建与生成。D–F 复用现有两张图集，G–I 将精灵登记与重载规则开放给其他模块。注册表和渲染适配放入 `fish-highway`，资源路径解析留在 `fish-resource`，数据生成留在 `fish-datagen`。

首版提供原生图集上的模型与材质、基于 R196 的渲染器和粒子。独立 GPU 图集、任意 JSON 网格、现代渲染管线、PBR 材质与自定义粒子绘制组另行设计。对外文档要标明 Fish 专用入口和与 NeoForge 26.4.x 不同的回调签名。

## 48A–O 实施记录

- [客户端示例](../tests/mods/highway/HighwayClient.java) 在 `onInitializeClient` 注册铜锭投射物、储物方块顶面标记和铜色粒子。[公共示例](../tests/mods/highway/HighwayMod.java) 注册 `example:copper_spark`，在投射物命中时由服务端调用 `Particles.sendParticles`。示例粒子复用铜锭 PNG，采用单帧描述。
- 额外模型加载器使用 `DeferredRegister.create(NeoForgeClientRegistries.Keys.UNBAKED_MODEL_LOADER, namespace)` 注册，返回按下、上、北、南、西、东排列的六张纹理或一张物品纹理。自定义加载器负责自己的 JSON 字段。模型文件仍走现有严格读取器，只支持对象、字符串和整数。
- `ModelEvent.RegisterStandalone.registerSprite` 登记材质，`Material.sprite()` 查询当前图集的精灵。`ModifyBakingResult` 按绑定键派发，可用 `getFaces().set(index, replacement)` 替换整行。第 0 行对应背包外观，其余行对应状态索引加一。独立模型通过 `ModelEvent.getStandalone` 查询。
- `EntityRenderersEvent.AddLayers` 在客户端设置阶段按生物类绑定回调，绘制时从回调取得当前渲染器。两个渲染管理器均在原生构造尾部安装工厂，已有同类映射时拒绝覆盖。未主动刷新第三方在管理器构造期间提前写入的继承缓存。
- `ClientParticles.addParticle` 本地生成单个效果。`fish:particles` 只向同维度 32 格内协商过通道的玩家广播，每次 1–256 个，参数最多 2048 字节。参数型粒子通过 `ParticleType.read/write` 读写，发送端与接收端需约定同一参数格式。帧序列支持 1–256 张图，存活粒子应按示例在更新时重新读取 `SpriteSet`。
- 数据生成提供 `cubeBottomTop`、`generateHandheldItem` 和 `ParticleDescriptionProvider`。接口清单见 [api.tsv](../tests/events/api.tsv)。

**验证范围**　离线 checkEventApi、双端 Mixin、eventCoexistence 四组启动顺序与 registryServerData 通过。客户端探针查询了两个实际渲染管理器和粒子工厂，模拟图集覆盖了帧切换及失效。专服先检查客户端类隔离，再执行会主动加载所有导出类的归属检查。尚未手动验证游戏内画面、实际切包、旧渲染事件同类冲突或远程粒子收发。
