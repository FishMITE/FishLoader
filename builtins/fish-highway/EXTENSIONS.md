# FishHighway 游戏对象扩展

开发环境和运行时都给游戏类注入 `net.neoforged.neoforge.common.extensions` 下的接口。Mod 在方块或物品子类上覆写行为，调用者通过世界中的实际状态或堆栈查询。

| 对象 | 扩展 | 游戏调用点 |
| --- | --- | --- |
| Block、BlockState | IBlockExtension、IBlockStateExtension | 植物支撑、肥力、摩擦、攀爬、脚步声、发光、火焰、活塞、采收、爆炸、模型和选取 |
| TileEntity | IBlockEntityExtension | 区块加载与卸载、更新包、模型刷新、能力失效、持久数据 |
| Item、ItemStack | IItemExtension、IItemStackExtension | 使用优先级、攻击、挥手、丢弃、合成剩余物、堆叠、耐久、附魔、掉落物 |
| Entity、EntityLivingBase | IEntityExtension、ILivingEntityExtension | 进入和离开世界、持久数据、掉落捕获、流体接触与移动、踩踏、伤害 |
| EntityPlayer | IPlayerExtension | 采收工具判定、距离、飞行权限和假玩家识别 |
| ServerPlayer | ServerPlayerExtension | 打开菜单、施加和移除诅咒 |

## 方块

`canSustainPlant` 由下方方块回答，返回 `TriState.DEFAULT` 时继续执行植物的 `isLegalOn`。植物自身的光照要求仍然有效。自定义发光方块同时覆写 `getLightEmission` 和 `hasDynamicLightEmission`，后者返回 true 时，元数据或扩展状态改变也会触发光照传播。R196 火焰查询没有提供方向时，传入的面为 null。

`canHarvestBlock` 的默认值来自玩家的 `hasCorrectToolForDrops`。之后 `PlayerEvent.HarvestCheck` 可以改变结果。`onDestroyedByPlayer` 负责实际移除，返回 false 时不生成采收掉落。`canDropFromExplosion` 控制爆炸掉落，`onBlockExploded` 默认清空位置并调用旧版爆炸回调。

### 寻路、采掘和交互

| 方块方法 | R196 中的行为 |
| --- | --- |
| `getBlockPathType` | 对实体占用区域的每一格判断。返回 null 沿用原版规则，`PathType.OPEN` 放行当前格，`BLOCKED` 拦截。水、岩浆、栅栏、活板门和仙人掌沿用 R196 的通行结果。 |
| `getAdjacentBlockPathType` | 通行检查通过后检查水平外围的已加载方块。返回 original 或 null 保持原值，首个不同结果生效。 |
| `getExpDrop` | 玩家成功采收时按破坏前的状态查询，包括精准采集。负值沿用原版掉落经验，0 禁止原版经验，正数替换该次采收的经验总量。创造模式和采收失败不会触发。 |
| `getEnchantPowerBonus` | 只统计附魔台可见的候选格，书架默认 1，其他方块默认 0。所有有限加成求和后向零取整，最低为 0。 |
| `getRespawnPosition` | 验证已记录的重生点时返回目标坐标。方块负责选择安全位置。返回 null 或越界时继续原版床和强制重生检查。 |
| `shouldCheckWeakPower` | 默认使用普通实体方块判断。返回 true 时查询邻居输入，否则读取方块自身的弱充能输出。 |
| `canConnectRedstone` | 控制红石线连接，使用 R196 的水平方向编号，垂直查询为 -1。红石线及中继器保留专有规则。 |

### 面剔除和外观

被绘制的方块通过 `supportsExternalFaceHiding` 允许额外剔除。相邻方块的 `hidesNeighborFace` 接收朝向被绘制方块的面，返回 true 隐藏该面，false 继续原版判断。

`getAppearance` 只改变外观，不改世界状态。面纹理查询提供方向和相邻方块，整模型查询的方向、查询状态和查询位置为空。随后使用外观方块的 `getModelState` 选择模型。

### 活塞与方块实体搬运

活塞以维度实际高度为边界，按 R196 的线性推动规则最多移动 12 格。普通方块的扩展属性随推动和黏性回拉一起移动。移动途中的存档以注册名和属性名保存方块状态，落地时恢复属性。推力反应沿用 R196 的整数值，0 允许移动，1 允许推毁，2 禁止推动。

方块实体默认禁止搬运。允许移动的方块需要注册有效的方块实体类型，返回推力反应 0，并在方块类中覆盖以下方法。

```java
@Override
public boolean canMoveBlockEntity(BlockState state, World world, BlockPos pos) {
    return true;
}
```

只应对能够从 NBT 在新位置完整重建的方块开放。多方块结构、正在被玩家使用的容器和依赖外部网络的机器应在此检查自身约束。服务端在推动链检查期间复制持久化数据，从源位置移除旧实例时跳过破坏掉落。落地时改写坐标并在方块添加回调前恢复实例。客户端接收显示状态、朝向、动作和进度，搬运过程不会传输容器内容、附件或其他私有 NBT。

## 方块实体

`getPersistentData()` 的内容随实体或方块实体保存到 `NeoForgeData`。普通方块实体更新包会剔除这个字段和附件。需要同步的展示值应通过明确的更新数据传递。扩展维度仍按列协议的展示白名单同步。

客户端读取方块实体的 `getModelData()` 后，方块可以在 `getModelState` 里按面选择已注册的模型状态。使用同一个静态 `ModelProperty<T>` 实例读写属性，属性值改变后调用 `requestModelDataUpdate()`。展示状态不会写回世界。

## 物品和掉落

右键方块事件允许使用物品后，先调用 `onItemUseFirst`。返回 `PASS` 继续方块激活和常规物品使用，`SUCCESS` 消耗这次操作，`DENY` 拒绝并校正客户端。R196 只有主手。丢弃键在扣除物品之前检查 `onDroppedByPlayer`。

`onEntityItemUpdate` 返回 true 可接管本刻。默认掉落寿命读取 `mite:shelf_life`，未配置时为 6000 刻。R196 玩家丢弃时设置的负年龄、神器和比赛规则仍有效。年龄另存为 32 位整数，过期事件可追加寿命。

实体的 `captureDrops` 可以嵌套。保存和恢复调用者的集合，避免拦截后续掉落。

```java
var drops = new java.util.ArrayList<EntityItem>();
var previous = entity.captureDrops(drops);
try {
    entity.dropItemStack(stack);
} finally {
    entity.captureDrops(previous);
}
```

死亡掉落先经过战利品修改器和 `LivingDropsEvent`，再交给外层集合。未设置外层集合时由世界生成掉落实体。

## 工具改块

在自定义方块上覆写 `getToolModifiedState`。例如下面的方块可被打火石或火焰弹点燃后变成另一种方块。调用者负责写入世界和扣除耐久，查询时只需要计算目标状态。

```java
@Override
public BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                       ItemAbility action, boolean simulate) {
    if (action == ItemAbilities.FIRESTARTER_LIGHT) {
        return BlockState.of(Block.pumpkinLantern, 0);
    }
    return super.getToolModifiedState(state, context, action, simulate);
}
```

自定义工具可以在 `canPerformAction` 中声明能力，随后在 `useOn` 中返回 `context.tryModifyBlock(action, wear)`。每个上下文只能尝试一次。需要预览效果时调用 `state.getToolModifiedState(context, action, true)`，监听器可通过 `isSimulated()` 识别预览。多格放置与取消规则见[世界事件](WORLD_EVENTS.md#交互挖掘与放置)。

## 菜单切换与客户端渲染

菜单提供者可以覆盖 `shouldTriggerClientSideContainerClosingOnOpen()`。默认返回 true，向客户端发关闭包。返回 false 时，服务端仍执行旧容器的关闭回调，客户端直接切换到新界面，避免鼠标回中。新菜单创建、权限和附加数据校验都在关闭原菜单之前完成。

在客户端的 `RegisterClientExtensionsEvent` 注册扩展。

- 物品的 `applyCustomHandTransform` 在当前 GL 模型矩阵上执行。返回 true 采用自定义变换，返回 false 时应保持矩阵不变。第三人称的 `getArmPose` 在原版骨骼计算后应用。盔甲槽从靴子 0 到头盔 3，底层与覆盖层分别使用染色索引 0 和 1。掉落实体使用独立的浮动与随机散布开关。
- 方块的 `playHitSound`、`playBreakSound` 返回 true 表示已播放自定义音效。流体可以替换覆盖纹理，或在 `extractOverlay` 中完成绘制并返回 true。流体雾色先计算，视点所在方块随后可调整颜色。
- 药水效果可分别控制背包图标、文字和 HUD。只有已注册客户端扩展的效果会进入 R196 新增的右上角图标区。自定义绘制返回 true 时跳过对应的默认绘制。

### 资源包模型

使用 `RegisterBlockModelsEvent.register(block)` 或 `registerItem(item)` 绑定资源。方块使用 `blockstates/<id>.json`，物品使用 `items/<id>.json`，两者引用 `models/` 下的模型。方块物品与世界方块共用方块图集。普通物品用 `item/generated` 或 `item/handheld`，从 `layer0` 连续编号。背包、手持和掉落物按层取色。物品定义支持 `minecraft:composite` 的有序 `models`。

方块支持单模型 variants，或用 multipart 的 when、AND、OR、属性值并集与取反组合多个 apply。状态可按 X、Y 轴做四分之一圈旋转。下面的模型把两块几何组合到一起，背包中仅绘制底座。

```json
{
  "loader": "neoforge:composite",
  "children": {
    "base": "example:block/base",
    "cap": {
      "elements": [{
        "from": [4, 8, 4], "to": [12, 10, 12],
        "faces": {"up": {"texture": "example:block/cap", "uv": [0, 0, 16, 16], "tintindex": 0}}
      }]
    }
  },
  "item_render_order": ["base"]
}
```

自定义加载器注册到 `NeoForgeClientRegistries.UNBAKED_MODEL_LOADER`。新的 `ModelEvent.Loader.read` 返回 `ModelEvent.Model`，其中纹理列表在拼图前确定。方块的 Geometry 依据 BlockState、ModelData 和背包标志生成四边形。顶点和 UV 使用 0 到 16 的模型单位，从外面看按逆时针排列。纹理索引从 0 开始，剔除方向采用 R196 面序，-1 表示不剔除。染色索引对应 `collectDynamicTintValues` 收集的颜色，-1 表示无染色。完整几何查询 `getModelState` 时面参数为空。

`ModelEvent.ModifyBakingResult` 可以替换拼好的精灵和方块几何，第 0 行为背包模型，后续行按状态索引加 1 排列。独立模型可从 `ModelEvent.getStandalone` 和 `getStandaloneGeometry` 获取。资源缺失时按注册项回退原版，重载后不会继续使用上次的精灵。

目前不解析加权随机变体、uvlock、物品 display 变换或现代物品条件分派。几何沿用 R196 的方块渲染批次和光照，未实现现代材质管线。

## 配置与语言生成

```java
var builder = new ModConfigSpec.Builder();
builder.comment("Motor settings").translation("demo.drive").push("machine.drive");
var speed = builder.comment("Motor speed").translation("demo.drive.speed")
        .defineInList("speed", () -> "low", List.of("low", "high"));
var rpm = builder.worldRestart().defineInRange("rpm", 10, 1, 20);
var spec = builder.pop(2).build();
```

路径按点分段。分组注释写入 JSON 的 `_comment`，配置界面优先显示翻译，并支持按分组、注释或路径搜索。重启策略只作用于紧随其后的值。构建时求出默认值并检查约束。通过 `getSpec()` 查询范围、列表长度和元素规则。对独立 JSON 文档调用 `isCorrect` 或 `correct` 可检查或修正声明的键，未知键保留。修正不会自动保存或发布。普通重载继续拒绝无效配置，保留上一次成功加载的值。

在 `LanguageProvider.addTranslations()` 中调用 `addConfigCategory("demo.drive", "Motor", "Edit", "Settings")` 和 `addConfigValue(speed, "Speed")` 可生成标题、按钮和提示。独立数据生成使用 Identifier、ResourceKey、TagKey 或配置定义，游戏环境还可传入方块、物品、实体类型、药水效果和流体实例或相应的 Supplier。

## 群系刷怪成本

在 `data/demo/fish/biome_modifier/herd.json` 写入以下规则。

```json
{
  "type": "fish:add_spawn_costs",
  "biomes": "#minecraft:is_overworld",
  "entity_types": ["minecraft:cow", "minecraft:pig"],
  "spawn_cost": {"charge": 1.0, "energy_budget": 0.75}
}
```

选择器支持单个 ID、标签及列表。对应的数据生成接口为 `ModifierData.addSpawnCosts("#minecraft:is_overworld", 1.0, 0.75, "minecraft:cow", "minecraft:pig")`。移除规则使用 `fish:remove_spawn_costs`，省略 `spawn_cost`，在 ADD 阶段结束后执行。两种规则也接受 `neoforge` 命名空间。费用和预算都必须是有限非负数。

敌对和和平生物自然刷怪通过原版位置检查后，按每个已加载非持久生物所在群系取其 charge，除以方块坐标间的三维距离后求和，再乘以候选生物的 charge。结果超过候选位置的预算则拒绝生成。有正费用的两个生物不能占用同一格。修改器随数据重载生效。该判断不拦截刷怪笼、命令、世界初次生成或直接插入实体。可用 `BiomeModifiers.checkSpawnCosts(mob)` 查询。

## GameTest

`ExtendedGameTestHelper` 的序列在执行相应步骤时计算并保存值。`thenWaitUntil` 只重试 GameTest 断言，带延迟的重载要求条件恰好在指定 tick 首次满足。后续延迟从上一步实际完成时算起。

```java
var player = h.makeTickingMockServerPlayerInCorner(EnumGameType.SURVIVAL);
h.startSequence(() -> player)
        .thenWaitUntil(p -> h.assertTrue(p.ticksExisted >= 2, "Player must tick"))
        .thenMap(p -> p.ticksExisted)
        .thenIdle(2)
        .thenExecute(t -> h.assertValueEqual(player.ticksExisted, t + 2, "Tick delta"))
        .thenSucceed();
```

测试玩家由当前用例逐 tick 驱动，结束时清理，不进入在线玩家列表。可用 `getOutboundPackets` 检查本地发包。方块交互使用模板相对坐标，`useBlock` 允许激活方块，`useOn` 只允许物品动作，`breakBlock` 走服务端采掘逻辑。红石脉冲目标必须为空气。
