# 阶段 49 · 区块强加载、Chunk Ticket 与 FakePlayer

**状态　49A–O 首版已接入 master 工作区。** 目标是让一台机器能在玩家离开后继续工作，重启后按存档恢复，拆除后释放区块。需要玩家身份时，机器可临时使用服务端假玩家，遵守保护、工具消耗和事件取消。强加载与假玩家可以独立使用。

## 先确定运行语义

对照本地 NeoForge 26.4.x 的 `common/world/chunk`、`common/util/FakePlayer*` 和 R196 的服务端字节码。上游 `TicketController` 的 UUID 重载仍写着 `ticking`，实际调用的 `ForcedChunkManager` 与 `TicketSet` 均将这个参数用于 **自然刷怪**。三个重载在 Fish 中统一命名为 `forceNaturalSpawning`。

| 请求 | 驻留 | 实体和方块实体 | 计划刻、随机刻 | 额外自然刷怪资格 |
| --- | --- | --- | --- | --- |
| 普通票 | 是 | 维持原生更新循环 | 遵循 R196 时间和随机刻条件 | 无 |
| 自然刷怪票 | 是 | 同普通票 | 同普通票 | 仅目标区块参与候选 |
| 仅取得 FakePlayer | 不持票 | 不参与世界更新 | 无影响 | 无 |

R196 的 `WorldServer.updateEntities` 在无人 1200 tick 后提前返回，`shouldTimeProgress` 和 `shouldRandomBlockTicksBePerformed` 又分别检查维度、访问记录和在线玩家。首版允许无人时机器继续收到方块实体更新，保留原生停时与作物生长规则。依赖世界时间的机器仍会受停时影响。整合服暂停或服务器禁用某维度更新时不另起计时器。

## 49A–C · 公共 API 与票据归属

**49A　控制器注册。** 在 `fish-highway` 的 `net.neoforged.neoforge.common.world.chunk` 提供 `TicketController`、`RegisterTicketControllersEvent` 和 `LoadingValidationCallback`。模组总线在公共注册期派发一次，按 `Identifier` 查重并冻结，先于任何世界读档。未注册控制器调用时报错。注册声明可在双端加载，操作限定为有效 `WorldServer` 的服务端主线程。

**49B　持久票。** 提供 `forceChunk(level, owner, chunkX, chunkZ, add, forceNaturalSpawning)`，owner 支持 [BlockPos](../builtins/fish-highway/src/main/java/net/minecraft/core/BlockPos.java)、`UUID` 和同世界 `Entity`。实体只取稳定 UUID，不保留对象，不随移动自动换区块。键由世界、控制器 ID、所有者类型和值、目标区块、刷怪标志组成。首次添加或实际删除返回 `true`，重复添加或删除不存在的票返回 `false`。普通票和刷怪票可独立撤回。方块转区块使用算术右移，负坐标与 `ChunkCoordIntPair.chunkXZ2Int` 往返一致。

**49C　查询与临时票。** `ForcedChunkManager.hasForcedChunks(level)` 查询有效请求，提供只读目标集合与按控制器、所有者查询的快照。Fish 扩展 `acquire` 返回可重复关闭的 `AutoCloseable` 句柄，可指定有效服务器 tick 数。临时票独立计数，关闭、到期或卸载时释放，不写盘。上游 `common.ticket.ChunkTicketManager<T>` 供农田水源等空间查询使用，它的弱引用集合不承担区块保活。

## 49D–F · 强加载与释放

**49D　按世界维护索引。** 每个 `WorldServer` 独立维护所有者到票、目标到普通票和刷怪票计数、实际驻留区块到引用计数。首次持有时同步调用 `ChunkProviderServer.loadChunk`，该方法也会移除已有的卸载排队记录。空占位块、坐标不符或加载异常均不能发布成功状态。加载期间防止回调递归请求同一目标，失败只回滚该次新增引用，保留 [已有读档异常](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/ChunkProviderMixin.java)。

**49E　保留实体更新所需邻区。** R196 的 `World.updateEntityWithOptionalForce` 会检查实体水平位置 ±32 格内的区块。首版按目标向外保留两圈，孤立目标最多涉及 **5×5 共 25 块**，重叠区域共享。先计算去重后的增量，再检查服务端可配置的每世界驻留预算和每控制器票数，超限整次拒绝并报告需求。邻区只获得驻留引用，不加入票据目标、额外随机刻或刷怪名单。原生循环仍可能更新其中的方块实体，诊断输出应显示实际成本。

**49F　回到原生卸载队列。** 在 `unloadChunksIfNotNearSpawn` 排队处保护驻留块，并在 `unloadQueuedChunks` 消费前清掉过期的卸载请求。覆盖 `PlayerManager` 无人时的批量卸载。最后一份引用释放后，查询现有玩家监听记录，包含等待发送的区块，查询时不创建 watcher。无人监听才交回原生出生点保护与卸载流程。不得直接删加载表、主动伪造区块事件或阻断停服保存和 `finalCleanup`。

## 49G–I · 无人更新与刷怪

**49G　实体和方块实体。** 仅在有有效票的世界跳过 `updateEntities` 的空服提前返回，沿用原生实体、方块实体、乘骑与移除循环。该开关作用于整个维度，其他已加载区块也可能收到更新。保留原生无人计数，使最后一张票释放后能按原条件休眠。禁止逐票手动调用 `updateEntity` 或把假玩家放进 `playerEntities`。

**49H　活动区块与计划刻。** 在 `World.setActivePlayerChunks` 重建集合后合并已就绪的目标，按坐标去重。与 [自定义维度过滤](../builtins/fish-dimensions/src/main/java/org/moddedmite/fishloader/builtin/dimensions/game/mixin/WorldMixin.java) 协调注入顺序，保留光照邻区检查。复用 `tickUpdates`、`tickBlocksAndAmbiance` 和原生快进逻辑，不改全服时间、睡眠判定、玩家视距或发包范围。迭代期间增删票在下一次重建活动集合时生效。

**49I　自然刷怪。** 仅当存在刷怪票时放行 `SpawnerAnimals.performRandomLivingEntitySpawning` 的零玩家检查。在 `setEligibleChunksForSpawning` 完成后合入该类目标，处理与原生边界候选的重叠。保留 `doMobSpawning`、全局禁刷、难度、月相、密度上限、实际玩家安全距离和地形检查。撤掉最后一张刷怪票即取消额外资格，即使普通票仍在。验收观察候选集合，不依赖随机刷出一只怪。

## 49J–L · 存档、恢复与诊断

**49J　独立存档。** 参照 [AttachmentStorage.LevelData](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/AttachmentStorage.java) 使用 `WorldSavedData`，按存档内维度 ID 分键，自定义维度额外核对 [维度清单](../builtins/fish-dimensions/src/main/java/org/moddedmite/fishloader/builtin/dimensions/game/Dimensions.java) 的资源键。版本化 NBT 仅保存持久票的控制器、所有者、目标坐标和刷怪标志。仅变更时标脏。临时句柄、邻区、缓存计数与玩家对象一律不落盘。

**49K　先校验再恢复。** 在 [ServerEvents](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/ServerEvents.java) 派发各世界 `LevelEvent.Load` 前完成绑定。读取待恢复记录，按控制器调用一次 `validateTickets(level, helper)`，再去重、核算预算并加载保留目标。`TicketHelper` 提供 `getBlockTickets/getEntityTickets`、`removeTicket/removeAllTickets`，只操作本控制器的待恢复票。`TicketSet.normal()/naturalSpawning()` 返回只读快照。未知控制器按上游语义记录警告并丢弃。校验异常、未知格式或超预算不得把整份旧数据覆盖为空。实体尚未加载不代表已死亡，机器所有者与目标也可能不在同一区块。

**49L　清理与可观测性。** 关服先保存持久票，再释放运行时引用和假玩家缓存。重复停止、启动失败、同进程切档均需幂等，`/reload` 不重新注册或叠加票据。通过只读诊断列出控制器、所有者、目标数、刷怪目标数、临时票到期时间和去重后的驻留数。沿用现有 `ChunkEvent.Load/Unload` 表示真实装卸。R196 没有现代 `ChunkHolder` 距离等级，不伪造 `ChunkTicketLevelUpdatedEvent` 的数值。

## 49M–O · FakePlayer 与交付

**49M　身份与构造。** 提供 `common.util.FakePlayer extends ServerPlayer`、`FakePlayerFactory.getMinecraft(level)`、`get(level, GameProfile)` 和 `unloadLevel(level)`。R196 的 `ServerPlayer` 为 final，在 [访问扩宽文件](../src/main/resources/fishmodloader.accesswidener) 仅开放必要继承，核对编译和运行两端。复用现有 authlib，默认使用上游 `[Minecraft]` 身份。按世界实例和 UUID 缓存，拒绝同 UUID 的冲突名称，保证原生 UUID 查询一致。构造时隔离随机出生点找地面和碰撞探测，避免额外加载。向 [IPlayerExtension](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/extensions/IPlayerExtension.java) 增加 `isFakePlayer()`。

**49N　无连接的生存模式交互。** 绑定 `ItemInWorldManager` 和无网络收发的 `INetworkManager/NetServerHandler`，防止原生同步路径解引用空连接。禁止登录、玩家存档、统计、菜单、指令权限、跨维度、骑乘和攻击真人。保护检查不得因名称或 UUID 继承管理员权限。机器用独立身份，在已加载目标上设定位置、朝向和手持栈，作用结束后交回剩余物及副产物并清理临时状态，防止缓存串用和重入。

| 动作 | R196 入口 | 需要保留的行为 |
| --- | --- | --- |
| 采掘 | 显式检查 `canMineBlock`、`canPlayerEdit` 后调用 `ItemInWorldManager.tryHarvestBlock` | [BreakBlockEvent](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/HarvestEvents.java)、工具要求、耐久和战利品。直接收获不模拟按住左键的时长 |
| 放置、用桶、使用物品 | `EntityPlayer.onPlayerRightClickChecked` 配合命中和过滤参数 | [UseEvents](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/UseEvents.java) 的取消、相邻放置位置保护、容器余物和原生消耗。R196 的 `XactivateBlockOrUseItem` 已停用 |
| 实体交互与攻击 | 右键命中实体或走原生玩家攻击入口 | 复用交互和战斗事件，拒绝跨世界、未加载目标和对真人的攻击 |

**49O　示例与轻量验收。** 在 [示例模组](../tests/mods/highway/HighwayMod.java) 增加可主动启停的机器示例。启动时以方块位置持票，使用独立 FakePlayer 执行一次受保护的操作，停机或实际拆除时撤票。普通区块卸载不视作拆除。补齐导出、事件和 Mixin 清单，只做三组定向验证。

1. 同一区块叠加两名所有者、普通票和刷怪票，覆盖负坐标、共享邻区、重复撤票与临时票到期。最后释放时真人仍在监听则不卸载。
2. 用专服样例跨过无人 1200 tick 阈值，确认机器仍更新、普通票无额外刷怪资格。保存重启一次，确认有效票恢复、失效票被回调移除、临时票消失。
3. 假玩家完成一次采掘或放置，再取消一次，核对物品、耐久、掉落和事件次数。在线人数、登录消息和玩家存档不变，切档后不复用旧对象。

## 推进顺序

先做 A–F 的持票和释放，再接 G–I 的实际更新，J–L 处理重启和清理，M–O 接入假玩家与示例。公共 API 和 R196 适配放在 `fish-highway`，复用 `fish-events` 生命周期，维度适配不引入对可选模块的硬依赖。首版不引入现代异步区块调度、客户端选区界面或离线真人背包代理。

## 49A–O 实施记录

- [TicketController](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/world/chunk/TicketController.java) 在模组总线的 `RegisterTicketControllersEvent` 注册。持久票通过 `forceChunk` 增删。临时票用 `acquire(level, x, z, ticks, spawn)`，零表示只在关闭句柄或世界卸载时释放。正数按目标世界实际执行的 tick 到期。
- [ForcedChunkManager](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/world/chunk/ForcedChunkManager.java) 提供 `requests`、`targets`、`residentCount` 和 `hasForcedChunks`。临时请求的 owner 为空。默认每世界每控制器 256 票，每世界 1024 个去重驻留区块，启动参数为 `-Dfish.tickets.perController=256` 和 `-Dfish.tickets.resident=1024`。加载同步执行，预算只统计票据直接保留的区块。存档按维度 ID 分开，另核对 provider 的维度名称。
- [FakePlayerFactory](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/util/FakePlayerFactory.java) 支持默认身份、GameProfile 或 UUID 加名称。机器应使用独立身份，避免与真人或管理员同名。[HighwayMod](../tests/mods/highway/HighwayMod.java) 的 `machineEnabled` 和 `mineBelow` 示范启停与采掘。调用 `operate` 前先从机器槽移交输入，输出回调须接收所有剩余栈，原生方块掉落留在世界中。示例按需调用，未自动给已有储物方块加票。
- R196 的服务端玩家通过访问扩宽允许继承。假玩家不加入在线列表，保留原生交互入口。直接收获不模拟左键蓄力。保护插件可通过 `isFakePlayer()` 区分身份。常规菜单、统计和数据包发送均被隔离。

**验证范围**　checkEventApi、双端 Mixin、eventCoexistence、registryServerData 和专服新建及重开存档通过。专服检查了共享邻区、负坐标、重复申请、恢复校验、临时票不落盘、假玩家采掘和事件取消。未长跑无人 1200 tick、实际刷怪、真人监听与自动到期。
