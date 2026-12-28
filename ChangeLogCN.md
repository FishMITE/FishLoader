# FishLoader 更新日志

## v4.2.1

- FishHighway 自定义维度支持负 Y 和高于 Y=255 的地形，可分别设置世界高度和地形生成范围。
- 扩展高度区块支持存档读写、联机同步、光照和渲染，玩家可在原高度范围外放置和破坏方块。
- 重构世界生成 API。模组可通过数据包或自定义 `ChunkGenerator` 接入分阶段生成流程，支持三维生物群系、跨区块地物和结构。
- 新增实验性地形预生成，默认关闭。可通过 JVM 参数 `-Dfish.highway.terrainPrefetch=true` 开启，目前仅支持部分使用固定群系和内置噪声的生成配置。
- **升级注意**：已移除 4.2.0 的旧世界生成 API 和自定义维度清单格式。使用旧接口的模组需适配并重新编译。旧版自定义维度存档不兼容，请先备份并新建存档。

## v4.2.0

- 新增模组菜单和配置界面，恢复视频设置中的帧率控制。地形渲染、性能优化和光追设置拆分为渲染扩展。
- 重构 ID 分配和注册表，支持延迟注册、JSON 标签和数据组件。扩展方块状态与物品组件可随存档保存并在联机时同步。
- 新增数据包、数据生成和条件加载支持，可通过数据文件定义注册表内容、自定义配方原料，调整生物群系、战利品和 MITE 玩法规则。
- 扩展世界生成、结构和自定义维度支持。玩家所在维度缺失时，可通过启动参数将其送回主世界出生点。
- 扩展 FishHighway 的事件总线、命令、网络、菜单和客户端注册接口，新增数据附件、能力查询和资源传输 API。
- 支持自定义伤害类型、工具行为、流体、创意栏和物品提示，新增工作台与熔炉等级、分层弓模型、自定义箭矢和共用流体桶支持。
- 修复创建世界报错、拆分物品时的槽位显示和鼠标释放问题。
- 整理加载器包结构，将旧版 API 隔离到兼容模块，内置 MixinExtras 和条件 Mixin。新增 GameTest 测试支持，统一 Highway 调试参数。

## v4.1.1

新增基于 Vulkan 的光线追踪系统，提供普通光追与 RTX 极限光追两种渲染方案。
- 普通光追：无需 RTX 显卡，提供体素阴影、水面反射、全局光照、高品质和电影级五种模式，支持动态光影、水体折射、间接光照等效果。
- RTX Extreme（极限光追）：支持硬件加速实时路径追踪、动态实体光照、真实反射与折射、PBR 材质、雨天积水、体积光及高质量摄影模式，集成 DLSS 超分辨率、光线重建、NRD 降噪和实验性帧生成。
所有光追模式均可在视频设置中配置，默认关闭。普通光追随游戏提供，RTX 支持需在安装器「高级选项」中勾选安装，仅限 Windows x64 及兼容硬件。

## v4.1.0

- 原游戏内容、注册事件和配方 API 迁回默认启用的 `fish-legacy`，保留旧包名。仅使用这些 API 的模组可移除对 RIC 的依赖。
- 通过 `-Dfish.debug.disableModIds=fish-legacy` 可同时关闭旧元数据发现和旧游戏 API 的 Mixin。
- 支持vulkan并进行性能优化。
- 重绘视频设置GUI。
- 将 OpenGL 上下文管理与 SDL3 窗口管理分离。
- 开发环境统一用 `bash gradlew runClient` 启动客户端。


## v4.0.2

- 游戏内容和事件 API 已移至 RustedIronCore 1.7.0，原包名保持不变。
- 恢复旧版资源域和配置字段别名。新旧字段共享同一份配置。
- 恢复 `AbstractMod`、`SystemProperties` 和 `ModRemapper` 等历史类型。模组仍需提供元数据才能被发现。
- 添加icon

## v4.0.1

- 客户端默认使用 **LWJGL 3.4.3 和 SDL3**。直接运行 `bash gradlew runClient` 即可，旧命令 `runClientLwjgl3` 仍可用。独立服务端无需安装图形库和原生库。
- 使用第三方启动器时，请移除 LWJGL 2、JInput 及其原生库，添加同版本的 `fishloader-4.0.1-lwjgl3.jar`、运行时清单中的 LWJGL 3 模块及对应平台的原生库。旧的 `-Dfish.lwjgl3=true` 参数可以省略。直接调用 LWJGL 2 API 的模组需要适配。
- 在主包中提供 `META-INF/fishloader/runtime.json`，供开发工具和启动器读取版本、双端入口、运行库及原生库清单。
- 支持 Fish Loom 的 Yarn 开发环境。新增 `FishLoader.getRuntimeNamespace()` 和 `FishLoader.getMappingResolver()`。正式模组继续使用 MCP 名称，玩家无需安装 Yarn。
- 正式环境同时支持 `intermediary` 格式的 Access Widener 和旧版标记为 `named` 的 MCP 规则。新项目可通过 `fish.mod.json` 声明访问规则。
- 修复 Yarn 环境下 OpenGL 类定位错误的问题。
- 避免独立服务端初始化客户端静态字段。
- 解决物品攻击距离注入与 RustedIronCore 内置 Glacier 的冲突。

## v4.0.0

FishModLoader 更名为 **FishLoader**。本版适用于 **MITE 196**，客户端和服务端均需 **Java 25 或更高版本**。原有配置文件名和联机登录协议保持不变。

### 客户端与启动

- 新增可选的 **LWJGL 3 实验客户端**，可在搭载 Apple 芯片的 Mac 上原生运行，画面和截图均支持 Retina 分辨率。
- 开发环境可用 `bash gradlew runClientLwjgl3` 启动实验客户端，首次联网运行会自动准备原版客户端、MITE 材质包和原版音频。
- 优化启动流程，重复启动时复用 `.fish/` 下的缓存。加载内嵌模组时不再向 `mods/` 写入额外文件。

### 模组与资源包

- 模组可自动分配并保存方块、物品等 ID，减少冲突。配置重载失败时保留上次有效的设置。
- 自动加载模组资源和翻译，支持资源包覆盖。若资源包自定义了加载器的贴图或翻译，请将 `assets/fishmodloader/` 改为 `assets/fishloader/`。

### 修复

- 修复打开语言列表时可能发生的崩溃，以及使用中文资源包时生成工具攻击距离参考表可能失败的问题。
- 修复联机时部分方块在批量更新后显示错误的问题。模组替换或删除合成配方后，物品的配方列表也会同步更新。

<details>
<summary>当时的开发计划（未列为已发布功能）</summary>

修复 MITE 网站相关问题

</details>

## v3.4.2

### 变更

- 仅在 Intel GPU 上启用渲染修复。
- 为 `ItemStack` 添加命名空间。

### 修复

- 修复部分 JSON 语言文件无法读取的问题。
- 修复附魔重复注册的问题。
- 修复开发模式下只能获取汤煲厌食的问题。

## v3.4.1

### 变更

- 新增配置项，默认在开发环境中自动启用 MITE DEV 模式。
- 恢复内置 Guava 28.0-jre，将内置 Log4j 升级至 2.24.3。
- 重写 `SoundsRegisterEvent`，支持注册音效、唱片和音乐。

### 修复

- 恢复读取 `.minecraft/assets/virtual/legacy/lang/` 下的语言文件。
- 修复加载的 JSON 语言文件与当前所选语言不匹配的问题。

## v3.4.0

### 模组开发

- 类加载日志新增 `class_tinker` 和 `access_widener` 信息。
- 模组可通过 Class Tinkerers 向已有枚举添加成员。
- 支持自定义资源。在 `init` 中调用 `ModResourceManager.addResourcePackDomain("modid")`，并为方块和物品的图标名称添加 `modid:` 前缀。
- 支持 JSON 语言文件。
- 注册物品和方块时，可单独指定未本地化名称，也可同时省略资源位置和未本地化名称。
- 移除无用的类和注释。

### 加载器修复

- 修复用户端 MITE 版本错误和 `mixin out` 不生效的问题。

### MITE 修复（贡献者为 Debris 与黎明的曙光）

- 解除数据包读取字符串时的长度限制。
- 新增 TNT 复制修复选项，默认启用。
- 修复掉入虚空或沙子下落时可能引发的崩溃。
- 改进 NBT 安全读取，修复成就丢失导致的存档损坏。
- 修复反作弊机制导致方块变为相似方块或实体消失的问题。
- 缓解 `LongHashMap` 导致的区块加载卡顿。

## v3.3.3

### 兼容性

- 配置目录移至 `.minecraft/config/`。
- MITE 的模组 ID 改为 `minecraft`，版本号改为 `1.6.4-mite`。部分模组可能需要适配。

### 模组开发

- 修复进入服务器时未触发 `PlayerLoggedInEvent` 的问题。
- 为 `EnumExtends` 添加 `EnumOptions` 支持。
