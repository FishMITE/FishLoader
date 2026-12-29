# 实体物品转移

通过 `Capabilities.Item.ENTITY.getCapability(entity, null)` 获取实体的物品处理器。Mod 提供者优先，返回 `null` 时继续查找。漏斗使用单独的 `ENTITY_AUTOMATION` 能力，默认只能访问箱子矿车和漏斗矿车。

| 实体 | 默认可访问内容 |
| --- | --- |
| 玩家 | 主背包，随后是脚、腿、胸、头四个护甲槽 |
| 马 | 鞍、马铠和当前实际存在的储物格。更换箱子后重新读取槽数 |
| 其他已注册生物 | 主手，随后是脚、腿、胸、头四个护甲槽 |
| 箱子矿车、漏斗矿车 | 原生容器 |

## 玩家背包

`PlayerInventoryWrapper.of(player)` 的无槽位插入优先补齐当前手中同类物品，然后补齐主背包中的同类堆叠，最后使用主背包空位。返回值是实际插入量。要穿戴物品，显式选择 `getArmorSlot(EquipmentSlot.HEAD)` 等装备槽，判定与玩家界面共用 `canEquip`。

```java
var inventory = PlayerInventoryWrapper.of(player);
try (var tx = Transaction.openRoot()) {
    inventory.placeItemBackInInventory(resource, amount, tx);
    tx.commit();
}
```

返还时放不下的部分会在最外层事务提交后由服务端按最大堆叠量拆分掉落。回滚会撤销背包改动和待掉落记录。掉落触发 `ItemTossEvent`，取消事件会阻止生成掉落实体，已提交的物品扣除仍然生效。调用 `drop(resource, amount, dropAround, includeThrowerName, tx)` 时可记录投掷者名称，通过 `IItemEntityExtension.getThrowerName()` 在服务端读取。

## 物品交换

R196 只有主手。交互用 `ItemAccess.forPlayerInteraction(player, InteractionHand.MAIN_HAND)`，该入口会处理创造模式。生存模式下先尝试放回原槽，剩余部分按背包返还规则处理。游标交换使用 `ItemAccess.forPlayerCursor(player, menu)`，要求菜单处于打开状态。需要严格限定单槽时使用 `ItemAccess.forHandlerIndexStrict(handler, index)`。

`LivingEntityEquipmentWrapper.of(entity, EquipmentSlot.MAINHAND)` 也能访问玩家当前主手。该视图绑定获取时选中的格子，切换快捷栏后应重新获取。

## 自动化与提交顺序

- `ResourceHandlerUtil.move` 和 `moveFirst`（含堆叠版本）比较两端的 `slotIdentity(index)`。组合、方向、范围和代理视图向底层槽转发。两端有重叠时整次搬运返回零或空结果。需要在同一库存内整理时传入互不重叠的范围。
- `TransactionContext.beforeCommit` 登记只读复核。嵌套提交合并复核，撤销丢弃复核。最外层提交前检查两端槽位身份、原生库存内容、方向权限、容量及方块实体和马箱是否仍有效。复核失败回滚并抛出异常。能力返回空处理器表示明确拒绝，返回 null 表示没有提供能力。
- 原生槽写入优先于根提交通知，箱子、投掷器和基础库存设置槽位时的即时通知合并到每个库存一次。第三方处理器要在提交前完成所有可能拒绝的检查，已发布的回调发生异常后不能安全重试。
- 世界事务内原生方块实体在写入前登记快照，库存通知、接收漏斗冷却及熔炉经验延后到最外层世界提交。玩家、矿车、马及无法恢复的处理器不能参与此类搬运。自定义处理器仅在已接入世界回滚和延迟发布时返回 `supportsWorldTransaction() == true`，参与期间通过 `requiresWorldTransaction()` 要求对端也支持。运输事务必须在同一世界作用域内结束。
