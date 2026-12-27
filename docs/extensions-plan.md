# 阶段 42 · Item、Block、Entity 扩展接口及 ItemAbilities

**状态　42A–O 已接入。** 用一把直接继承 `Item` 的双模式工具验收。潜行对空右键切换当前栈的模式。剪切模式能给成年羊剪毛，维护模式能翻转示例方块的开关。另一把同种工具保持原模式。原版剪刀、普通右键和旧模组的行为保持兼容。

## 分工

| 谁回答 | 首版入口 | 负责什么 |
| --- | --- | --- |
| 手中的物品栈 | `stack.canPerformAction(action)` | 读取当前栈的模式，再由物品决定能否执行动作 |
| 工具 | `IItemExtension.canPerformAction(stack, action)`、`useOn(context)` | 声明动作，在方块右键中显式选择一个动作 |
| 目标方块 | `IBlockExtension.getToolModifiedState(state, context, action, simulate)` | 根据原状态计算新状态，不写世界 |
| 目标实体 | `IEntityExtension`、可选的 `IShearable` | 坐骑控制姿态和选取，只有实现剪切接口的实体参与剪毛 |
| 游戏交互入口 | R196 的右键流程及服务端提交 | 保留事件取消、可达性和权限检查，成功后结算一次 |

动作只描述工具能做什么。框架不遍历所有已知动作，也不从客户端接收动作名。模式存入物品栈的 Data Component。[Capability](capabilities.md) 继续提供库存、能量等服务，[附件](attachments.md) 继续保存实体等对象的额外状态。

## 模组怎么用

示例见 [HighwayMod](../tests/mods/highway/HighwayMod.java) 的 Tool 与 CopperOre。对照本地 NeoForge 26.4.x 的 `net.neoforged.neoforge.common.ItemAbility`、`ItemAbilities`、`IShearable` 和 `common.extensions`。上游在 `ItemInstanceExtension` 上提供栈查询，Fish 直接扩展 R196 的 `ItemStack`。示例中 `MAINTENANCE` 是已注册的布尔组件，`LIT` 是方块的布尔属性。

```java
// 模组公共类
public static final ItemAbility ADJUST = ItemAbility.get("example:adjust");

// 自定义 Item 子类，未覆盖的动作保留父类的判断
@Override
public boolean canPerformAction(ItemStack stack, ItemAbility action) {
    boolean maintenance = stack.getOrDefault(MAINTENANCE, false);
    if (action == ADJUST) return maintenance;
    if (action == ItemAbilities.SHEARS_HARVEST) return !maintenance;
    return super.canPerformAction(stack, action);
}

@Override
public ToolUseResult useOn(ToolUseContext context) {
    return context.tryModifyBlock(ADJUST, 1);
}
```

```java
// 自定义 Block 子类
@Override
public BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                       ItemAbility action, boolean simulate) {
    if (action == ADJUST) return state.cycle(LIT);
    return super.getToolModifiedState(state, context, action, simulate);
}
```

调用方只需要判断 `stack != null && stack.canPerformAction(ADJUST)`。示例中的 `1` 是这把工具调整一次方块的磨损量。只有服务端写入成功才会结算。剪羊由公共交互路径处理，工具无需重复实现 `tryEntityInteraction`。

## 42A–C · 接口与加载

- **42A　确认调用顺序。** [UseEvents](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/UseEvents.java) 在 `EntityPlayer.onPlayerRightClick` 入口派发并可取消事件。R196 随后按 `RightClickFilter` 尝试方块激活、实体交互、优先进食、物品右键和普通进食。只在相应调用点接入，保留原有过滤与短路顺序，避免第二次发事件。现有四个基类中未发现与拟增方法同签名的声明。
- **42B　接入基类。** 在必需的 `fish-highway` 提供扩展。[HighwayConstructors](../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java) 给 `Item`、`Block` 加入 `IItemExtension`、`IBlockExtension`。沿用 [IItemStackExtension](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/extensions/IItemStackExtension.java) 和 [IEntityExtension](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/extensions/IEntityExtension.java)，保留组件、附件和 `getCapability`。随各组实现逐步加入默认方法，旧子类无需补实现。
- **42C　编译和加载。** 在 [HighwayExports](../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java) 导出公共类型。`ItemAbility` 与仅含常量的 `ItemAbilities` 放在同一加载层，保证同一进程内动作实例唯一。依赖游戏类型的接口与实现放在 Knot。外部模组通过 `enhanceHighway` 直接调用，运行时通过相同转换补接口。内部 `enhanceBuiltinGame` 设置了 `fish.compileBuiltins`，编译时看不到这些附加接口，内部调用显式转为扩展接口。骑手渲染混入只在客户端加载。

**验收**　外部模组可直接使用 `Item`、`Block`、`ItemStack`、`Entity` 的扩展，无需强转。加入动作方法后，验证直接子类、间接子类和 `super` 分派。

## 42D–F · 动作与默认工具

- **42D　动作名。** `ItemAbility.get(String)` 按名称线程安全地返回唯一实例，支持 `==`、`name()`、`toString()`。对齐上游，`getActions()` 返回只读实时视图，后续定义的动作可见，不依赖遍历顺序。保留 `axe_dig` 等上游裸名，模组使用 `modid:path`。拒绝空白名称，不隐式转换大小写。无需数字 ID、冻结或登录摘要。暂缓动作编解码器。
- **42E　默认值。** `ItemAbilities` 提供下表常量。上游部分动作依赖现代物品标签，首版按 R196 工具继承关系判断。匹配规则集中在默认实现里，调用方不重复做类型判断。`DEFAULT_SHEARS_ACTIONS` 为首版两项剪刀动作的不可变集合。
- **42F　按栈分派。** `stack.canPerformAction(action)` 单向调用 `stack.getItem().canPerformAction(stack, action)`。空手在调用前短路，数量非正、ID 越界或无对应物品时返回 `false`。默认实现不再回调栈方法，不按物品 ID 缓存结果。子类可以明确返回 `false` 撤销继承的动作。

| 动作 | 默认工具及典型子类 | 首版用途 |
| --- | --- | --- |
| `AXE_DIG` | `ItemAxe`，含 `ItemHatchet`、`ItemBattleAxe` | 分类查询 |
| `PICKAXE_DIG` | `ItemPickaxe`，含 `ItemWarHammer` | 分类查询 |
| `SHOVEL_DIG` | `ItemShovel`，含 `ItemMattock` | 分类查询 |
| `HOE_DIG` | `ItemHoe` | 分类查询 |
| `SWORD_DIG` | `ItemSword`，含 `ItemDagger`、`ItemKnife` | 分类查询 |
| `SHEARS_DIG` | `ItemShears` | 分类查询 |
| `SHEARS_HARVEST` | `ItemShears` | 实体剪切，见 42K–L |

`ItemMattock` 右键会调用 `ItemHoe.tryTillSoil`，这不自动赋予它 `HOE_DIG`。所有 `*_DIG` 保留 R196 原有材质、效率、采掘等级和磨损算法。破坏流程有查询需求时读取 `BlockBreakInfo.responsible_item_stack`，避免事后重新读取玩家手持物。

**验收**　同名动作可按引用比较。同一物品两份栈分别返回不同动作，切换、复制其中一份后，另一份不变。

## 42G–I · 方块交互

- **42G　工具请求。** 在 `EntityPlayer.onPlayerRightClick` 调用 `Item.onItemRightClick` 的位置，仅对方块命中先调用 `IItemExtension.useOn(ToolUseContext)`，默认 `PASS`。沿用本次 `RaycastCollision`，不重新寻址。上下文提供 `World`、`BlockPos`、`EnumFace`、命中偏移、玩家、实际栈和原状态。只在本次调用有效。方块已激活时工具不会抢占，潜行持物时 R196 会跳过普通方块激活。
- **42H　计算目标。** `context.tryModifyBlock(action, wear)` 校验非负磨损、工具声明和 `player.canMineAndEditBlock(x, y, z)`。先派发一次可取消的 [BlockEvent](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/event/level/BlockEvent.java)`.BlockToolModificationEvent`，允许其他模组为已有方块指定结果。取消直接返回 `DENY`，指定结果则采用，否则经 `BlockState.getToolModifiedState(context, action, simulate)` 委托方块计算，默认返回 `null` 表示 `PASS`。事件和方块钩子只计算候选状态。客户端传 `simulate=true`，服务端独立计算一次，传 `false`。
- **42I　提交。** 服务端在提交前复核玩家、可达性、权限、手持栈、动作和原状态。首版只改同一种方块的合法属性，拒绝空气、跨方块替换和方块实体迁移。用 [WorldBlockStateAccess](../builtins/fish-highway/src/main/java/net/minecraft/world/level/WorldBlockStateAccess.java) 的 `setBlock(pos, next, 3)` 完成写入和通知。写入成功才按约定调用一次 `tryDamageHeldItem`，若回调换手不得损伤新工具。客户端仅预测是否处理，由原生方块和栈同步确认结果，沿用 `Packet81RightClick`。

[BlockState](../builtins/fish-highway/src/main/java/net/minecraft/world/level/block/state/BlockState.java) 同时保存 `metadata` 与 `extension`。示例用 `state.cycle(LIT)` 只改一项。适配旧方块时从原状态保留 `extension`，仅用 `BlockState.of(block, meta)` 重建可能把扩展属性恢复成默认值。

| `ToolUseResult` | 触发条件 | 右键后续处理 |
| --- | --- | --- |
| `PASS` | 未声明动作、目标无响应或状态未变 | 继续原 `Item.onItemRightClick`，保留后续进食分支 |
| `DENY` | 权限不足、修改事件取消、目标或栈失效、提交失败 | 终止本次操作，不能回退到旧方法再次写入 |
| `SUCCESS` | 客户端预测可执行或服务端写入成功 | 占用物品右键分支，客户端不能改栈、写世界或生成掉落 |

**验收**　维护模式只改变开关，旁边的扩展属性不变。取消一次修改后方块和耐久均不变。普通工具仍能开箱，原版剪刀右键采集方块继续走 R196 的 `ItemShears.onItemRightClick`。

## 42J–L · 实体与剪切

- **42J　坐骑。** 两个方法均询问坐骑。`shouldRiderSit()` 默认 `true`，只影响 `RendererLivingEntity.doRenderLiving` 写入模型的 `isRiding`，保留骑乘关系、移动和朝向。`canRiderInteract()` 在 Fish 默认 `true`，上游默认 `false`。R196 的 `modifyEffectiveCollisionBoxForRaycastFromEntity` 对骑手下移坐骑命中框，马则缩小命中框，两者仍可选中。仅在玩家选取射线中排除明确返回 `false` 的自身坐骑。服务端交互同样检查，保持原有存活、距离与遮挡判断。其他射线、碰撞和投射物不变。
- **42K　剪切目标。** 新增独立的 `net.neoforged.neoforge.common.IShearable`，先覆盖实体。由 `EntitySheep` 实现。两端可调用 `isShearable(player, stack, world, pos)`，成年、存活且未剪毛才允许操作。服务端调用 `onSheared(...)` 设置标记并返回掉落栈，由 `spawnShearedDrop(...)` 生成掉落，保留原色、1–3 个羊毛、抛出速度与一次 `mob.sheep.shear`。目标不扣工具耐久，普通实体无需实现该接口。
- **42L　一次剪切。** 保留 `EntityPlayer.checkForEntityInteraction` 的存活和距离检查，先走 `ItemStack.tryEntityInteraction`。在 `ItemShears.tryEntityInteraction` 内把剪羊分支接到共享逻辑，其他物品仅在自身交互返回 `false` 后尝试同一逻辑。原版剪刀及子类不再进第二次回退。未处理时继续 `Entity.onEntityRightClicked`。不构造临时剪刀，不把通用剪切写进所有实体。

**与上游的差异**　NeoForge 26.4.x 的 `ShearsItem` 主动调用 `IShearable`。Fish 将 `SHEARS_HARVEST` 也用于非剪刀物品触发实体剪切。两条路径都要验证真实手持栈的动作和目标资格，允许剪刀子类按模式关闭动作。客户端只返回预测结果，由 R196 挥手。服务端用 `IShearable.getShearingDamage(player, tool)` 查询磨损，羊返回 50，自定义实体默认返回 0。正值由原工具调用一次 `player.tryDamageHeldItem`，沿用 R196 创造模式豁免和原生耐久规则。

**验收**　原版剪刀和双模式工具各剪一只成年羊，均只掉落一批。再次剪同一只羊、剪幼羊、切到维护模式、事件被取消或交互中换手，均无新增掉落和磨损。已有物品交互成功时不能再剪一次。

## 42M–O · 示例与验收

- **42M　外部示例。** 复用 [HighwayMod](../tests/mods/highway/HighwayMod.java) 中耐久工具和方块属性的写法。把 `DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build()` 注册到 `DATA_COMPONENT_TYPE`。潜行对空右键时由服务端更新当前栈，客户端等同步。R196 的 `onPlayerRightClickChecked` 会检查客户端非法改栈，成功切换要返回已处理。示例不依赖阶段 41 的机器、配方或配置。
- **42N　精简验证。** 复用 [外部模组编译和专服启动](../gradle/testing.gradle) 覆盖接口注入、默认动作、两份栈独立分派和客户端类隔离。更新 [事件清单](../tests/events/api.tsv) 后检查新增修改事件。游戏内短测一轮方块成功与取消、剪毛与重复操作、原版剪刀和坐骑默认值及一次覆写，无需新增整套联机测试。
- **42O　迁移说明。** 补齐可运行示例链接、已接入的调用点与实际验证范围。判断“能否剪切”可改查 `stack.canPerformAction(ItemAbilities.SHEARS_HARVEST)`，特殊掉落、材质和效率继续走原有方法。旧模组已有剪毛实现应在处理成功时返回 `true`，迁到 `IShearable` 后删除重复掉落与扣耐久。原有 `ItemTool` API 不标弃用。

## 交付与验证

测试模组的 `example:tool` 默认可剪羊。潜行对空右键后，用它右键 `example:copper_ore` 翻转扩展属性 `lit`，原有 `powered` 属性保留。状态可在方块状态中检查，示例没有额外的模式 HUD。工具再次切换即可恢复剪切。

- `registryLaunchTest --tests "*registryServerData"` 和 `checkEventApi` 通过。外部模组启动时检查动作身份、两份栈独立切换、父类默认分派和原版剪刀动作。
- `eventLaunchTest --tests "*MixinTest.appliesBuiltinMixins"` 在客户端与专服通过。更新了阶段 41 菜单和阶段 42 交互的注入清单。
- 上述检查覆盖编译、启动与注入。游戏内的开关写入、交互取消、掉落与耐久、骑乘姿态和联机同步尚未手动验证。
