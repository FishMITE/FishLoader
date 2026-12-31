# FishHighway 世界与玩家事件

以下事件注册到 `NeoForge.EVENT_BUS`。单人游戏里的客户端和内置服务端持有各自的世界实例。需要修改存档或背包时，先检查逻辑侧。

## 服务端命令

`CommandEvent` 在解析后、执行前触发一次。`getExecutionContext()` 返回执行者、世界及权限信息，`getParseResults().commandString()` 返回去掉命令前缀的文本。用 `reparse` 在同一命令树和权限上下文里解析替换命令。

```java
NeoForge.EVENT_BUS.addListener(CommandEvent.class, event -> {
    var parsed = event.getParseResults();
    if (parsed.commandString().equals("clock")) {
        event.setParseResults(parsed.reparse("time query daytime"));
    }
});
```

通过 R196 命令管理器执行时，若最终结果没有匹配 Brigadier 根节点，就交给原版命令及其旧事件。已有根节点但参数错误时由 Brigadier 报错。取消后两条路径都停止并返回 0。可在取消时调用 `setException`，由执行入口反馈错误信息并记录异常。客户端本地命令不发此事件。

## 容器

`PlayerContainerEvent` 继承 `PlayerEvent`。`getEntity()` 返回 `ServerPlayer`，`getContainer()` 返回 R196 原生 `Container`。原版窗口和 Highway 菜单都在服务端查看者加入当前容器后触发 `Open`，在容器基类完成关闭处理时触发 `Close`。常驻背包不触发这两个事件。

切换窗口时先关闭旧容器，再打开新容器。死亡或退出时也会关闭当前窗口。客户端界面修改见 [ScreenEvent](SCREEN_EVENTS.md)。

## 实体构造与移动

`EntityEvent.Size` 在实体基类构造时先于 `EntityConstructing` 触发，也会在之后调用 `setSize` 时触发。前者可通过 `setNewSize(new EntityDimensions(width, height))` 同步调整宽高与碰撞箱。R196 根据正常、卧床和死亡时的尺寸请求提供 `STANDING`、`SLEEPING`、`DYING` 三种姿态。构造期间子类字段可能尚未初始化，子类也可能再次请求尺寸。

`EntityEvent.EnteringSection` 在实体从一个已归属的区段进入另一个区段后触发。首次加入、单纯移除和原区段内移动都不触发。位置使用绝对区段坐标，适用于负高度世界。只改变垂直区段时，`didChunkChange()` 返回 false。

`LivingEvent.LivingJumpEvent` 在原版地面跳跃写入速度后触发。`LivingVisibilityEvent` 在 R196 生物查找可攻击玩家时提供当前观察者和目标。此时潜行、隐身及护甲已参与计算，`modifyVisibility(0.5)` 会进一步将侦测半径减半，视线检查仍由原版决定。

## 玩家名称、模式与存档

| 事件 | 时机和用途 |
| --- | --- |
| `PlayerEvent.NameFormat` | 在队伍格式化前用 `setDisplayname` 修改显示文本，保留原始用户名。 |
| `PlayerEvent.TabListNameFormat` | 服务端在登录和轮询玩家信息时查询列表显示名。调用 `setDisplayName` 设置独立文本，传 null 恢复队伍格式。客户端通过 `fish:tab_name` 接收变更，原版玩家信息包和计分板仍使用用户名。 |
| `PlayerEvent.PlayerChangeGameModeEvent` | 服务端玩家显式切换模式前触发。可以取消或替换目标模式。R196 仍执行自己的游戏模式限制，客户端收到最终接受的模式。 |
| `PlayerEvent.LoadFromFile` | 服务端读档后触发，包含首次登录没有玩家档案和单人世界从 `level.dat` 加载的路径。 |
| `PlayerEvent.SaveToFile` | 玩家临时文件成功替换正式文件后触发。写盘或重命名失败时跳过。 |
| `PlayerEvent.ItemSmithedEvent` | R196 没有现代锻造台。铁砧取件通过校验且将消耗右侧材料时触发，可查看扣除前的 `getInputs()` 和结果快照 `getResult()`。预览、取消和纯改名不触发。 |

玩家文件事件提供 `getPlayerDirectory()`、`getPlayerUUID()` 和 `getPlayerFile("example")`。后者返回同目录下的 `<UUID>.example`，供模组读写额外数据。原版 `.dat` 后缀保留，不能传入路径。R196 仍以用户名命名原生存档。

## 实体加入世界

`EntityJoinLevelEvent.getLevel()` 给出目标世界。双参数构造器默认 `loadedFromDisk() == false`。只有从服务端区块 NBT 恢复的实体标记为 `true`。此时区块尚未触发 `ChunkEvent.Load`，应推迟依赖完整区块的操作。

**取消读档实体加入会从区块中移除该实体并断开骑乘关系，之后保存区块时它会消失。** 只想跳过读档实体时，直接从监听器返回。

| 入口 | 取消后的结果 |
| --- | --- |
| 登录 | 读取存档和选择世界后，发送拒绝消息并断开连接。玩家不会进入在线列表 |
| 重生 | 监听器收到待加入的新玩家。取消后保留旧实例和连接，跳过复制、重生通知及重新入世 |
| 跨维度 | 先发 `EntityTravelToDimensionEvent`，通过后再发加入事件。此时玩家仍在原世界，取消不会发送换维度包或移除玩家 |
| 客户端网络实体 | 在覆盖实体 ID 映射和加入重试队列前拒绝加入 |

允许重生时，后续原版复制和出生点计算会继续修改新玩家。读取最终状态请监听 `PlayerEvent.PlayerRespawnEvent`。

## 世界生命周期

| 事件 | 客户端 | 服务端 |
| --- | --- | --- |
| `LevelEvent.Load` | `WorldClient` 构造完成时，此时世界可能尚未安装 | 开始加载初始区块前 |
| `LevelEvent.Unload` | 替换或断开旧世界前 | 停服时 |
| `LevelTickEvent.Pre` / `Post` | `WorldClient.tick()` 进入和正常返回时 | `WorldServer.tick()` 进入和正常返回时 |
| `LevelEvent.Save` | 无 | 保存世界时 |

切换维度时，新世界可先于旧世界卸载而构造完成。请使用事件里的世界对象。重复设置同一个世界不会重复通知。

客户端世界的 `hasTime()` 始终返回 `true`。R196 服务端没有原生的剩余时间查询，`ServerTickEvent` 和当次所有 `LevelTickEvent` 共享从服务端 tick 开始计算的 50 毫秒期限。每次调用 `hasTime()` 都会重新判断是否到期。

## 出生点、生成候选与方块更新

- `LevelEvent.CreateSpawnPosition` 在服务器计算初始出生点之前触发。自定义时先调用 `getSettings().setSpawnPosition(x, y, z)`，再取消事件。
- `LevelEvent.PotentialSpawns` 在获取群系与结构候选后、加权抽取前触发。用 `addSpawnerData` 和 `removeSpawnerData` 调整本次选择。原版的多次重试共用同一份列表，取消会让本次查询没有结果。
- `BlockEvent.NeighborNotifyEvent` 在服务端批量通知相邻方块前触发。可以读取实际方向集，取消会阻止本批通知。R196 没有强制红石更新参数，`getForceRedstoneUpdate()` 返回 false。
- `BlockEvent.FarmlandTrampleEvent` 在通过跌落概率检查后、作物和耕地变化前触发。取消会同时保护作物和土壤。
- `BlockEvent.PortalSpawnEvent` 在黑曜石门框验证完成、写入第一个传送门方块之前触发一次。通过 `getPortalSize()` 读取左下角、延伸方向和内部尺寸，取消可保留整个原始门框及其内部方块。

## 世界事务

服务端在同一线程、同一世界、一次同步操作内使用 `net.neoforged.neoforge.common.util.WorldTransaction`。也可以通过 `ILevelExtension.beginTransaction()` 开启。事务期间读取世界能看到暂存结果，作用域必须从内到外关闭。

```java
var blocks = (WorldBlockStateAccess) world;
try (var tx = WorldTransaction.begin(world)) {
    if (!blocks.setBlock(base, lower, 3)) return;
    if (!blocks.setBlock(top, upper, 3)) return;
    if (tx.changes().size() == 2) tx.commit();
}
```

- `state()` 从 `OPEN` 进入 `PREPARING`，冻结净变化及通知，准备失败自动逆序恢复至 `ROLLED_BACK`。进入 `PUBLISHING` 后新写入独立执行。单个回调抛出运行时异常时继续其他通知，最终状态为 `COMMITTED`，调用方可从 `WorldTransaction.PublicationException.getSuppressed()` 查看失败阶段和位置。此时禁止重试、返还扣料或重放掉落。原版放置入口记录此异常并保留成功结果。
- 未提交即关闭时自动回滚，包括异常离开作用域。内层提交合并到父事务，内层回滚只恢复该层入口状态。`changes()` 按首次写入顺序返回有净变化的位置的原始快照。多次写入合并更新标记。
- 原地修改库存、持久数据或可序列化附件前先调用 `tx.watch(pos, 2)`。回滚可能重新创建方块实体，之后应按位置重新查询。常规方块、元数据、扩展状态、世界级方块实体替换和快照恢复自动记录。
- 最外层提交时先处理方块实体生命周期，再按位置发布方块更新，最后依登记顺序执行显式通知、计划刻、延迟方块变化、方块事件、音效、掉落、经验球、点燃的 TNT 和 `afterCommit` 回调。显式邻居通知保留重复调用和排除方向。存档读入已有计划刻沿用原版路径。
- `afterRollback` 按登记逆序执行。事务内原版物品放置保留放置事件与手持物恢复。直接写方块不会合成玩家放置事件。
- 事务不跨 tick，不隔离读取。原版移除逻辑、光照和能力缓存失效可能即时执行。直接写区块、其他实体、异步操作、自发网络包和文件写入需由 Mod 管理。最外层提交开始发布后，回调抛错无法撤回已经发布的效果。

## 交互、挖掘与放置

- `PlayerInteractEvent` 提供 `getPos()`、`getFace()`、`getSide()`、`getItemStack()` 和 `getHand()`。R196 只有主手，空手时物品可为 `null`。没有命中面时 `getFace()` 可为 `null`。空击事件只在客户端发出。
- `LeftClickBlock.getAction()` 区分 `START`、`CLIENT_HOLD`、`STOP` 和 `ABORT`。瞬间破坏无需等待完成包。创造模式直接破坏方块，阻止该操作需要取消事件。原版和扩展高度世界共用挖掘判定。
- 左右键方块事件可分别设置 `setUseBlock` 和 `setUseItem`。`TriState.FALSE` 禁止对应操作，`DEFAULT` 交给原版。右键的 `setUseBlock(TRUE)` 允许潜行持物时激活方块。R196 的物品使用仍须有实际物品，并受网络包允许的动作范围限制。
- 右键方块和实体交互取消时，默认 `InteractionResult.PASS` 允许继续尝试物品。已自行处理时设置 `SUCCESS`，要阻止后续操作时设置 `FAIL`。R196 用动作位掩码表示结果，物品阶段结束后没有副手回退。
- `PlayerEvent.BreakSpeed` 修改原版除以 512 前的速度。取消后进度为零。`HarvestCheck` 修改服务端采收资格。`BreakBlockEvent` 同时覆盖客户端预测和服务端破坏。仅在服务端取消且需要修正客户端时，显式调用 `setNotifyClient(true)`。
- 服务端执行物品的方块交互或原版放置时，按首次写入顺序记录每格原状态。只有一格改变时发出 `BlockEvent.EntityPlaceEvent`，多格改变时只发出一次 `EntityMultiPlaceEvent`。通过 `getReplacedBlockSnapshots()` 读取有序快照。门、床和自定义多格物品走同一流程。流体桶沿用流体交互流程。
- 监听器可从 `getBlockSnapshot().getState()` 读取旧状态，从 `getCurrentState()` 读取世界中的暂存状态，玩家手中显示使用前的物品。事件通过后提交消耗、邻居通知、掉落和放置音效。取消后逆序恢复并同步客户端。事务覆盖同一世界内同步执行的 `World.setBlock`、`setBlockMetadataWithNotify` 和扩展状态写入。直接改区块存储、异步修改和 Mod 自行发送的消息不在回滚范围内。
- `BlockSnapshot.create(world, pos, flags)` 保存维度、完整方块状态、更新标志和方块实体 NBT。`getTag()` 返回副本。`restore()` 使用原标志，`restore(flags)` 使用指定标志，`restoreToLocation(world, pos, flags)` 允许异地恢复。单独恢复方块实体时目标方块类型须匹配。
- `ToolUseContext.tryModifyBlock(action, wear)` 支持跨方块类型替换。通过 `BlockToolModificationEvent.setFinalState` 指定结果，取消事件可阻止原版回退。模拟查询通过 `isSimulated()` 区分。打火石和火焰弹使用 `FIRESTARTER_LIGHT`，锄和鹤嘴锄使用 `HOE_DIG`，铲和剪刀分别使用 `SHOVEL_DOUSE` 和 `SHEARS_TRIM`。未提供替换结果时继续原版交互。

## 物品、经验与生长

- `ItemTossEvent.getPlayer()` 获取玩家，`getEntity()` 获取实际将生成的 `EntityItem`。事件覆盖快捷键、背包拖出、槽位丢弃和创造模式丢弃。**取消会阻止生成掉落实体，已扣除的物品不会自动返还。** 死亡掉落和合成余物不属于主动丢弃。
- `ItemEntityPickupEvent.Pre.setCanPickup(TriState)` 可拒绝、沿用原判定或越过拾取延迟。背包仍需能接收物品。实际转入物品后触发 `Post`，可比较 `getOriginalStack()` 和 `getCurrentStack()`。
- `PlayerEvent.ItemSmeltedEvent.getAmountRemoved()` 返回本次从输出槽取出的数量。
- `PlayerXpEvent.PickupXp` 控制经验球拾取。`XpChange` 处理正负经验值，跨级时再触发 `LevelChange`。R196 从总经验推算等级，改变等级差时保留拟到达等级内的进度，并限制在新等级范围内。取消任一变更会跳过整次经验修改。取消扣费不会自动撤销附魔等调用方的其他操作。
- `CropGrowEvent.Pre.setResult` 可选 `DEFAULT`、`GROW`、`DO_NOT_GROW`，覆盖普通作物、瓜茎、甘蔗及仙人掌。它控制生长随机判定，光照、空间、病害等原版条件仍然生效。成功改变生长状态或生成新方块后触发 `Post`。

## 战斗事件

### 伤害顺序

一次攻击使用一个 `DamageContainer`。监听器触发嵌套攻击时，内层攻击有自己的容器，返回后外层继续使用原容器。

1. `EntityInvulnerabilityCheckEvent` 在 R196 基础实体的免疫判定中触发。用 `getOriginalInvulnerability()` 读取原判定，`setInvulnerable(boolean)` 改写结果。死亡、登录保护、创造模式及子类额外限制仍由各自入口处理。
2. `LivingIncomingDamageEvent` 在生物通过初始免疫检查后触发。可取消攻击、修改伤害、设置无敌帧或按阶段注册减伤修改器。
3. R196 在伤害计算前执行普通击退。若需阻止这次击退，可在 Incoming 阶段调用 `getContainer().setShouldCauseSideEffects(false)`。无敌期内较弱的攻击不会扣血，较强的攻击按差额处理并保留剩余无敌时间。
4. 玩家举起武器格挡时触发 `LivingShieldBlockEvent`。可修改格挡量、禁用格挡或设置耐久损耗。负值采用 BlocksAttacks 的磨损公式，无该组件时沿用 R196 工具损耗。零值免除磨损。格挡后的装备磨损会触发可取消的 `ArmorHurtEvent`，槽位 0 到 3 对应脚、腿、胸、头。
5. `LivingDamageEvent.Pre` 在防御结算后、消耗吸收生命前触发。用 `setNewDamage(float)` 修改本次准备施加的伤害。此时护甲耐久已经结算。
6. 吸收后仍致死且主手有死亡保护时，服务端在扣除物品前发布 `LivingUseTotemEvent`。取消该事件或替换主手物品会放弃保护，仍可由 `LivingDeathEvent` 取消死亡。成功触发保护时跳过死亡事件。
7. `LivingDamageEvent.Post` 在写入生命值后提供独立快照。`getOriginalDamage()` 是原始输入，`getInflictedDamage()` 是 Pre 后、吸收前的值，`getHealthDamage()` 是本次实际损失的生命。完全吸收时生命损失为零。还可查询格挡量、格挡物品损耗、无敌时间和各阶段减伤量。

### 修改减伤

`addReductionModifier` 的输入和返回值都是减掉的生命点数。同一阶段的多个修改器按注册顺序执行。下面的监听器将本次护甲提供的减伤减半，并在可以刷新受击保护时设置 12 tick 的保护时间。

```java
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class CombatHooks {
    public static void register() {
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            event.addReductionModifier(Reduction.ARMOR, (hit, reduction) -> reduction * 0.5F);
            event.setInvulnerabilityTicks(12);
        });
    }
}
```

| 阶段 | R196 对应机制 |
| --- | --- |
| `INVULNERABILITY` | 无敌期内更强攻击扣除的上次伤害 |
| `INNATE_RESISTANCE` | R196 独立结算的天生防御，保留该项以支持单独调整 |
| `ARMOR` | 装备本身的防御 |
| `ENCHANTMENTS` | 含附魔防御与普通护甲防御的差额 |
| `MOB_EFFECTS` | 药水效果提供的防御 |
| `ABSORPTION` | 吸收生命抵消的伤害 |

R196 合并计算防御，再扣除穿透。FishHighway 将穿透优先分配给普通护甲，再依次分配给附魔、药水效果和天生防御。玩家完全防住攻击的随机判定和防御阶段的最低伤害规则仍由 R196 执行，因此各项防御点数之和可能超过实际减掉的生命点数。绝对伤害跳过原版防御阶段。

### 击退

`LivingKnockBackEvent` 可取消一次击退，或修改 `strength`、`ratioX` 和 `ratioZ`。方向向量从受击者指向攻击来源，实际水平移动方向相反。零向量和零力度会阻止本次位移。普通击退的两个重载共用一个事件。冲刺、附魔或箭矢额外施加的速度单独触发，因此同一次攻击可能有多次击退事件。

## 玩家追踪实体

`PlayerEvent.StartTracking` 在服务端将实体的初始数据发给观察者后触发。`PlayerEvent.StopTracking` 覆盖离开追踪范围、移除观察者和销毁追踪条目。重复检查同一追踪关系不会重复发事件。用 `getEntity()` 获取观察者 `ServerPlayer`，用 `getTarget()` 获取被追踪的实体。扩展高度世界仍需先确认客户端已接收对应区块。

## 伤害类型数据

`DamageType.DIRECT_CODEC` 读取定义，`DamageType.CODEC` 读取注册表引用。仅提供 `message_id` 时，`exhaustion` 默认为 0，`scaling` 默认为 `when_caused_by_living_non_player`，`effects` 默认为 `hurt`，`death_message_type` 默认为 `default`。内置定义显式填写这些字段。MITE 专有伤害沿用 0.3 的消耗值。R196 的难度、音效和死亡消息仍由宿主处理。`in_fire` 和 `lava` 保留在 `bypasses_armor`，与 R196 的 `isUnblockable()` 一致。
