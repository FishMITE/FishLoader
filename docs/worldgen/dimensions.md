# 阶段 22–27 · 自定义维度

**22–25 已接入加载、定义、存档映射、服务端世界托管和区块生成，26A–C 已接入登录同步、玩家传送及恢复，27A–C 已接入受限环境配置、双维度数据生成和发行检查。** 目标是让一个外部模组用 `runData` 生成维度定义，在 R196 单机和专服里进入、离开、保存并重新进入自己的维度。FishLoader 只交付机制。测试模组提供两个维度，发行包不带测试内容，也不改 MITE 四个内建维度的生成逻辑。

## 模组最终怎么用

仅采样、生成内存区块的模组继续使用 [现有接口](release.md)。需要真实世界的模组显式依赖可选内置模块 `fish-dimensions`。目前需要 Java 工厂提供方块调色板、群系投影和生成器绑定。自定义生成器类型需要在启动时注册 Codec 和工厂。游戏内的入口由模组调用服务端传送接口实现，测试命令只随测试模组提供。

以下是依赖关系示例，省略实际地形参数。两个测试维度共享类型和群系，使用不同的地形设置，以便发现缓存或存档串用。

```text
data/example/
  dimension/ridge.json
  dimension/basin.json
  dimension_type/test.json
  worldgen/biome/plain.json
  worldgen/noise_settings/ridge.json
  worldgen/noise_settings/basin.json
```

`dimension/ridge.json` 的目标格式如下。另一份定义将 `settings` 换成 `example:basin`。

```json
{
  "type": "example:test",
  "generator": {
    "type": "minecraft:noise",
    "settings": "example:ridge",
    "biome_source": {
      "type": "minecraft:fixed",
      "biome": "example:plain"
    }
  }
}
```

同名的维度与噪声设置由各自的注册表区分。维度外层对齐 26.4.1 的 `LevelStem`。内部群系、密度函数和噪声设置沿用 [Fish 已支持的字段](datagen.md)。每项能力以运行时验证为准，不能据此推断任意现代数据包都能加载。

## 分工和约束

| 模块 | 职责 |
| --- | --- |
| fish-highway | 提供 ResourceKey、Holder、RegistryOps 和静态方块注册表。按需补充通用存档和握手扩展点。Highway 不依赖 worldgen 或 dimensions |
| fish-worldgen | 保留无 Mixin 的独立用法。持有生成定义、维度 Codec、快照和区域算法，可在无游戏进程的 Datagen 中使用 |
| fish-dimensions | 依赖 worldgen 和 Highway。负责 R196 的 Provider、世界生命周期、区块适配、玩家和网络。渲染代码只在客户端加载 |
| fish-datagen 与 Loom | 复用注册表提供器、引用校验、现有任务和资源打包。由示例模组组合各类型，不让通用工具启动游戏 |

沿用 `net.minecraft.world.level.dimension.DimensionType`、`LevelStem` 和 `net.minecraft.world.level.chunk.ChunkGenerator` 等现代命名。R196 适配器、存档映射和测试工具放 Fish 包。每个类只有一个导出方。当前 Highway 的 `Registries` 引用游戏类型，先在 worldgen 侧提供无游戏依赖的类型键，避免复制同名类或引入循环依赖。

R196 已核对的限制及对应策略如下。

| 入口 | 旧行为 | 首版策略 |
| --- | --- | --- |
| WorldProvider.getProviderForDimension | 识别 0、-1、1、-2，其他返回 null | 仅为已绑定的自定义 ID 构造 Provider |
| MinecraftServer.getWorldIndexForDimensionId | 四个内建 ID 对应槽位 0、1、2、3，未知值报错后返回 0 | 数字 ID 与数组位置分开管理，未知值禁止回落到槽位 0 |
| AnvilSaveHandler.getChunkLoader | 特判三种 Provider，其余使用世界根目录 | 自定义维度必须显式定位独立目录，定位失败时禁止打开区块 |
| Packet1Login / Packet9Respawn | 登录读取有符号 byte，重生读取 int | 自定义 ID 候选为 2–127。预留已占用和历史 ID，耗尽时报错 |
| World.getActualHeight / Chunk.blockBiomeArray | 无天光等分支可能返回 128，群系存为每列一个字节 | 先验证有天光、Y 为 0–255 的配置，逐项开放其他组合。三维采样与存档列投影分开 |

## 22　按存档加载动态注册表

当前由宿主传入选中的模组 ID 集合和存档包根目录列表。JAR 使用 Loader 已打开的文件系统，调用方应保持其有效。下例中 `loader` 是已配置的 `WorldgenPacks`，`validate` 是检查候选结果的 Consumer，抛出异常会阻止发布。

```java
var packs = WorldgenPacks.discover(FishLoader.dataRoots(), enabledMods, savePackRoots);
try (var session = loader.session(seed, algorithm)) {
    var loaded = session.load(packs, validate);
    var snapshot = loaded.snapshot();
    var origins = loaded.history();
    // 在会话内使用 snapshot，origins 按资源列出从低到高的来源。
}
```

加载会话可用于离线重试。每个存档单独创建，可在 Dimensions.register 的回调中加载。当前扫描 13 类生成资源、结构 NBT、dimension 和 dimension_type。诊断的字段路径和引用链详细程度取决于各类型的解码器。

**22A　资源发现。** 复用 `FishLoader.dataRoots()` 和 `WorldgenPacks`。内部统一保存指向 data 目录的路径，保留现有接收上级目录的公开入口。按模组声明选入资源，先支持模组目录、JAR 和显式启用的存档数据包目录。模组层在下，存档层在上。记录确定的包顺序和覆盖来源，同层未指定顺序的冲突直接报告。内存调用方持有的私有配置不参加全局合并。

**22B　建立候选快照。** 在静态注册表冻结之后、创建世界之前打开存档资源。复用已有 `RegistrySetBuilder`、`HolderLookup`、`RegistryOps` 与 13 类生成资源。先索引键，再解码引用、检查必填引用和禁止的环，最后冻结。允许多个模组给同一注册表贡献不同键。将 `WorldgenPacks` 的构建与发布分开，确保所有维度成功后才整体可见。

**22C　诊断与隔离。** 输出包名、文件、资源键、字段路径和引用链。失败时保留上一次成功的离线快照，新存档启动失败不能借用其他存档的快照。运行中的世界只读启动快照，修改生成配置需重启。首版不在线增删维度。

**验收**　两个模组交叉引用并由存档覆盖其中一个键。目录与 JAR 结果一致。缺失、重复、环和解码失败均无半成品。顺序打开两个同名资源不同内容的存档，关闭后无残留。此阶段无需创建真实区块。

## 23　维度定义和稳定身份

当前示例由 [WorldgenData](../../src/datagen/java/example/WorldgenData.java) 生成 `example:ridge` 和 `example:sky`，由 [VerifyWorldgen](../../src/datagen/java/example/VerifyWorldgen.java) 回读并在临时目录分配 ID。生成器只接受 noise，群系源支持 fixed 和 multi_noise。LevelStem 以 Identifier 保存延迟绑定的引用。通过 snapshot.lookup() 查询 WorldgenRegistries.LEVEL_STEM 和 DIMENSION_TYPE 对应的注册表。

`DimensionIds.bind(save, snapshot, occupied)` 要求宿主已持有存档锁，并传入外部模组占用的数字 ID。它返回当前启用的映射，历史条目保存在存档根目录的 `fish-dimensions.tsv`，包含版本、固定布局标识和 CRC32。现阶段仅检查布局兼容性，未跟踪地形参数变化。环境字段在登录时同步，修改后需要重启并重连。

**23A　DimensionType。** 增加顶层 `dimension_type` 注册表。校验 `min_y`、`height`、`logical_height`、`has_skylight`、`has_ceiling`、`coordinate_scale`、`ambient_light`。分别检查格式与 R196 可执行范围。需要新行为的字段在对应阶段实现后才开放。未知字段、非法组合和未支持的非默认值给出明确诊断。

**23B　LevelStem。** 顶层 `dimension` 对应类型引用和生成器描述。复用 `WorldgenRegistries.Type` 的显式键构造方式，避免自动加上 `worldgen/`。首批支持 noise 和 fixed 群系源，随后接 multi_noise。验证群系、设置、类型高度和生成器工厂的一致性。区分定义键与运行中的世界句柄，解码阶段不创建 WorldServer。沿用注册表提供器同步完成两类 JSON 的生成和回读。

**23C　存档映射。** 对外只暴露命名空间键。按存档持久化版本、键、数字 ID 和兼容性摘要。首次按键排序分配，新增只分配空位，旧项保持原 ID。与旧模组显式占用的槽位核对，冲突、损坏或已有维度目录却缺表时停止加载。移除模组后保留记录和目录，重新安装恢复原绑定。检测到高度或存储布局不兼容时拒绝打开。地形参数变更提示新旧区块可能出现接缝。

**验收**　交换加载顺序、增删再装、占位冲突、ID 耗尽、损坏清单、无维度旧存档。先在临时目录测映射和原子替换，24 通过共享的 DimensionManifest 接入游戏写盘。仅使用默认 MITE 时不新增清单。

## 24　让服务端托管多个世界

当前接入见 [Dimensions](../../builtins/fish-dimensions/src/main/java/org/moddedmite/fishloader/builtin/dimensions/game/Dimensions.java) 和 [测试模组](../../tests/probes/java/smoke/DimensionLive.java)。模组初始化时调用 `Dimensions.register(save -> ...)`。回调按存档读取已选资源并返回从维度键到 Factory 的映射。Factory 分别创建 WorldChunkManager 和 IChunkProvider。旧模组占用的 ID 可在启动前调用 `Dimensions.reserve(id)` 显式保留。进程同一时刻只托管一个存档。

专服和集成服各自在取得存档句柄后扩展数组。保留 WorldServerMulti 的原有共享计分板和 MapStorage 逻辑。独立区块写入 DIM 目录，自定义世界时间按命名空间键写入 `fish:dimension_times`，内建四个 Time 字段保持原样。若缺少 fish-dimensions，必选的 fish-mite 在读取带维度清单的存档时拒绝继续。

在仓库根目录运行下列命令复测。脚本仅监听回环地址，在 build/benchmark/highway-live 下创建临时存档并保留日志。

```sh
sh gradlew --offline prepareHighwayLive
python3 tools/dimensions_live.py
```

专服探针保留 ID 2，使用 3、4 对应数组槽 4、5。读取两个 LevelStem，分别生成盆地与高地。连续两次启动各运行 25 tick，检查四个内建维度和新增维度的路由、未知 ID 拒绝、时间延续、独立区域文件和三处同坐标标记。未覆盖真实集成服进入、异常断电和玩家跨维度。

**24A　世界目录与生命周期。** 在专服和集成服各审计一次创建、按 ID 查询、tick、计时、玩家管理、保存和关闭路径。保留原四个槽位，自定义世界使用紧凑追加槽位，统一维护双向映射。首版启动时创建已启用世界，区块按需加载。启动中途失败要关闭已打开的资源。

**24B　Provider 和存档。** 自定义 Provider 与 WorldChunkManager 从当前存档绑定取配置。使用独立 `DIM<id>/region`，与现有 Highway 预览及迁移工具一致。创建前校验目录归属和映射，提交清单后才允许区块写入。复用主世界的玩家身份和存档锁，隔离各维度区块、生成状态和维度局部数据。检查多世界保存不会覆盖主世界元数据。

**24C　最小测试。** 测试模组用简单平台生成器分别放置两种标记方块。无玩家条件下启动、tick、存盘、关闭、重启。此时无需等待噪声地形和传送完成。

**验收**　主世界与两个测试维度在同一坐标分别修改，重启后各读回自己的内容。验证内建四维度目录和路由、未知 ID、目录冲突、写盘失败及启动回滚。缺失模组时，即使可选模块未加载，也要由常驻存档检查识别遗留映射，阻止错误回落。

## 25　把生成结果写入真实区块

**25A　接入。** [DimensionLive](../../tests/probes/java/smoke/DimensionLive.java) 在初始化时登记存档回调，加载维度资源，为每个键创建 [GeneratedTerrain](../../builtins/fish-dimensions/src/main/java/org/moddedmite/fishloader/builtin/dimensions/game/GeneratedTerrain.java)。测试模组先用占位种子枚举定义，世界构造时用真实种子重新加载并创建 [NoiseBasedChunkGenerator](../../builtins/fish-worldgen/src/main/java/net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java)。绑定后不再读取磁盘配置。每个维度一个生成器实例，禁止生成过程中递归请求和跨线程写入游戏区块。

**25B　宿主。** 真实 IChunkProvider 只处理新块，已有区块仍由 R196 从 Anvil 读取。调色板第一个元素必须是空气。用 Highway 的 TerrainPass.Terrain 写入方块、元数据及扩展属性，禁止方块实体。初始化天光和高度图，设置 isTerrainPopulated 与 isModified。固定和多噪声群系沿用三维采样，宿主每列保存海平面处的群系，海平面限定在高度范围内。所有可能出现的群系都要映射到已注册的 0–254 号宿主群系。

**25C　跨区块装饰。** 独立的内存管线保留原有批次行为。游戏路径使用 WorldgenPipeline.finishTarget。存在地物时先准备 5×5 基础地形，依次计算中心及相邻八个来源的装饰。每个来源只读写自己的 3×3 临时窗口，可见本来源已写入的结果。跨来源冲突按来源 X、Z 升序合并，后者覆盖前者。只提交目标区块。越界直接读写会在生成时失败，不能依靠超出一圈的写入。不重复调用旧 populate。

**25D　结构与资源上限。** 结构起点和引用按种子在生成时重算，已写入的片段随区块保存。沿用现有结构子集，尚无独立持久化结构索引和定位命令。每个生成器最多缓存 49 个未装饰区块的区段副本，不保留游戏 Chunk。lastGeneration() 返回耗时、重新计算的基础区块数、缓存数、窗口区段数和目标结构引用数。含地物的冷请求最多计算 25 个基础块，连续横移一格通常新增 5 个。同步冷生成仍可能造成明显停顿。含水层可写入流体，尚未转发其后续流体更新队列。

**验收。** 使用 24 的专服命令。两次启动均比较中心块的整块状态、每列群系、高度和高处天光，单独验证人工标记。检查带元数据的地物和跨越 X=15/16 的结构。离线测试另覆盖逆序、负坐标、缓存淘汰后重建、变更种子、失败重试和跨块写入隔离。测试数据见 [维度样例](../../tests/mods/dimensions/data/probe)。目前未验证集成服实机、长时间探索或完整现代结构和流体行为。

## 26　登录、传送和重生

**26A　先同步再建世界。** 复用 Highway 登录握手的版本协商，分开处理进程级静态注册表与存档级维度表。在客户端创建 WorldClient 之前交付当前连接的键、数字 ID、客户端所需类型字段、群系映射和必需扩展版本。服务端独占生成参数，无需下发整个密度图。缺能力、重复映射或非法字段应在进入世界前断开并说明原因。断线清理连接状态，未启用时保持原协议。

**26A 首版实现。** 启用 `fish-dimensions` 时，Highway 摘要包含扩展版本和 R196 群系槽位名称。登录包尾部携带当前存档的 ID、键和每个维度使用的群系槽位，协议 v2 同步每个维度的环境参数，固定 Y 0–255、有天光、无顶。两端群系槽位须一致。客户端按连接保存表，在 `WorldClient` 构造时创建独立 provider，区块到达前以该维度最小群系槽位作为回退。自定义维度仅对邻区块就绪的区域执行活跃区块更新和刷怪，避免小视距登录时同步生成半径 7 的整片区域。首批可见区块仍同步生成。

运行 `sh gradlew --offline prepareHighwayLive` 后，`python3 tools/dimensions_live.py` 检查专服存档与协议异常输入，`python3 tools/dimensions_login.py` 打开本机客户端连接临时专服，首次由测试模组指定出生维度，重启后从玩家存档恢复。客户端验证标记方块、维度键、第二个 provider、天光和时钟。首轮两个客户端在 basin 会合，一人按比例前往 ridge 并经主世界返回，另一人留在 basin 检查实体和方块隔离。第二轮从存档重登，测试模组设置生命值为零并调用服务端重生流程。后两轮用首轮的玩家存档模拟移除 basin，依次检查拒绝后文件字节不变、显式恢复后背包物品数量保留。测试使用 build 下的临时目录。尚未覆盖单机内存连接、异构客户端拒绝和同一客户端切服。

**26B　服务端传送。** 提供按维度键传送玩家的 API。先验证权限和目标、准备区块、检查世界边界及安全落脚点，再切换玩家所属世界、追踪列表和客户端状态。显式目标坐标原样使用，按比例迁移时仅对 X/Z 应用来源比例除以目标比例。准备失败留在原地，切换期间断线要能按已提交位置恢复。先支持玩家，骑乘和实体链暂时拒绝并给出原因。

**26B 首版接口。** 在服务端主线程调用 `org.moddedmite.fishloader.builtin.dimensions.game.PlayerTravel`，由模组提供服务端权限判断。首版支持主世界和由本模块托管的维度。示例中 `canEnter` 是模组的服务端权限检查函数。

```java
var key = Identifier.parse("example:ridge");
var result = PlayerTravel.scaled(player, key, MyMod::canEnter);
// 已知目标平台时，使用完整的脚部坐标。
var home = PlayerTravel.teleport(player, PlayerTravel.OVERWORLD,
        new PlayerTravel.Position(8.5, 81, 8.5), MyMod::canEnter);
```

`scaled` 读取维度类型的 `coordinate_scale`，主世界为 1，保留水平小数并按原高度向上下找落点。`teleport` 要求整数脚部高度。两者均要求脚下全方块支撑、脚部和头部为空气。拒绝同维度、骑乘链、睡眠、越界和权限不足等情况，调用方检查 `Result`。目标观察范围同步预加载，冷生成可能造成停顿。提交阶段复用 R196 的玩家追踪、物品栏、状态效果及客户端切换，未引入传送门或命令。

**26C　持续游玩。** 验证在自定义维度退出后直接登录。首版死亡默认返回主世界安全出生点，维度内重生点需显式支持。对缺失维度的玩家保留原位置和背包，默认拒绝进入并给出恢复说明。提供显式回主世界的恢复路径，禁止静默改写玩家数据。

**26C 首版恢复。** 自定义维度重生回主世界，优先在出生点周围 16 格内查找有支撑和两格净空的地表，找不到时沿用原版重生流程。玩家存档引用缺失维度时，服务端在添加玩家前断开连接。优先恢复对应模组和数据包。若确定要迁回主世界，备份存档后用 JVM 参数 `-Dfish.dimensions.recoverPlayer=玩家名` 启动服务端，匹配精确名称且有安全落点时允许恢复。成功保存退出后移除该参数。该选项在本次进程中持续生效，离线服管理员需自行核实身份。

**验收目标**　单机和专服均走主世界 → A → B → 主世界。两名玩家分处不同维度，验证互不可见、区块和实体包隔离、物品与进度不丢。覆盖死亡、重连、目标加载失败、客户端不兼容和切换服务器。通过后首次具备可游玩的测试维度。

## 27　环境表现与外部模组发行验收

### 27A　环境

维度类型支持下面这组字段。旧的七参数构造器默认开启主世界天空，按宿主时钟显示昼夜。

```json
{
  "min_y": 0, "height": 256, "logical_height": 256,
  "coordinate_scale": 2, "has_skylight": true, "has_ceiling": false,
  "skybox": "overworld", "ambient_light": 0.35,
  "has_fixed_time": true,
  "attributes": {
    "minecraft:visual/sun_angle": 180,
    "minecraft:visual/sky_color": "#305080",
    "minecraft:visual/fog_color": "#203040"
  }
}
```

- `skybox` 支持 `overworld` 和 `none`。后者关闭 R196 天空和云的绘制，仍有天光。环境光在原亮度表基础上按 0 到 1 插值至全亮。
- 固定模式要求显式提供太阳角度，范围为 [0, 360)，0 表示正午、180 表示午夜。动态模式同时省略固定标记和角度。角度影响宿主通过天体角计算的亮度，世界计时继续推进。没有向主世界写入固定时间。月相仍沿用宿主逻辑。
- 固定颜色使用 `#RRGGBB`，省略时使用宿主颜色。环境随连接同步，各世界持有自己的亮度表。协议 v2 要求双端同时更新。暂不支持末地天空、时间线、自定义天空纹理及其他环境属性。
- 手写示例见 [scaled.json](../../tests/mods/dimensions/data/probe/dimension_type/scaled.json)。自定义工厂可实现 `environment()`。使用 `GeneratedTerrain` 时会从绑定的维度类型自动读取。

### 27B　Datagen 和 Loom

[WorldgenData](../../src/datagen/java/example/WorldgenData.java) 在同一个注册表回调中分别注册两个类型和两个维度。生成的 `example:basin` 和 `example:ridge` 共享噪声设置，前者固定午夜，后者按宿主时钟显示。实机测试包使用另一个命名空间 `probe`，固定午夜的是 `probe:ridge`。

运行 `runServerData` 生成 `data/<namespace>/dimension_type` 和 `data/<namespace>/dimension`。环境参数也放在服务端数据中，客户端无需单独生成贴图。用 `runClientData` 生成其他客户端资源，或用 `runData` 一次生成两侧，再执行 `checkGeneratedResources`。维度类型、噪声设置、固定群系、多噪声预设和内联群系引用从本批次及显式依赖根目录解析。缺失时查看提供器、维度 ID 与字段路径。手写包与生成包最终都由 `WorldgenPacks` 绑定。要创建可进入的世界，仍需显式依赖 `fish-dimensions` 并注册工厂。

### 27C　发行检查

[发行入口](release.md) 分为无图形界面的存档回归、真实客户端回归和外部 Loom 工程。实机日志与隔离存档保留在 `build/benchmark/highway-live/`。客户端探针切换维度后读取天空色、雾色、天空开关、环境亮度和两个时刻的天体角，并在重连后复查。该检查验证运行时数值，不进行屏幕像素比对。专服探针与外部 JAR 探针独立运行，后者在双端绑定两套生成器，不注册正式世界。单机集成服务器仍需独立实测。

## 交付顺序

| 完成节点 | 可以实际验证的结果 |
| --- | --- |
| 22–23 | 外部模组生成并加载维度 JSON，错误在创建世界前定位 |
| 24 | 两个测试世界能独立运行和保存，无需玩家进入 |
| 25 | 两个世界能生成不同地形，探索顺序和重启不破坏边界 |
| 26 | 玩家在单机和专服可往返、死亡和重登 |
| 27 | 环境表现、开发模板、兼容清单和发行回归齐备 |

第一轮从 22A–C 开始，用已有 Worldgen 示例加第二个资源包测试引用与隔离。后续阶段都复用这组输入。首版不扩大 R196 世界高度，不新增正式维度、传送门方块或世界创建界面，不承诺运行中热插拔世界、异步生成或完整现代环境属性支持。
