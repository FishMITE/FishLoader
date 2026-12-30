# R196 物品组件迁移 4–7 实施方案

本文列出目标与验收条件。完成情况须对照实际入口核实。26.4 以 world/item/component、equipment/Equippable、ItemStack、LivingEntity、ItemCooldowns 和 AdventureModePredicate 为依据。R196 沿用主手、四个护甲槽、技能与诅咒、伤害源、旧渲染器和原生编辑界面。

## 共同约束

- 每种组件使用不可变值、明确的字段和边界。持久化、网络、配方与战利品共用值编解码。原版 NBT 只在投影边界读写。区分继承、显式设置、显式移除。网络格式变化时更新握手版本。
- 客户端负责显示和预测。服务端完成物品扣减、返还、效果、装备交换与伤害结算。操作被拒绝时不触发成功副作用。放置等事务必须等提交。避免把事件取消、客户端预测或只打开界面当作消耗。
- 先实现阶段 4 和 5 共用的状态效果与返还模板。阶段 6 使用同一套药水效果类型。阶段 7 再统一开放类型化谓词、生成器和扩展 API。

## 4　消耗与冷却

1. Consumable 定义时长、进食或饮用动作、音效、粒子开关和有序效果。覆盖开始、逐刻、中止、完成，允许即时使用。保留食物数值、药水、牛奶和自定义物品的原生回调，避免重复施加。
2. UseRemainder 保存含数量、子类型和组件的物品模板。观察原栈实际消耗，单件替换、余量入包、满包掉落。创造模式、取消和未消耗均不额外发放。覆盖立即使用和持续使用两类调用。
3. UseCooldown 支持显式组和按物品注册名回落。统一阻止冷却中的物品使用，保留独立方块激活。服务器发送开始、刷新、移除和重同步，客户端按剩余刻数倒计时。校验切槽、同组不同物品、死亡和换维度。

## 5　装备与交互

1. Equippable 决定槽位、实体限制、交换、装备音效、发射器和受击磨损。库存、快捷移动、右键、自动化和生物装备共用判定。检查诅咒、数量、空槽与交换结果。
2. BlocksAttacks 在既有伤害管线处理格挡时长、角度、伤害类型、减免、耐久和反馈，避免叠加原版格挡。DamageResistant 作用于物品自身。DeathProtection 在吸收后的致死判定处理主手物品、绕过来源、单次扣除、恢复和效果，保留死亡事件语义。
3. CAN_BREAK 和 CAN_PLACE_ON 在冒险模式以实际目标方块、状态和方块实体匹配。覆盖预测、服务端最终破坏、放置与工具交互，不能绕过领地或事件否决。

服务端核对入口为 `CombatHostTest.equipment`。在 R196 世界中执行玩家举盾、全额减伤和耐久结算，以及生物穿戴非原生护甲、受击磨损与主手死亡保护。破坏和放置分别走 CAN_BREAK、CAN_PLACE_ON，自定义世界请求和假玩家先检查区块与世界权限，再进入相同的动作判定。

## 6　特殊物品

1. 药水使用类型化效果集合和基础药水值。覆盖饮用、喷溅、颜色、提示与原版配方。书籍区分可编辑和已签名，覆盖编辑、签名、复制、页数和字符串边界。
2. 烟花星与火箭共享爆炸类型、颜色、淡出、拖尾和闪烁。覆盖合成、发射、实体同步与显示。地图区分地图 ID 与标记，覆盖保存、复制、标记更新和清除。
3. 验收按组件写入 → 原版动作 → 原版反向编辑 → 保存重载 → 网络接收 → 再次使用逐条检查。报告未接入和未实机验证项，编译与探针只证明各自覆盖的路径。

`WorldServerRoundTripTest.verifySpecialItems` 使用协商后的回环连接处理多批书页和签名，核对无星火箭合成与实体存档、地图组件复制、原生酿造及投射物快照。实际客户端的书页输入、喷溅粒子、烟花渲染和地图显示仍需单独观察。

## 实现入口与核对范围

| 路径 | 主要入口 | 实机核对重点 |
| --- | --- | --- |
| 立即使用与持续使用 | UseEvents、ToolInteraction、PlayerActions、ItemUse、Placement | 取消放置、使用中切槽、即时完成、原生容器转换、背包满时掉落，检查只结算一次 |
| 共享冷却 | ItemCooldowns、CooldownSync、UseProgress、ArrowSignal、RenderItemMixin | 同组切换、放箭失败、冷却途中跨维度和重生、旁观玩家不收到持有者私有状态 |
| 穿戴与装备 | EquipmentRules、ArmorTransfer、EquipmentPosition、EquipmentDispenser、ArmorEvents | 诅咒、空槽、交换、快捷键、自动装备、生物拾取与受击磨损 |
| 战斗 | BlockDamageEvents、LivingEvents、DeathProtection、IItemStackExtension | 方向与延迟、破盾、抵抗来源、吸收后致死、低于 1 点生命时的保护、事件取消 |
| 冒险限制 | UseEvents、PlayerActions、HarvestEvents | 支撑方块与落点不同、方块状态改变、最终破坏被拒和客户端纠正 |
| 特殊物品 | ItemStackMixin、StackPayloads、SpecialItems、PotionContentsMixin、BrewStand、SplashPotion、BookEditor、BookEdit、BookCopyRecipe、RocketRecipe、RocketStack、MapCopies、MapDecorations | 酿造、喷溅、编辑签名、抄写余物、火箭发射、地图复制与清除标记 |

协议 20 要求两端同步升级。R196 继续使用主手、原生伤害分类、药水配方数值、地图子类型和纯文本书页。伤害过滤使用伤害类型注册表。未引入副手或现代装备资源渲染。单个组件补丁的网络上限仍为 65535 字节，构造大书籍或多层返还模板时还需考虑编码后的总大小。

HighwayMod.verifyConsumables 覆盖部分值的原版投影、反向编辑、存档和网络往返。上表的实机核对项需要真实玩家动作和客户端观察，不能由启动成功推断。

## 7　类型化谓词、数据生成与扩展

- DataComponentMatchers 分别保存精确值和按类型解码的谓词。DataComponentPredicate.Type 根据注册名选择 Codec。物品、方块实体、实体、物品与流体原料共用读取接口，附魔和属性在物品栈上使用运行期扩展值。
- CollectionPredicate 对每条 contains 分别检查存在性，按 count 条件独立计数。容器按非空格匹配，使用返还物可嵌套 ItemPredicate。冒险规则的 predicates 逐条比较声明值，实际放置和破坏权限继续由阶段 5 的世界检查决定。
- 注册过程覆盖引导、注册事件、冻结、查询与握手。ComponentData 提供命名键和注册类型两种构造方式。配方、流体、战利品和扩展接口见 [配方说明](RECIPES.md) 与 [注册说明](REGISTRIES.md)。
- 数值谓词的 value 接受单值或 min、max 范围。原版覆盖堆叠上限、最大耐久、维修成本、燃料、附魔能力和染色值。MITE 覆盖子类型、采掘等级与要求、制作与维修技能、维修量、熔炉燃料、最低热度、熔炼时长和两种难度。难度按 R196 浮点精度比较。
- lore.lines 与 repairable.items 支持集合条件，container_loot.loot_table 匹配战利品表。potion_contents.effects 检查基础配方与追加效果的合集，custom_effects 仅检查追加项。
- 协议 20 分开编码精确条件与部分谓词。每条部分条件按存在标志与注册名选择类型，物品与流体的并集、交集和差集递归调用各自的子原料编解码器。网络原料嵌套最多 64 层。
- 每组最多 64 个部分谓词，Java 构造、数据加载与同步采用相同上限。Java 侧校验谓词类型及组件绑定。嵌套物品、方块、实体等条件拒绝未知字段。浮点范围按被比较值的存储精度计算，双精度属性保留双精度。
- 本轮限定 R196 已有组件。未引入现代收纳袋、盔甲纹饰、唱片组件或村民变种。旧版按 JSON 字段递归比较的部分条件需要按新谓词结构重写。

## 标签绑定与组件

`Tool.Rule.blocks`、`Repairable.items`、`DamageResistant.types`、`BlocksAttacks` 的伤害过滤和 `Equippable.allowedEntities` 使用对应表的 HolderSet。持久化时把 RegistryOps 传给组件 Codec，流编码使用带注册表上下文的缓冲区。依赖标签的默认值在 `ModifyDefaultComponentsEvent` 中构造。重载期间从本轮 lookup 取得命名集合，应用后再读取成员。物品的 `minecraft:block_state` 补丁与原生携带状态在存档迁移时须同时更新。
