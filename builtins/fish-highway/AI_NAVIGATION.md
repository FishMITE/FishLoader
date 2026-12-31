# 第三方生物 AI 与导航（AI0–AI7）

## AI0 审计和接入方式

对照本地 NeoForge 26.4.x 的 `projects/neoforge/src/main/java/net/minecraft/world`。R196 原版生物继续使用 `getNavigator()` 和自己的任务、移动助手。`PathClearance` 仍负责把 Mod 方块钩子转换为 R196 的通行码。AI5 迁移后已删除对旧版路径写入的 Mixin 监控。

| Mod 需要的能力 | 接入方法 |
| --- | --- |
| 单独做路线查询 | 创建 `PathFinder` 和评估器 |
| 已有 R196 实体只切换导航 | 实现 `PathNavigation.Owner`，见下方 Scout 示例 |
| 新增带目标、导航和控制器的生物 | 继承 `net.minecraft.world.entity.Mob` 或 `PathfinderMob` |
| 使用 Brain、工作点和日程 | 继承 `PathfinderMob`，实现 `Brain.Owner<T>`，参见 AI7 |

`Mob` 自己运行 AI Tick。`PathNavigation.Owner` 和 `Brain.Owner` 的宿主注入只在调用 R196 的 `EntityLiving.updateAITasks` 时执行。继承 `Mob` 的实体无需手动调用控制器或 Brain 的 tick。

## 最小接入

```java
import net.minecraft.EntityCreature;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.PathType;

public class Scout extends EntityCreature implements PathNavigation.Owner {
    private final GroundPathNavigation navigation;

    public Scout(World world) {
        super(world);
        navigation = new GroundPathNavigation(this, world);
        setPathfindingMalus(PathType.WATER, -1.0F);
    }

    @Override public GroundPathNavigation getNavigation() { return navigation; }
    @Override protected boolean isAIEnabled() { return true; }

    public boolean goTo(BlockPos destination) {
        var path = navigation.createPath(destination, 0);
        return path != null && path.canReach() && navigation.moveTo(path, 1.0);
    }
}
```

在服务端世界线程上调用。每个实体在当前世界持有自己的导航实例。实体如原地切换世界，应重建导航。在 `EntityLiving.updateAITasks` 内，Highway 于 `EntityMoveHelper.onUpdateMoveHelper` 前调用一次导航的 `tick()`。覆写该流程时要保留父类调用，避免手动重复推进。

## AI1 搜索

`net.minecraft.world.level.pathfinder` 提供 `PathFinder`、`BinaryHeap`、`Node`、`Target` 和 `Path`。搜索保留 26.4 的加权启发式、多目标、曼哈顿到达范围、距离与访问数预算。空目标集合返回 null。预算耗尽或目标不可达时可以返回部分路径。检查 `canReach()` 再决定是否接受，使用 `getTarget()` 取得选中的目标。

```java
var finder = new PathFinder(new WalkNodeEvaluator(), 512);
finder.setCaptureDebug(() -> true);
var region = new PathNavigationRegion(world, origin.offset(-32, -32, -32), origin.offset(32, 32, 32));
var path = finder.findPath(region, mob, targets, 24.0F, 1, 1.0F);
```

`targets` 为 `Set<BlockPos>`。同一个搜索器及评估器不能并发复用。调试数据通过 `Path.debugData()` 和 `Path.DEBUG_STREAM_CODEC` 访问，编解码器使用 Highway 的 `StreamCodec.IO`。没有接入现代客户端调试订阅协议。

## AI2 节点评估

保留 26.4 的 27 个 `PathType`、默认代价和 `minecraft:pathfinding/*` 标签入口。负值禁止通行，正值增加路径代价。Mod 方块可通过 `getBlockPathType` 和 `getAdjacentBlockPathType` 返回类型。原生方块另按 R196 的门、栅栏、轨道、树叶、仙人掌等分类。旧枚举 `TRAPDOOR`、`DAMAGE_CACTUS` 对应的新名字为 `DROP_DOWN`、`DAMAGING`，旧通行码转换仅保留在 `PathClearance`。

区域读取检查已加载区块和维度高度。节点按 `BlockPos.asLong` 索引。方块钩子可以依赖实体，类型缓存按搜索隔离。两栖评估的临时代价在评估器内部生效。噪声维度使用生成器的海平面，未提供海平面的生成器和 R196 原生世界使用 63。

## AI3 导航

| 导航 | 评估器 | 用途 |
| --- | --- | --- |
| GroundPathNavigation | WalkNodeEvaluator | 地面、跳台、跌落、门、避阳 |
| WallClimberNavigation | WalkNodeEvaluator | 地面路径与攀爬目标回退 |
| FlyingPathNavigation | FlyNodeEvaluator | 三维飞行路线 |
| WaterBoundPathNavigation | SwimNodeEvaluator | 水中路线，可覆写 Owner.allowBreaching() |
| AmphibiousPathNavigation | AmphibiousNodeEvaluator | 水陆切换 |

可用 `shouldRecomputePath(pos)` 判断方块变化是否影响当前路径，再调用 `recomputePath()`。本阶段未接入全世界方块变更广播。导航保留延迟重算、路径推进、卡住检查和超时停止。

R196 使用自身的碰撞箱、射线策略及流体标签，不具备完整的现代 VoxelShape 和流体扩展语义。单独接入导航时，默认将下一个目标传给 R196 的移动助手。`Mob` 则将目标交给 `getMoveControl()`。攀墙的附着和物理能力由 Mod 生物提供。

## AI4 控制器和目标

`Mob` 继承宿主的 `EntityCreature`。服务端依次运行感知缓存重置、目标选择、普通目标、宿主 AI 回调、可选 Brain、导航、移动、视线和跳跃控制。目标选择器按实体 ID 和 tick 交替进行完整调度和高频目标更新。数值更小的优先级可抢占占用相同 Flag 的可中断目标。

```java
@Override
protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
    goalSelector.addGoal(5, new RandomStrollGoal(this, 1.0));
    goalSelector.addGoal(6, new RandomLookAroundGoal(this));
}
```

示例使用 `PathfinderMob`。构造时会调用 `createNavigation(World)`、`createBodyControl()` 和服务端的 `registerGoals()`，这些方法不能依赖子类构造器稍后才赋值的字段。目标只使用现代 `goalSelector`、`targetSelector`，无需再向原生 tasks 注册。

飞行生物可覆盖 `createNavigation` 返回 `FlyingPathNavigation`，在构造器中设置 `moveControl = new FlyingMoveControl<>(this, 20, true)`。水生生物可组合 `WaterBoundPathNavigation`、`SmoothSwimmingMoveControl` 和 `SmoothSwimmingLookControl`。R196 没有独立的现代飞行速度属性，默认使用移动速度，可覆盖 `getFlyingSpeed()`。垂直输入、重力及阻尼由宿主运动接口衔接，未复刻现代物理引擎。

## AI5 Brain 和记忆

`MoveToTargetSink` 需要现代 `Mob`，`MemoryModuleType.PATH` 的值为 `net.minecraft.world.level.pathfinder.Path`，`PositionTracker.currentPosition()` 返回 `net.minecraft.world.phys.Vec3`。迁移旧 Mod 时一起更换这三处。导航被新目标接管时，行为退出并清除自己的 PATH 记忆，保留新的路线。目标与 Brain 不应同时持续写入移动意图。

`RandomStroll.stroll/fly/swim`、`SetWalkTargetAwayFrom` 和移动失败后的候选点查询使用现代选点工具。传感器可通过 `SensorType` 添加，包含附近实体、玩家、伤害、成年实体、床、物品和水中状态。自定义 `MobSensor` 依赖 `NEAREST_LIVING_ENTITIES` 的结果，记得同时添加对应传感器。行为和传感器可能保留重试时间和目标等状态，必须为每个 Brain 单独创建实例。

## AI6 POI

通过 `DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, modId)` 注册 `PoiType(matchingStates, maxTickets, validRange)`。匹配精确的 BlockState，同一状态不能重复注册。`PoiTypes` 提供全部站点键并内置注册 `HOME`（床头 `meta 8..15`）和 `NETHER_PORTAL`（传送门 `meta 0..15`），内置 `data/minecraft/tags/point_of_interest_type/village.json` 包含 `minecraft:home`。床传感器和最近住处行为查找 `PoiTypes.HOME`，未引入原版现代村民内容。

`AcquirePoi` 按距离筛选 48 格内有空位的候选点，每批最多 5 个，使用多目标寻路并对失败点退避。取得票据后写入 GlobalPos 记忆。可选事件使用 R196 的 `EnumEntityState`。`SetWalkTargetFromBlockMemory` 产生行走请求，`ValidateNearbyPoi` 在同维度 16 格内检查站点是否仍匹配。没有移植村民专用的床占用判定。

POI 的空余票据随区块保存，记忆随实体保存。票据按数量管理，不绑定实体 UUID。Mod 自己决定在放弃站点或实体死亡时释放哪些记忆的票据。仅对已认领的站点调用一次 `releasePoi(JOB_SITE)`，成功后清除相应记忆。目标维度或区块未加载时返回 false，保留记忆等待重试。单纯清除记忆不会释放票据。

把类型 ID 加到 `data/minecraft/tags/point_of_interest_type/village.json` 后，至少有一个票据已占用的站点可作为村庄中心。`sectionsToVillage` 按需在已加载区段中查询切比雪夫距离，范围为 0 到 6，超出范围返回 7。R196 不提供现代 POI 区域存储与后台距离传播服务。查询不会主动加载离线区块。

## AI7 可运行示例

- [ModAiHostTest](src/worldgenHost/java/example/ModAiHostTest.java) 中的 Worker 展示工作点认领、移动、有效性检查以及目标抢占。注册和标签位于 [WorldServerRoundTripTest](src/worldgenHost/java/example/WorldServerRoundTripTest.java) 和 [village.json](src/worldgenHost/resources/data/minecraft/tags/point_of_interest_type/village.json)。
- [BrainHostTest](src/worldgenHost/java/example/BrainHostTest.java) 中的 Fighter 展示伤害感知、追击、攻击冷却、路径接管和重读 NBT。
- [NavigationHostTest](src/worldgenHost/java/example/NavigationHostTest.java) 展示只接入导航的 Walker，以及四类评估器和路径调试编解码。

从仓库根目录运行 `bash gradlew --offline :builtins:fish-highway:worldgenRoundTrip`，服务端将在建档和重开时执行这些示例。
