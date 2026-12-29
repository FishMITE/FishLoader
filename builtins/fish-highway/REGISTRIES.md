# 注册表、集合与数据映射

## 静态注册表

在 Mod 总线上通过 `NewRegistryEvent` 创建注册表。直接调用 `RegistryBuilder.create()` 得到的表也需要在该事件中注册。只有独立使用、不进入游戏注册流程的表才需要 `disableRegistrationCheck()`。

```java
var key = ResourceKey.<String>createRegistryKey(Identifier.parse("example:magic"));
var spells = DeferredRegister.create(key, "example");
spells.register("fire", () -> "fire");
spells.addAlias(Identifier.parse("example:flame"), Identifier.parse("example:fire"));
spells.register(modBus);
modBus.addListener(NewRegistryEvent.class, event -> event.create(
        new RegistryBuilder<>(key).defaultKey(Identifier.parse("example:fire")).sync(true)));
```

注册顺序为 `NewRegistryEvent` → `ModifyRegistriesEvent` → 各表的 `RegisterEvent` → 冻结 → 标签和数据映射加载。可在修改事件中取得其他 Mod 的表并安装回调。构建器支持 `onAdd`、`onBake` 和 `onClear`。冻结回调执行时，启动标签尚未绑定。

- 实际条目优先于别名。别名可以串联，冲突和循环会被拒绝。写入磁盘时使用正式键。
- `getValue`、`byId` 可以回退到默认项。`getOptional`、`getHolder`、`containsKey` 和存档读取仍区分缺失项。
- 使用 `withIntrusiveHolders()` 时，值在注册前要调用 `createIntrusiveHolder(value)`。冻结时会检查未完成的绑定。
- `sync(true)` 同步自定义表的编号顺序与别名。两端需要有相同的条目名称。收到新编号时，先清理依赖旧编号的缓存，再按新顺序重放添加和冻结回调。断开连接时恢复本地表。原生方块、物品和实体的游戏槽位继续按连接进行转换。

## HolderSet

`RegistryCodecs.homogeneousList(key)` 与 `ByteBufCodecs.holderSet(key)` 支持单项、列表、标签和嵌套集合。下面的表达式选出矿石标签中未被排除的条目。

```json
{
  "type": "neoforge:and",
  "values": ["#example:ores", {"type": "neoforge:not", "value": "#example:excluded"}]
}
```

`neoforge:or` 使用 `values` 求并集。`neoforge:any` 表示当前表的全部条目。组合集合按当前标签内容计算，网络传输保留表达式。自定义类型实现 `HolderSetType` 的数据和网络编解码器，注册到 `NeoForgeRegistries.HOLDER_SET_TYPES`。

## 数据映射

下表的文件路径相对于数据包的 `data/neoforge/data_maps/` 目录。旧的 `data/fish/data_maps/block/flammable.json` 需迁移到新路径。

| 文件 | 示例内容 | 行为 |
| --- | --- | --- |
| `block/flammable.json` | `{"values":{"example:ore":{"ignite_odds":5,"burn_odds":8}}}` | 默认值来自 R196 火焰表，删除映射可取消易燃性 |
| `fluid/fluid_temperatures.json` | `{"values":{"minecraft:water":309}}` | `Fluid.getTemperature()` 返回开尔文温度。水默认 300，岩浆默认 1300，未配置流体回退到 300 |
| `entity_type/monster_room_mobs.json` | `{"values":{"minecraft:zombie":2,"minecraft:skeleton":1}}` | 配置后所有地牢按权重选择。空映射使用原生维度和高度规则 |

地牢权重须为非负整数，非空表至少有一项为正。参与选择的实体必须是带有 R196 刷怪笼绑定的生物。数据包可以通过 `replace` 重建整张映射，也可以通过 `remove` 移除指定目标。

## 物品默认组件

注册表冻结后，Highway 从 R196 物品提取基础堆叠上限、基础耐久、默认品质和子类型，再叠加物品声明的组件。此时触发 `ModifyDefaultComponentsEvent`。直接规则先执行，匹配规则依次看到之前的修改。最终结果通过校验后作为物品栈共享的不可变默认值。

```java
bus.addListener(ModifyDefaultComponentsEvent.class, event ->
    event.modifyMatching((item, map) -> map.has(DataComponents.MAX_DAMAGE),
        (builder, lookup, item) -> builder.set(DataComponents.REPAIR_COST, 1)));
```

同时修改相互约束的属性时，使用一次补丁。校验失败会抛出 `IllegalArgumentException`，物品栈保留原值。

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.MAX_STACK_SIZE, 1)
    .set(DataComponents.MAX_DAMAGE, 500)
    .set(DataComponents.DAMAGE, 20)
    .build());
```

`minecraft:max_damage` 是品质修正前的基础值。`mite:quality` 使用 R196 枚举名。`mite:artifact` 和 `minecraft:unbreakable` 以 `Unit.INSTANCE` 表示存在，移除标记用 `remove`。附魔组件使用 `minecraft:enchantments` 和 `minecraft:stored_enchantments`，旧 fish 注册名已删除。

物品栈通过组件控制堆叠上限、耐久、不可损坏、品质、神器、子类型及维修成本。品质影响实际耐久上限。锁链装备未指定正数维修成本时仍按材料分别计算。

名称使用 R196 字符串。显示顺序为 `CUSTOM_NAME`、`ITEM_NAME`、原版名称。`CUSTOM_DATA` 提供其余物品标签的不可变快照，调用 `copyTag()` 后修改副本，再用 `CustomData.of(tag)` 写回。原版直接对标签的修改会在读取组件时同步。

存档把损耗、品质和神器标记写入组件差异，名称与自定义数据使用物品标签，刷怪蛋子类型按实体注册名保存。Highway 协议 14 按长度传输组件，客户端与服务端需要使用相同版本。

## 类型化组件谓词与 Mod 扩展

`DataComponentGetter` 为物品栈、流体栈及组件映射提供统一的只读访问。`getPrototype()` 返回当前默认值，`hasNonDefault(type)` 包含显式移除，`resetComponent(type)` 恢复继承。`applyComponents(patch)` 合并补丁，`restoreComponents(patch)` 替换整份差异。`copyWithComponents(patch)` 在物品栈副本上应用补丁。

`Item.Properties` 支持 food、usingConvertsTo、useCooldown、equippable、equippableUnswappable 和 fireResistant。也可以直接调用 component 设置其他值。

内置谓词及扩展接口位于 net.minecraft.core.component.predicates。下面的定义能在启动前生成数据，也能通过 RegisterEvent 注册到两端。注册名必须与 NamedType 声明的一致。

```java
record MinimumStacks(int minimum) implements DataComponentPredicate {
    public boolean matches(DataComponentGetter input) {
        return input.getOrDefault(DataComponents.MAX_STACK_SIZE, 0) >= minimum;
    }
}

static final DataComponentPredicate.NamedType<MinimumStacks> STACKS =
        new DataComponentPredicate.NamedType<>(Identifier.parse("example:minimum_stacks"),
                Codec.intRange(1, 127).xmap(MinimumStacks::new, MinimumStacks::minimum));

@SubscribeEvent
static void register(RegisterEvent event) {
    event.register(Registries.DATA_COMPONENT_PREDICATE_TYPE, STACKS.id(), () -> STACKS);
}
```

在匹配器中使用 `DataComponentMatchers.builder().partial(STACKS, new MinimumStacks(8)).build()`。也可用 `DeferredRegister.createDataComponentPredicates("example")` 和 `registerPredicate(name, codec)` 延迟注册，注册完成后通过 holder.get() 获取类型。两种注册方式只选一种。自定义谓词可重写带 HolderLookup.Provider 的 matches，嵌套匹配时传递同一份查询上下文。两端握手会核对谓词注册名集合。

## 装备、武器与附魔组件

```java
var modifiers = ItemAttributeModifiers.builder()
    .add(Attributes.MAX_HEALTH, Identifier.parse("example:helm_health"),
         3.0, ItemAttributeModifiers.Operation.ADD_VALUE, EquipmentSlot.HEAD)
    .build();
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.EQUIPPABLE, new Equippable(EquipmentSlot.HEAD))
    .set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers)
    .set(DataComponents.ENCHANTABLE, 12)
    .set(DataComponents.REPAIRABLE, new Repairable(List.of(ITEM.getKey(Item.ingotCopper))))
    .build());
```

- `EQUIPPABLE` 使用 `net.minecraft.world.item.equipment.Equippable`。R196 有主手和四个护甲槽。穿戴检查实体范围、槽位、诅咒与扩展规则。swappable 控制对空穿戴和交换，dispensable 控制发射器，equipOnInteract 控制对生物穿戴，damageOnHurt 控制受击磨损。
- `BLOCKS_ATTACKS` 使用 BlocksAttacks 配置延迟、方向、伤害减免、耐久消耗、音效和破盾时间。`DAMAGE_RESISTANT` 保护物品自身。伤害匹配支持 R196 的 damageType、*、#fire、#melee、#projectile、#explosion 和 #absolute。
- `DEATH_PROTECTION` 在吸收结算后检查致死伤害，消耗主手一件并恢复到 1 点生命，然后依次执行效果。绝对伤害和能伤害创造模式玩家的来源绕过保护。
- `CAN_BREAK` 与 `CAN_PLACE_ON` 使用 AdventureModePredicate 匹配冒险模式下的目标方块。放置规则检查点击的支撑方块。
- `ATTRIBUTE_MODIFIERS` 替换物品默认修饰符，随后触发 `ItemAttributeModifierEvent`。每个属性、修饰符 ID 和槽位的组合必须唯一。
- `WEAPON` 使用 `new Weapon(每次命中的耐久损耗, 近战伤害加成)`。攻击加成替换工具的基础攻击修饰符，额外的显式属性修饰符仍可叠加。
- `REPAIRABLE` 使用维修材料的注册名列表。铁砧仍检查维修成本、技能和材料等级。空列表禁止材料维修和默认合并维修。
- `ENCHANTABLE` 是整数附魔能力。附魔台沿用 MITE 分段衰减。原版特殊物品保留其专用处理。
- `ENCHANTMENTS` 和 `STORED_ENCHANTMENTS` 都使用 `ItemEnchantments`，分别保存生效附魔与书本附魔。原版与数据驱动附魔均使用注册名。未加载的定义保留原始等级。直接写组件适合生成指定物品，调用 `EnchantmentHelper.apply` 则检查等级、适用性与冲突。
- `ENCHANTMENT_GLINT_OVERRIDE` 可强制开关光效，移除后恢复自动判断。

## 采集、合成和熔炉

下面的工具对石头使用指定速度和损耗。实际损耗需要物品栈具有耐久。

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.TOOL, new Tool(List.of(BLOCK.getKey(Block.stone)), 7.5F, 2))
    .set(MiteDataComponents.MATERIAL, Material.iron)
    .set(MiteDataComponents.HARVEST_LEVEL, 3)
    .build());
```

- `minecraft:tool` 使用方块注册名列表、采集速度及单次损耗。非空列表指定有效方块，空列表沿用原工具的适用范围。仍检查方块最低等级。普通物品需要显式列出方块。
- `mite:material` 指定本栈的材质判定、维修材质及采集等级来源，按注册名存档。显式 `mite:harvest_level` 优先。
- `mite:harvest_requirements`、`mite:crafting_skill`、`mite:repair_skill` 分别给采集工具、合成产物、维修对象附加 R196 技能位掩码。启用技能的世界要求玩家拥有全部指定技能。无玩家的预览不检查技能。
- `mite:crafting_difficulty` 指定产物基础难度。`mite:component_difficulty` 指定原料贡献，按实际合成格计算差额，随后应用品质修正和既有扩展。维修使用 `mite:repair_amount` 指定本次恢复的耐久量。
- `minecraft:cooking_fuel` 表示燃烧刻数，`mite:furnace_fuel` 表示热值等级。只指定燃烧时间时沿用已有热值，普通非燃料默认使用一级热。任一显式设为零会禁用燃料。燃料槽仍检查炉体最高热值。
- 输入物品的 `mite:minimum_heat` 仅可提高原版和配方要求的最低炉温。`mite:smelting_ticks` 指定冶炼周期，范围为 1 至 32767 刻。热值最大为 127。

### 消耗品与特殊物品组件

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.FOOD, new DataComponents.Food(3, 4, true))
    .set(DataComponents.CONSUMABLE, new Consumable(24, true))
    .set(MiteDataComponents.NUTRITION, new DataComponents.Nutrients(1, 0, 2, 3, 0))
    .set(DataComponents.USE_REMAINDER, new UseRemainder(new ItemStack(Item.stick)))
    .set(DataComponents.USE_COOLDOWN, new UseCooldown(40))
    .build());
```

- Food 参数依次为营养、饱食和是否允许饱食时使用。Consumable 指定持续刻数及是否饮用，false 表示进食。Nutrients 依次指定蛋白质、脂肪、植物营养素、糖和胰岛素。数值仍经过物品与玩家扩展。
- `Consumable`、`UseRemainder`、`UseCooldown` 和下述特殊内容值位于 net.minecraft.world.item.component。Consumable 可指定音效、粒子和有序 ConsumeEffect，支持施加、移除或清空状态效果、播放声音及随机传送。时长 0 表示立即完成。
- USE_REMAINDER 从物品栈保存注册名、数量、子类型与组件补丁。单件用尽后替换手持栈，仍有余量时入包，放不下时掉落。创造模式不额外返还。USE_COOLDOWN 的单位为刻，可通过第二个参数 Optional.of(groupId) 共享组，省略时按物品注册名分组。服务端向持有者同步剩余时间。
- DYED_COLOR 使用 24 位 RGB，PROFILE 使用 R196 头颅拥有者名称。MAP_ID 使用 net.minecraft.world.level.saveddata.maps.MapId，范围 0 到 32767。MapDecorations 使用字符串 ID 到 Entry(type, x, z, rot) 的映射。
- PotionContents 的基础配方来自 R196 药水子类型，附加效果使用带注册名的 StatusEffect，颜色可单独覆盖。喷溅仍由原版子类型决定。
- WritableBookContent 与 WrittenBookContent 互斥。原生书页最多 100 页，每页最多 256 字符。签名服务端填写作者。抄写保留原书并增加副本代数，第二代不能继续复制。
- Fireworks 保存飞行时长和爆炸列表，FireworkExplosion 保存形状、颜色、淡出颜色、拖尾及闪烁。原版编辑器和合成逻辑通过对应的 R196 标签读写这些值。
- ENTITY_DATA 在刷怪蛋生成时支持 CustomName、CustomNameVisible、Age 和羊的 Color、Sheared。BLOCK_STATE 使用 Name 与 Properties，放置时按方块注册的扩展属性恢复。BLOCK_ENTITY_DATA 允许普通玩家恢复 CustomName、告示牌文字和箱子战利品表，其他字段要求二级命令权限，始终保留方块实体类型和坐标。
- CONTAINER 使用 ItemContainerContents，最多 256 格，网络嵌套最多 16 层。放置到 IInventory 时按槽位恢复，容量、物品数量和槽位限制必须同时满足。放置前会检查目标容器，拒绝无法容纳内容的放置。

### 物品展示组件

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.LORE, new DataComponents.ItemLore(List.of("深海打捞物", "仅供收藏")))
    .set(DataComponents.RARITY, EnumRarity.rare)
    .set(DataComponents.TOOLTIP_DISPLAY, new DataComponents.TooltipDisplay(
        false, List.of(Identifier.parse("minecraft:attribute_modifiers"))))
    .set(DataComponents.TOOLTIP_STYLE, Identifier.parse("example:textures/gui/tooltip.png"))
    .set(DataComponents.ITEM_MODEL, Identifier.parse("example:relic"))
    .set(DataComponents.CUSTOM_MODEL_DATA, new DataComponents.CustomModelData(
        List.of(0.75f), List.of(true), List.of("blue"), List.of(0x4080ff)))
    .build());
```

- LORE 最多 256 行，使用 R196 格式字符串。原版 display.Lore 与组件双向同步，战利品 set_lore 直接修改此组件。RARITY 取 common、uncommon、rare 或 epic，缺省时沿用物品自身判定。
- TOOLTIP_DISPLAY 的 hide_tooltip 为 true 时跳过整个提示框。hidden_components 按注册名隐藏组件追加器和已接入的原版提示项，包括说明、染色、附魔、属性、耐久、药水、烟花、签名书和地图信息。独立事件自行添加的行由事件处理器控制。TOOLTIP_STYLE 是背景纹理的完整资源路径，RenderTooltipEvent.Texture 仍可覆盖它。
- ITEM_MODEL 优先选择 ModelEvent.RegisterStandalone 注册的独立模型，其次查找已烘焙的物品模型。目标与原物品须使用同一图集。找不到资源时沿用本物品模型。选择条件仍读取原物品栈。
- CUSTOM_MODEL_DATA 每组最多 256 项。模型 JSON 中使用属性 minecraft:custom_model_data 和从零开始的 index。range_dispatch 读取 floats，condition 读取 flags，select 读取 strings。缺少对应项时选择回退分支。Highway 模型按图层或 tintindex 读取 colors，缺省时调用物品自身的颜色方法。

### 原版默认值和世界对象

默认组件修改事件使用子类型 0 作为物品原型。物品栈按实际子类型计算堆叠上限、食物、营养、使用动作、返还物和燃烧时间，切换子类型时保留显式覆盖和移除。可通过 ModifyDefaultComponentsEvent.nativeValues(stack) 查询该栈的原版基准。喷溅药水不继承饮用动作。

TOOL 的 damage_per_block 为 -1 时使用 R196 针对目标方块计算的损耗，0 表示无损耗。可通过物品栈的 getHarvestWear、getAttackWear 和 getFoodValues 查询实际值。移除 FOOD 会取消营养收益，移除 CONSUMABLE 会禁止原生食用动作。

#### 实体和方块实体

Entity 和 TileEntity 实现 MutableDataComponentHolder。显式持久组件保存在 HighwayComponents 中，瞬态组件不写入存档。生物和方块实体名称、动物年龄、羊的颜色与剪毛状态、告示牌文字、库存和待生成的战利品使用原版字段保存。

- 使用 collectImplicitComponents 和 applyImplicitComponents 映射自定义字段。直接修改这些字段后调用 syncImplicitComponents()，通过组件 API 修改时自动发布。
- 组件类型使用 syncToTracking() 选择向跟踪玩家同步，需要提供网络编解码器。开始跟踪时发送快照，后续只发送变化和移除。放置期间的更新等事务提交后发送。单个消息连同地址最多 30000 字节。
- 跨维度复制组件，死亡重生仅复制标记 copyOnDeath() 的组件。itemOnly() 限制世界对象写入，noBlockTransfer() 禁止随方块放置和回收转移。宿主可通过 canApplyComponent 限制写入。
- 读取 CONTAINER 返回槽位快照。修改库存需要写回新值，写入时检查容量、堆叠量和槽位限制。CONTAINER_LOOT 包含 loot_table 和 seed。读取组件不会触发开箱。需要在同一补丁中移除旧库存并设置待生成战利品，反向切换也一样。

#### 放置、回收和选取

带 CONTAINER 的物品放置后启用整箱回收。玩家采集时，只有与原方块匹配的单件掉落物成功生成才接收库存。已有内容或待生成战利品的掉落物不会被覆盖。没有合适的掉落物时散落内容，拆除被拒绝时恢复库存。方块破坏上下文中的 copy_components 跳过库存，避免与回收重复。显式移除的组件也会随方块实体保存并在回收时恢复移除标记。

机器模组应使用方块实体的 harvestWithComponents 包裹完整的拆除和掉落过程。方块实体可通过 carryInventory 按 PLAYER、MACHINE 和 EXPLOSION 决定是否携带库存。默认爆炸沿用原版散落行为。

创造模式 Ctrl + 中键只发送坐标。服务端检查创造模式、距离和区块加载状态。普通玩家可以选取状态和名称，具有二级 give 权限的玩家还可以复制库存、可转移组件和方块实体数据。坐标、类型、附件和持久化私有数据不会从物品标签导入。
