# FishHighway 游戏对象扩展

世界的环境属性、时间轴、镜头插值及 R196 消费范围见[环境属性](ENVIRONMENT_ATTRIBUTES.md)。

状态效果的注册、实体生命周期、存档、同步与酿造边界见 [状态效果使用方式与审计](MOB_EFFECT_AUDIT.md)。

开发环境和运行时都给游戏类注入 `net.neoforged.neoforge.common.extensions` 下的接口。Mod 在方块或物品子类上覆写行为，调用者通过世界中的实际状态或堆栈查询。

| 对象 | 扩展 | 游戏调用点 |
| --- | --- | --- |
| World、WorldServer、WorldClient | ILevelExtension | [环境属性、时间轴与时钟](ENVIRONMENT_ATTRIBUTES.md) |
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

第三方生物启用现代导航和设置寻路代价的示例见 [AI_NAVIGATION.md](AI_NAVIGATION.md)。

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

[世界事务](WORLD_EVENTS.md#世界事务)支持嵌套提交和局部回滚。已加载的方块实体实例被移除或替换时调用 `onRemoved()`，区块卸载走 `onChunkUnloaded()`。事务内暂存的实例在最终保留时才调用 `onLoad()`。回滚重建实例时，旧实例收到移除回调，恢复实例收到加载回调。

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

### 附魔和修复

`IItemExtension.getEnchantmentLevel` 接收存储等级，允许在存储等级为零时提供临时效果。原版附魔随后经过 `GetEnchantmentLevelEvent`。数据附魔需要匹配支持的物品，生效等级受定义上限约束。`stack.getAllEnchantments(lookup)` 汇总两个来源，普通查询不会把临时效果写入 NBT 或组件。覆写查询时直接使用传入的存储等级，避免递归查询同一个附魔。

`applyEnchantments` 返回要写入的等级，返回零拒绝本次升级。原版物品追加、附魔台、铁砧升级和数据附魔的 `apply` 都会调用对应重载。原版附魔书的存储标签和迁移用的 `setDataEnchantments` 保留直接写入语义。预览可能反复执行，回调应避免修改输入和扣除资源。

工作台和铁砧合并修复时，两件物品都要允许 `isCombineRepairable`。输出以左侧物品为基础，右侧贡献自身剩余耐久。工作台保留左侧组件补丁。材料修复通过 `getRepairItem(stack)`、`getMaterialForRepairs(stack)` 和 `getRepairCost(stack)` 查询，普通修复成本必须介于 1 和最大耐久之间。锁链甲保留 R196 专有的材料换算。

### 背包、实体交互和流体

- `clientInventoryTick` 在客户端背包更新后执行，槽号按主背包、护甲排列。只有当前快捷栏槽的 `selected` 为真。持久修改应由服务端执行。
- `canFitInsideContainerItems` 控制向 `ItemAccessItemHandler` 插入物品，不限制从已有容器取出物品。`isNotReplaceableByPickAction` 保护创造模式选取时的目标槽，仍可选中已有物品。
- `onEntityInteract` 在射线命中并通过距离检查后运行。`PASS` 继续原版交互和剪取，`SUCCESS` 消耗操作，`DENY` 取消操作。末影人通过头部装备的 `isGazeDisguise` 判断凝视伪装。
- 掉落物合并要求抛出者和组件补丁一致，双方的 `canMergeEntities` 均同意，且通过 R196 原有的堆叠限制。
- 原版水流和自定义流体都查询 `isPushedByFluid` 与 `getFluidMotionScale`。入水和浸没灭火查询 `canFluidExtinguish`。骑手进入溺水判定时，服务端询问坐骑的 `dismountsUnderFluid(fluid, rider)`，默认仅生物坐骑在水或可溺水流体中让骑手下马。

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

客户端从启用的资源包自动发现普通模型。方块状态按包优先级逐状态合并，物品定义使用最高优先级文件。方块使用 `blockstates/<id>.json`，物品使用 `items/<id>.json`，两者引用 `models/` 下的模型。方块物品与世界方块共用方块图集。普通物品用 `item/generated` 或 `item/handheld`，从 `layer0` 连续编号。背包、手持和掉落物按层取色。物品定义支持 `minecraft:composite` 的有序 `models`。

方块的 `variants` 值和 `multipart` 的 `apply` 都接受单模型或带正整数 `weight` 的模型数组。按方块坐标和部件顺序稳定选取，权重默认 1。`when` 支持 AND、OR、属性值并集与取反。X、Y 可按 90 度旋转，`uvlock` 锁定世界方向的纹理。下面的模型把两块几何组合到一起，背包中仅绘制底座。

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

`ModelEvent.ModifyBakingResult` 可以替换拼好的精灵和方块或物品几何，第 0 行为背包模型，后续行按状态索引加 1 排列。独立模型可从 `ModelEvent.getStandalone` 和 `getStandaloneGeometry` 获取。资源缺失时按注册项回退原版，重载后不会继续使用上次的精灵。

### 物品选择与显示

`items/<id>.json` 的 `model` 是一棵选择树。重载时收集所有运行时分支的纹理并烘焙几何。绘制时只访问选中的分支。示例在损耗至少一半时换用破损模型。

```json
{
  "model": {
    "type": "minecraft:range_dispatch",
    "property": "minecraft:damage",
    "entries": [
      {"threshold": 0.5, "model": {"type": "minecraft:model", "model": "example:item/worn"}}
    ],
    "fallback": {"type": "minecraft:model", "model": "example:item/new"}
  }
}
```

- `condition` 使用 `on_true` 和 `on_false`。布尔属性有 `damaged`、`enchanted`、`using_item`、`selected`、`has_component`。
- `select` 的 `cases` 接受单值或数组 `when`，可按 `display_context` 或 `component` 分派。组件属性通过 `component` 字段指定注册名。
- `range_dispatch` 取不超过当前值的最大阈值，支持 `scale`。`count`、`damage`、`remaining_durability` 默认归一化，`normalize: false` 使用原始值。`use_duration` 以刻计，`pull` 使用 R196 弓实际拉力。`empty` 隐藏当前分支。`composite` 可同时绘制平面和立体部件。
- 在 `ModelEvent.RegisterStandalone` 中调用 `registerProperty(id, ctx -> ...)`，可读 `stack()`、可空的 `holder()` 和 `display()`。返回布尔、字符串或数字。`ModelEvent.getItemParts` 返回选中的精灵和几何，`getItemSprites` 返回展开的精灵列表。普通物品几何的状态为 `BlockState.AIR`。
- `models/` 文件可定义 `elements`，也可引用父模型。`display` 按显示场景继承，键为 `gui`、`ground`、`fixed`、`head`、`firstperson_righthand`、`thirdperson_righthand`。`rotation` 是 XYZ 角度，`translation` 用 1/16 格，`scale` 为三轴比例。根 `transform` 的平移用格，旋转用 XYZ 角度，默认围绕中心。物品贴图用 `item/`，方块和方块物品用 `block/`。

### 资源条件和外部几何

`neoforge:conditional` 读取 `neoforge:conditions` 数组，使用 Highway 已注册的条件类型，例如 `neoforge:mod_loaded`。重载时只解析选中的 `model` 或 `fallback`，两者支持引用或内联对象。

```json
{
  "loader": "neoforge:obj",
  "model": "example:models/item/hammer.obj",
  "flip_v": true,
  "textures": {"steel": "example:item/steel"},
  "display": {"gui": {"rotation": [25, 35, 0], "scale": [0.8, 0.8, 0.8]}}
}
```

OBJ 坐标以格为单位。`mtllib` 相对 OBJ 文件解析，`mtl_override` 可指定完整资源路径。`textures` 按材质名覆盖 `map_Kd`，缺省槽为 `texture`。支持 `groups` 筛选对象或分组、负索引、`automatic_culling` 和 `shade_quads`。法线用于确定面朝向，沿用 R196 面光照。多边形按扇形拆分，凹面请先三角化。

### 模型数据生成

在 `ModelProvider.registerModels` 中用 `ModelTemplates.CUBE_ALL.create(block, TextureMapping.cube(block), blocks.modelOutput)` 生成基础模型，用 `createWithSuffix` 生成亮起状态的模型。`items.generateFlatItem(ingot, ModelTemplates.FLAT_ITEM)` 生成铜锭模型。默认按 modId 检查注册对象，负责部分对象时覆写 `getKnownBlocks` 和 `getKnownItems`。对应的 `ItemBlock` 可自动补全。完整示例见 [ExampleData](../../src/main/test/datagen/java/example/ExampleData.java)。

铜矿两态暂用 `blocks.variants` 和 `Variant` 输出。`BlockModelGenerators.condition`、`and`、`or` 可组合条件。加权变体、多部件和复杂物品定义仍可直接提供 JSON 资源。

## 配置与语言生成

```java
var builder = new ModConfigSpec.Builder();
builder.comment("Motor settings").translation("demo.drive").push("machine.drive");
var speed = builder.comment("Motor speed").translation("demo.drive.speed")
        .defineInList("speed", () -> "low", List.of("low", "high"));
var rpm = builder.worldRestart().defineInRange("rpm", 10, 1, 20);
var spec = builder.pop(2).build();
```

路径按点分段。分组注释写入 JSON 的 `_comment`，配置界面优先显示翻译，并支持按分组、注释或路径搜索。重启策略只作用于紧随其后的值。构建时求出默认值并检查约束。通过 `getSpec()` 查询范围、列表长度和元素规则。对独立 JSON 文档调用 `isCorrect` 或 `correct` 可检查或修正声明的键，未知键保留。独立文档的修正不会自动保存或发布。已注册的文件会在读取时修正已声明的值并写回。JSON 语法错误、写入失败或超出同步上限时保留上一版运行值。

使用 `container.registerConfig(ModConfig.Type.COMMON, spec)` 注册配置。可用第三个参数指定相对路径。默认文件名为 Mod ID、连字符、类型小写和 `.json`。

| 类型 | 文件与生效时机 |
| --- | --- |
| STARTUP | 注册时从 config 读取，修改后重启游戏生效 |
| CLIENT | 仅客户端在公共初始化前加载 |
| COMMON | 客户端与服务端各自从 config 加载 |
| SERVER | 每个存档使用 serverconfig，首次创建时可从 defaultconfigs 中复制同名模板 |

运行中的文件每 10 刻检查一次，连续两次检测到相同变更后在所属逻辑线程重载。STARTUP 不监听外部修改。SERVER 登录时同步完整快照，在线更新发送变化区间，校验会话、基准版本与 CRC32C。断开连接时卸载远端值。单人世界未开放局域网时可以编辑世界配置，保存由集成服务器执行。联机客户端不能写入服务端配置。

配置文件首页搜索全部设置，进入分类后搜索和重置仅作用于该分类及下级。可通过 `IConfigScreenFactory.registerEditor(value, (parent, current, apply) -> ...)` 为指定键提供编辑页面。回调接收 JSON 草稿，调用 `apply.accept(newValue)` 只更新草稿，文件页保存时才提交。

每个语言用 `LanguageProvider(output, locale)` 单独注册，在 `addTranslations()` 中调用 `add(key, value)`。支持方块、物品、实体类型、标签和对应的 Supplier 入口。资源键使用 `addKey` 或 `addBiome`。配置标题、按钮和提示可用 `addConfigCategory("demo.drive", "Motor", "Edit", "Settings")` 和 `addConfigValue(speed, "Speed")`。字幕键也用字符串翻译，R196 尚无字幕显示。

## 群系刷怪成本

在 `data/demo/neoforge/biome_modifier/herd.json` 写入以下规则。

```json
{
  "type": "neoforge:add_spawn_costs",
  "biomes": "#minecraft:is_overworld",
  "entity_types": ["minecraft:cow", "minecraft:pig"],
  "spawn_cost": {"charge": 1.0, "energy_budget": 0.75}
}
```

数据生成时向 `NeoForgeRegistries.Keys.BIOME_MODIFIERS` 注册 `BiomeModifiers.AddSpawnCostsBiomeModifier`，传入群系和实体的 HolderSet 以及 MobSpawnSettings.MobSpawnCost。移除规则使用 `neoforge:remove_spawn_costs`，省略 `spawn_cost`，在 REMOVE 阶段执行。

注意，26.4 的两种成本修改器都会读取 `biomes`，但执行时只检查阶段。示例中的成本也会应用到主世界以外允许修改刷怪设置的群系。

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

## 渲染材质和客户端扩展

模型、元素和面都可以声明材质。面优先于元素，元素优先于模型。下例只在玻璃面开启混合，指示灯面保持全亮。

```json
{
  "render_type": "solid",
  "ambientocclusion": true,
  "elements": [{
    "from": [0, 0, 0], "to": [16, 16, 16],
    "faces": {
      "north": {"texture": "example:block/glass", "render_type": "translucent", "alpha": 0.55, "double_sided": true},
      "up": {"texture": "example:block/lamp", "light_emission": 15, "shade": false}
    }
  }]
}
```

- `render_type` 支持 `default`、`solid`、`cutout`、`cutout_mipped`、`translucent`。默认沿用方块的原版通道。镂空层的透明度阈值为 0.5，普通镂空层在世界绘制时使用最近邻缩小过滤，带 mipmap 的镂空层沿用图集过滤设置。
- `alpha` 范围为 0 到 1，小于 1 自动进入透明通道。`light_emission` 范围为 0 到 15，仅影响绘制，不改变世界光源。平滑光照开启时，`ambientocclusion` 控制顶点遮蔽与插值，`shade` 控制方向明暗。`tintindex` 从 0 开始，-1 关闭染色。
- Java 模型用 `ModelEvent.Quad` 的最后一个参数传入 `ModelEvent.RenderMaterial`。生成模型时可在纹理槽使用 `Material.withForceTranslucent(true)` 强制半透明。逐面属性直接写入模型 JSON。OBJ 的 `materials` 对象按 `usemtl` 名指定覆盖属性，优先级高于模型默认值和 MTL 的 `d`、`Tr`、`Ke`。
- 区块编译时捕获原版和 MITE Tessellator 透明遍次提交的方块图集四边形。原版水面与 Highway 透明面跨可见区块按观察空间面中心深度从远到近绘制，深度相同时按区块和面序号排序。快速与精细模式共用此路径，保留不透明深度测试，混合期间关闭深度写入。相交面不会自动切分。直接提交 OpenGL 指令、非四边形和无贴图批次仍走原显示列表，无法与捕获面逐面排序。物品按每个模型部件的观察空间深度排序。
- 图集重载以单张图集为发布单位，重载失败时恢复该图集的纹理、动画帧、材质和模型引用。独立 Mod 回调自行管理其外部副作用。模型刷新队列按世界隔离，客户端卸载世界时释放对应请求。

### 动态几何和逐帧绘制

客户端使用 `RegisterClientExtensionsEvent.registerBlock` 注册 `IClientBlockExtensions.getGeometry`。返回的几何引用当前模型的图集槽位。方块实体提供不可变的 `ModelData` 快照，液面等数据改变后调用 `requestModelDataUpdate()`。客户端在下一次世界绘制前合并同一坐标的请求，并标记周围一格重绘。区块重建时重新取数据。连续旋转等逐帧动画应通过 `DependentDeferredRegister.createBlockEntityRenderers` 注册专用渲染器，避免每帧刷新区块。

物品在 `registerItem` 中实现 `IClientItemExtensions.getCustomRenderer(stack, display)`。返回 null 使用默认路径。回调接收物品、持有者、显示场景、帧插值、世界和纹理管理器。地面和展示框的持有者可能为空，菜单中世界可能为空。回调负责替换部分的绘制和特效。实体使用 `createEntityRenderers`，玩家和生物的附加层用 `EntityRenderersEvent.AddLayers` 注册。

### 渲染事件

在游戏事件总线上订阅 `RenderEvent.Pre` 与 `RenderEvent.Post`，按 `context.stage()` 筛选。取消 Pre 将跳过本次绘制及其 Post。玩家的 PLAYER 阶段嵌套在 ENTITY 中。实体和方块实体的坐标相对渲染原点，`context` 还提供观察者、纹理、光照和方块实体模型数据。

阶段包括 WORLD、SKY、CLOUDS、OPAQUE、ENTITIES、ENTITY、PLAYER、BLOCK_ENTITY、TRANSLUCENT、HIGHLIGHT、WEATHER、HAND 和 FOG。普通绘制回调保护模型视图矩阵和 GL 属性，回调应自行配平纹理与投影矩阵栈。FOG 允许直接保留雾参数修改。`RenderEvent.Camera` 提供角度偏移，`Fov` 提供视野角，`FogColor` 接收流体与方块扩展计算后的 RGB。

### 多部件实体与刷怪分类

Highway 握手协议 11 改变了自定义非生物实体的 Packet23 生成数据，客户端和服务端须一起升级。原版生成包继续使用 R196 自己的 ID 分配规则。

- 主实体通过 `getParts()` 返回稳定顺序的部件数组，最多 255 个。主实体与各部件的 ID 必须互异。服务端开始追踪时保存 ID 快照。客户端在 `SpawnData.readSpawnData` 返回后按顺序绑定 ID，随后才将实体加入世界。两端部件数量和顺序必须一致，不能依赖客户端本地分配顺序。追踪期间保持部件对象和顺序稳定，改变结构需重新追踪。
- 客户端 `WorldClient.getEntityByID` 优先查询普通实体，再查部件。部件索引跟随父实体加入和移除。不要将部件单独加入世界的实体更新列表。
- 自然生成计算上限时每轮读取 `IEntityExtension.getClassification(true)`。注册的自定义实体默认使用注册类别，原版实体和未绑定子类按 R196 类型判断。可重写该方法按实例状态返回分类，查询时避免修改世界。传入 false 时默认返回注册类别或 MISC。
- MONSTER 按 Y < 60 和 Y ≥ 60 分组。CREATURE、AMBIENT 分别使用动物和环境生物额度。WATER_CREATURE、WATER_AMBIENT、UNDERGROUND_WATER_CREATURE 和 AXOLOTLS 共享原版水生额度。和平计数排除无需自然消失的生物。MISC 不占用额度。分类不会改变候选生成列表或 World 的通用类型查询。

### 流体移动与下潜

在生物上覆写 `ILivingEntityExtension.moveInFluid(FluidMovement input)`。输入包含主流体、状态、采样位置、浸入深度、水平流向、横向与前进输入、基础重力。多种流体重叠时选最深处，等深时按注册名排序。接触、灭火和呼吸仍各自处理。

- 返回 true 表示已完成本次移动，框架只补充原版步态更新。自行调用 moveEntity 处理碰撞，不要递归调用 moveEntityWithHeading。
- 返回 false 时不要提前移动。水和熔岩沿用 R196 运动，自定义流体执行输入加速、流向推力、碰撞位移、阻力、浮力、重力和岸边抬升。玩家飞行和乘客不走这条接管路径。自行完全覆盖移动且未调用原版方法的 Mod 生物需要主动接入。
- `minecraft:swimmable` 默认包含水。通过 `data/minecraft/tags/fluid/swimmable.json` 添加自定义流体，例如 `{"values":["example:brine"]}`。该标签控制浅液体查询、自定义流体上浮和本地玩家下潜，不改变灭火、伤害或溺水属性。
- 本地玩家在可游泳流体中按潜行调用 goDownInLiquid，同时按跳跃和潜行时不追加垂直输入。飞行、骑乘和睡眠时保持原操作。

## R196 物品、方块与玩家规则

`net.minecraft.world.item.crafting.MiteRules` 的上下文由游戏在实际计算时提供。覆盖 `IItemExtension`、`IBlockExtension` 或 `IPlayerExtension` 的默认方法即可。查询可能在提示、预览和服务端结算时重复执行，应只读取输入并返回修正值。没有玩家、世界、位置或炉体时，相应字段可以为空。不要从覆盖方法重新调用同一项栈查询。

- `Harvest` 携带工具栈和目标状态。方块通过 `getRequiredHarvestLevel` 调整需求，工具通过 `getToolHarvestLevel`、`isToolEffective` 和 `getToolEfficiency` 调整采掘判断和速度。消耗耐久时 `getHarvestWear` 还可读取 `BlockBreakInfo`。方块物品提示没有手持工具。
- `Food` 分别记录营养、饱食、蛋白质、必需脂肪、植物营养素、糖和胰岛素响应。`getFoodValues` 先询问物品，再询问实际食用者。`canConsume` 调整可食用条件。`onFoodConsumed` 在服务端食用时接收消耗前的栈快照。玩家最终增加量仍受上限及变化事件影响。
- 制作、维修和熔炉的调用顺序见 [RECIPES.md](RECIPES.md)。Highway 协议 12 增加了熔炉热量同步，客户端与服务端需要一起更新。

[示例源码](src/worldgenHost/java/example/MiteRuleExamples.java) 随 worldgenHost 编译。将示例放入 Mod 并在双方注册阶段调用 `MiteRuleExamples.register()`。高于普通品质的铁镐增加一级采掘等级、20% 效率和四分之一维修恢复量。铁工作台给具有锻造技能的玩家增加 0.2 速度加成。示例未自动注册，贴图和获取配方由使用者提供。
