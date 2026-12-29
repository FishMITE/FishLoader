# 自定义维度存档

## 注册方式

模组初始化时可以继续用 `Dimensions.register` 提供 Java 生成器。存档会保存维度标识、布局和 ID。模组缺失时，这类维度离线，重新安装兼容版本后可恢复。

要让内置生成器脱离来源模组运行，使用 `Dimensions.registerDefinition`。下面的例子假设模组提供 `data/example/dimension/moon.json`、对应的维度类型、噪声配置和群系。

```java
var key = Identifier.parse("example:moon");
Dimensions.registerDefinition(key, save -> {
    var data = Loader.getInstance().getModContainer("example").orElseThrow()
            .findPath("data").orElseThrow();
    var projections = Map.of(Identifier.parse("example:crater"), Identifier.parse("minecraft:plains"));
    var settings = new DimensionDefinition.Settings(64, projections);
    return DimensionDefinition.capture(key, settings, List.of(new WorldgenPacks.Pack("example", data, 0)));
});
```

默认情况下，回调仅在存档首次加入该维度时执行。示例中的 64 是将三维群系投影到 R196 二维群系表时采样的 Y 坐标，必须位于维度高度范围内。默认方块调色板包含空气、石头、水和岩浆。生成器还会使用其他方块时，可通过完整的 `Settings` 构造器设置 `extraBlocks`。

- `minecraft:noise` 支持现有的 `LevelStem` 噪声配置。
- `minecraft:flat` 仍需填写 `generator.settings` 指向噪声配置以提供生成高度，并使用单一群系。在 `generator.config` 中填写 `{"layers":[{"block":"minecraft:stone","height":4}]}`。层从生成范围的最低 Y 向上排列，不支持结构集。
- 模组自定义生成器通过 `Dimensions.registerGenerator(key, codec)` 注册 `WorldgenTypes.Generator<BlockState>` 的 `MapCodec`。存档保留参数，运行仍需相应的 Java 实现。参见 [发布包测试模组](src/worldgenDistribution/java/distribution/Extension.java)。

## 文件与兼容性

| 路径 | 内容 |
| --- | --- |
| `fish-dimensions.tsv` | 维度标识、保留 ID、布局、目录类型、快照摘要和清单校验值 |
| `dimensions/<namespace>/<path>/region/` | 新维度的 MCA 区块 |
| `DIM<id>/region/` | 旧版 v3 清单已有维度的原始区块 |
| `region/r.<x>.<z>.wal`（各自定义维度内） | 提交中的区域索引日志，恢复和备份时必须与同名 MCA 一起保留 |
| `fish-worldgen/<sha256>.json` | 维度定义、经过优先级和条件筛选的生成资源、数据映射和结构模板 |
| `fish-player-recovery/origin-*.json` | 玩家从离线维度返回主世界前的姓名、原维度和坐标 |

备份时保留整个世界目录。读取 v3 清单时不会移动区块，新增维度时可升级为 v4。旧版加载器无法读取 v4。每个快照最多 64 MiB，按维度保存所选包中的世界生成注册表，其他维度的 LevelStem 会被排除。重启时使用存档快照和世界种子，修改原始数据包不会自动更新已有维度。旧的 Java 维度不能直接用同名快照覆盖。

## 升级生成配置

默认策略为 `KEEP_EXISTING`。已有快照的维度继续使用存档中的配置。若要让 `example:moon` 的新区块采用当前模组提供的配置，可在启动时添加以下 JVM 参数，成功升级后即可移除。

```text
-Dfish.dimensions.upgrade.example:moon=NEW_CHUNKS_ONLY
```

也可在模组初始化时声明默认策略，服务器的同名 JVM 参数优先。

```java
Dimensions.upgradePolicy(key, DimensionManifest.UpgradePolicy.NEW_CHUNKS_ONLY);
```

升级前备份整个存档。只有生成器成功绑定世界种子后才会提交新清单。首次实际升级时清单变为 v5，旧加载器无法打开。存档保留此前的快照和版本记录。区块仍使用原有 NBT 格式，加载时必须匹配当前或历史记录中完整的生成版本、配置版本和摘要。玩家重新编辑旧区块时，该区块保留原始生成信息。

| 变化 | 启用升级后的行为 |
| --- | --- |
| 天空、雾色、环境亮度 | 由新配置提供维度环境，已生成地形保持原样 |
| 噪声、地物、同类型生成器算法或参数 | 仅影响新生成的区块，新旧地形交界处可能有接缝 |
| 物理高度、生成范围、逻辑高度、天光、顶层、投影高度或生成器类型变化 | 拒绝升级，需要单独迁移 |
| 快照中的坐标缩放变化、删除或重映射原群系、版本号降低 | 拒绝升级 |

纯 Java 生成器无法从快照还原旧实现。默认策略下，布局或生成标识不匹配会阻止加载。选择升级时，模组作者需更新版本和摘要，并在工厂的映射表中保留旧群系及其原投影。纯 Java 工厂的历史映射和坐标缩放无法从旧清单推断。

## 跨维度任务

在服务器线程调用 `PlayerTravel.teleport(player, key, position, allowed)` 或 `scaled(player, key, allowed)`。前者要求安全落点，后者按请求时的坐标比例寻找最近安全地面。命令使用 `teleportCommand(player, to, position, allowed)` 保留精确坐标。权限函数在入队和切换前各执行一次。

- 返回的 `TravelTask.result()` 为空时仍在准备。用 `completion().thenAccept(...)` 处理最终结果，禁止阻塞服务器线程。提交前可以在服务器线程调用 `cancel()`。同一玩家重复请求返回 `BUSY`。命令返回值只统计当次同步完成的实体，异步玩家单独回报结果。
- 全服按玩家轮转，每 tick 最多 16 步，累计 4 毫秒后停止启动下一步。单次原版加载不能抢占。任务在 2400 tick 后超时，视距变化需重新请求。调试日志记录未驻留区块数和加载总耗时。
- 准备期间玩家留在原世界。临时持有不写入存档，不增加刷怪票。完成或失败时释放持有和预取。异常切换尝试恢复源世界追踪并重发维度序号，恢复失败时断开连接。

## 离线迁移高度和区块格式

`MIGRATE` 通过 `DimensionMigration` 显式执行。为避免覆盖正在使用的存档，启动参数和在线升级策略会拒绝 `MIGRATE`。先停服并备份整个世界，再在注册表冻结、所需模组和生成器已注册的环境中调用。目标目录必须在源世界之外，父目录已存在，目标目录尚未创建。

```java
// targetDefinition 是以新高度配置捕获的 DimensionDefinition
var migration = new DimensionMigration(targetDefinition);
var source = Path.of("saves/MyWorld");
var report = migration.inspect(source);
var result = migration.copy(source, Path.of("saves/MyWorld-expanded"));
```

纯 Java 维度使用 `new DimensionMigration(key, freshFactory)`，传入可反复绑定的独立工厂。旧存档的投影高度必须保持不变。快照维度还会检查坐标缩放和已保存的群系映射。保留相同的定义也可以只转换格式。更换生成器或修改布局时需使用新的生成标识，不能降低生成版本和配置版本。

- 临时目录含 `.fish-migration-incomplete` 时拒绝作为存档打开，也不能作为迁移源。中断后保留目录供排查，从原件重新执行到新目标。所有普通副本逐文件比对，源清单覆盖预检到发布前，校验通过才移除标记并发布。没有自动升级或断点续写。
- `inspect` 只读检查目标生成器、区块、结构范围和玩家位置。`copy` 自动预检，在临时目录重写目标维度的区域文件，逐条回读并校验清单，最后发布副本。失败时原存档不变，错误信息可能包含未发布的临时目录。
- 区块从 v2 或 v3 转到 v3。保留原始生成版本、配置摘要、绝对 Y 和玩家修改。新增 Section 补空气，三维群系及边界数据沿用最近一层。重建高度图，加载时重新计算天光和方块光。v3 省略光照数组，普通存盘保留该版本，尚未迁移的 v2 和新生成的区块仍可共存。
- 只允许裁掉空层。发现范围外的非空气方块、实体、方块实体、计划刻、玩家或越界结构时拒绝转换。不自动移走玩家或删除内容。源目录包含未恢复的 WAL 时先用原配置启动并正常停服。
- 迁移副本使用 v5 清单和 v3 区块，需使用支持这两种格式的加载器。验证副本后再切换服务器的世界目录。

## 区块保存

主线程采集游戏对象、编码并校验 NBT。每个存档共享一个后台写线程和最多 32 个区域文件的 LRU 缓存。普通保存时，同一区块尚未提交的多次修改合并为最后一份。每批按维度和区域分组，每个区域一次提交多条索引更新。读取优先使用最新待写数据。

待写及正在写入的数据合计最多 256 份或 64 MiB，达到上限时等待写入。强制保存、停服和涉及实体、结构或计划刻的首次生成会等待落盘。后台提交前会比对旧记录和存档锁，失败会报告错误并在主线程将相关区块标记为需要保存。

每个区域采用写时复制。先将压缩数据写入空闲扇区并刷盘，旧索引和旧扇区仍可读取。然后写入包含新旧文件头、文件长度和校验摘要的 WAL，刷盘并原子发布，再更新和同步 MCA 文件头，最后清理日志。下次分配可复用旧扇区，文件大小不一定立即缩小。

打开维度存储时会自动重放已发布的 WAL。日志、目标扇区或文件头校验失败会中止加载，保留现场。请保留同一批次的 MCA 和 WAL，避免手工删除日志。恢复仅覆盖已发布日志的单个区域批次。进入内存队列但还未发布 WAL 的修改仍可能因异常退出丢失，多个区域以及玩家文件之间不提供事务保证。

## 缺失注册项保留

默认严格校验。若移除模组后仅缺少自定义方块、物品、实体类型或方块实体类型，服务器可显式开启以下选项。

```text
-Dfish.dimensions.preserveMissing=true
```

发生缺失时，启动阶段会扫描存档中受支持的 NBT 引用和世界生成快照，大世界可能需要较久。命中缺失键的自定义维度整体离线，原始区域文件和快照留在原处。保存 `level.dat` 时会合并保留缺失键，连续重启也能再次识别。重新安装提供相同注册键的兼容模组后，按正常加载流程恢复。离线期间仍需保留该选项。

如果主世界、原版维度、玩家或全局数据引用缺失键，仍会拒绝加载。缺少原版键、药水、附魔、诅咒或材料等其他注册项也不会放行。检查范围是 Highway 支持的具名引用，无法推断第三方模组私有二进制数据的含义。不会把未知方块替换为空气，也不会让玩家在缺失内容的维度中继续编辑。

## 离线与恢复

`Dimensions.layout().entries()` 包含所有已保存维度。`status(key)` 可查询 `ACTIVE` 或 `OFFLINE`。`ids()` 和 `keys()` 只包含已启用维度。离线维度保留原 ID，禁止传送，也不会同步给客户端。

玩家登录时，若原维度已离线，服务器会先记录原位置，再将玩家送到主世界出生点附近的安全位置。出现坐骑数据、找不到安全落点或无法写入记录时会拒绝登录。维度重新上线后不会自动把玩家传回。对于清单中没有记录的未知 ID，仍需使用原有的 `-Dfish.dimensions.recoverPlayer=玩家名` 指定恢复对象。

快照只保存生成数据。缺少未能安全隔离的全局注册项、快照损坏、布局不兼容或资源解码失败时，服务器仍会停止加载。恢复匹配的模组或完整备份后再打开世界。

### 扩展区块订阅的生命周期

每次进入维度都以当前连接、切换代次和维度划分订阅范围。服务端在该范围内按发送顺序为新坐标分配递增的 watch，首次发送 FULL，同一订阅的重发沿用原编号。客户端按完整消息到达顺序处理区块，发布期间重入的消息排队，切换范围时清空旧队列。

DROP 发布后立即释放坐标记录。客户端只保留当前订阅和已接纳的最大编号，防止旧消息重新加载已卸载区块。仍活跃的较小编号继续按自己的序号接收更新。增量缺失时等待全量重同步。65,536 的限制只针对同时保留的记录，探索过的坐标总数不受此限制。新传输实现必须保持首次订阅的投递顺序。
