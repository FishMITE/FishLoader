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
- `getValue`、`byId` 可以回退到默认项。`getOptional`、`get`、`containsKey` 和存档读取仍区分缺失项。
- 使用 `withIntrusiveHolders()` 时，值在注册前要调用 `createIntrusiveHolder(value)`。Block 和 Item 已在根构造器中创建该引用。构造后必须在冻结前完成注册，仅写入数字槽位或随后清空槽位都会导致冻结失败。冻结后不允许临时构造物品。
- `sync(true)` 同步自定义表的编号顺序与别名。两端需要有相同的条目名称。收到新编号时，先清理依赖旧编号的缓存，再按新顺序重放添加和冻结回调。断开连接时恢复本地表。原生方块、物品和实体的游戏槽位继续按连接进行转换。

## 命令权限与物品动作

命令等级依次为 `ALL`（0）、`MODERATORS`（1）、`GAMEMASTERS`（2）、`ADMINS`（3）、`OWNERS`（4）。数字通过 `PermissionLevel.byId` 转换。普通 OP 和控制台使用管理员等级，开发模式下获授权的发送者使用所有者等级。R196 开发命令要求所有者权限。选择器从等级 2 开始可用，自定义原子权限需要单独授予。

工具默认动作集合由 `ItemAbilities` 提供。R196 拉弓和箭矢匹配使用 `net.minecraft.world.item.MiteItemAbilities` 中的 `BOW_SHOOT` 与 `ARROW_AMMO`，动作名分别是 `mite:bow_shoot` 与 `mite:arrow_ammo`。

## HolderSet

`RegistryCodecs.holderSet(key)` 与 `ByteBufCodecs.holderSet(key)` 支持单项、列表、标签和嵌套集合。下面的表达式选出矿石标签中未被排除的条目。

```json
{
  "type": "neoforge:and",
  "values": ["#example:ores", {"type": "neoforge:not", "value": "#example:excluded"}]
}
```

`neoforge:or` 使用 `values` 求并集。`neoforge:any` 表示当前表的全部条目。组合集合在依赖的 Named 重新绑定时清除缓存。只有冻结前声明的 Named 会被复用，运行期创建的集合在重载后需要通过 registry.get(tag) 重新获取。自定义类型实现 `HolderSetType` 的数据和网络编解码器，注册到 `NeoForgeRegistries.HOLDER_SET_TYPES`。

## 标签重载和数据生成

用 `TagKey.create(Registries.ITEM, id)` 创建键。原生物品栈和方块状态通过 `TypedInstance` 查询 `is(key)`、`tags()` 和 `typeHolder()`。按键获取当前集合，跨重载持有的旧集合不保证跟随新成员。标签文件支持 `values`、`replace` 和 `remove`。条件只能放在支持条件的消费端资源上。

管理员可执行 `/neoforge tags minecraft:item list`、`/neoforge tags minecraft:item get c:ingots/copper` 和 `/neoforge tags minecraft:item query example:copper_ingot`。每页八项，末尾可加从 1 开始的页码。命令参数不加井号。创造物品栏搜索使用 `#` 前缀。

协议 20 在登录和重载时传输注册表编号与二进制标签更新。客户端本地标签内容可与服务端不同。远程连接先完成编号映射和绑定，再通知 `TagsUpdatedEvent.ClientPacketReceived`。单人连接复用服务端已应用的表，客户端事件的 `shouldUpdateStaticData()` 为 false。

准备监听器通过 `event.getConditionContext().getTag(key)` 读取本轮成员。已有 Holder 的 `is(key)` 在应用时更新。数据映射在 `TagsUpdatedEvent.ServerDataLoad` 内应用，依赖新映射的代码监听 `DataMapsUpdatedEvent`。依赖新默认组件的代码监听 `DefaultDataComponentsBoundEvent`。关闭世界时恢复启动数据。

`TagsProvider` 用 `tag(tagKey).add(resourceKey)` 写入成员。`tag(tagKey, true)` 设置替换，`remove` 接受元素键或标签键。同一命名空间的必需引用会校验。共享方块与物品声明使用 `BlockItemTagsProvider` 分别投影到两侧。详见 [迁移记录](TAG_MIGRATION.md#85-数据生成迁移)。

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

`minecraft:max_damage` 是品质修正前的基础值。`mite:quality` 使用 R196 枚举名。`mite:artifact` 和 `minecraft:unbreakable`（JSON 为 `{}`）以 `Unit.INSTANCE` 表示存在，移除标记用 `remove`。附魔组件使用 `minecraft:enchantments` 和 `minecraft:stored_enchantments`，旧 fish 注册名已删除。

物品栈通过组件控制堆叠上限、耐久、不可损坏、品质、神器、子类型及维修成本。品质影响实际耐久上限。锁链装备未指定正数维修成本时仍按材料分别计算。

名称使用 `Component`，可写字符串或文本对象。R196 显示层取纯文本。显示顺序为 `CUSTOM_NAME`、`ITEM_NAME`、原版名称。`CUSTOM_DATA` 提供其余物品标签的不可变快照，调用 `copyTag()` 后修改副本，再用 `CustomData.of(tag)` 写回。原版直接对标签的修改会在读取组件时同步。

存档的 components 只保存持久组件的差异，包括损耗、品质、神器标记、名称与自定义数据。运行时可以直接修改原版物品标签，保存时会合并这些修改，读取时再按默认值和差异重建标签。子类型和地图编号只在物品头中保存一次，显式移除保留在补丁中。刷怪蛋和使用返还中的刷怪蛋按实体注册名保存。

Highway 协议 20 按长度传输组件。物品与流体的组件原料分别传输目标集合、补丁、严格标志和部分谓词，客户端和服务端必须同时更新。协议 17 增加了 fish:book_edit、药水投射物的物品栈追踪和自定义喷溅粒子颜色，两端需要同时升级。使用返还中的刷怪蛋通过实体注册名同步，其他变体通过 `components` 中的 `mite:subtype` 或 `minecraft:map_id` 传递。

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
        new DataComponentPredicate.NamedType<>(Identifier.parse("example:minimum_stacks"), MinimumStacks.class,
                Codec.intRange(1, 127).xmap(MinimumStacks::new, MinimumStacks::minimum));

@SubscribeEvent
static void register(RegisterEvent event) {
    event.register(Registries.DATA_COMPONENT_PREDICATE_TYPE, STACKS.id(), () -> STACKS);
}
```

在匹配器中使用 `DataComponentMatchers.builder().partial(STACKS, new MinimumStacks(8)).build()`。也可用 `DeferredRegister.createDataComponentPredicates("example").registerPredicate(STACKS)` 延迟注册。生成器直接使用 STACKS，注册名与命名空间在注册时校验。组件定义可用 `DeferredRegister.createDataComponents("example").registerComponentType(key, builder -> builder.networkSynchronized(ByteBufCodecs.VAR_INT))`，其中 key 是 `ComponentData.Key<Integer>`，其 Codec 同时用于生成和持久化。两种注册方式只选一种。自定义谓词可重写带 HolderLookup.Provider 的 matches，嵌套匹配时传递同一份查询上下文。两端握手会核对谓词注册名集合。

直接创建谓词类型时使用 `new DataComponentPredicate.ConcreteType<>(MinimumStacks.class, codec)`，延迟注册可调用 `registerPredicate("minimum_stacks", MinimumStacks.class, codec)`。自定义 Type 实现需要提供 `accepts(predicate)` 校验实际的谓词类型和绑定。多个条件复用同一个 Java 类时，可以向 ConcreteType 传入第三个参数检查组件绑定。

自定义单组件条件可实现 `SingleComponentItemPredicate<T>`，或使用 `ComponentValuePredicate.Type<P>` 将组件供应器、字段名、条件 Codec 与匹配函数绑定。多组件谓词可重写 `covers(type)`，只声明实际约束的组件。默认不放行额外组件。自定义 `DataComponentPredicate.Type` 可重写 `singleStreamCodec()` 传输单个条件，默认使用带注册表上下文的 Codec。每组最多声明 64 条部分谓词。

## 装备、武器与附魔组件

附魔从 `data/<namespace>/enchantment/<path>.json` 加载。内置包提供 38 份 JSON（16 份 `minecraft`、22 份 `mite`），不再从原生槽位生成默认值。新增槽位也需要提供对应的 JSON。`minecraft:enchantment` 同时用于附魔标签、互斥检查、命令和抽取。`mite:native_enchantment` 记录 R196 对象和数字槽位的映射。

同名文件按数据包优先级整份替换。例如复制内置的 `data/minecraft/enchantment/sharpness.json` 到世界数据包的相同路径，把 `effects.minecraft:damage[0].effect.value` 改为常量 `7`，重载后锐利各级都增加 7 点伤害。删除覆盖并重载可恢复内置曲线。无效条目会阻止整次重载发布，已连接和新加入的客户端使用服务端发布的定义。

- 锐利、亡灵杀手、节肢杀手、效率、耐久、力量、冲击、火矢、速度、再生和耐力由 JSON 效果结算。三个装备倍率分别使用 `mite:speed_multiplier`、`mite:regeneration_multiplier` 和 `mite:endurance_multiplier`，同一附魔取装备中的最高等级。
- 其余 27 项通过 `mite:host_level` 把等级传给 R196，例如时运的掉落规则和保护的伤害计算。该值按等级计算，向零取整并限制到 0 至 `max_level`。覆盖时省略它会关闭对应的宿主等级加成。读取实际附魔等级请使用 `stack.getEnchantmentLevel(lookup, id)`，宿主数字槽位查询只返回供原生逻辑结算的等级。

定义使用 `description`、`supported_items`、`weight`（1–1024）、`max_level`（1–255）、`min_cost`、`max_cost`、`anvil_cost` 和 `slots`。两个费用区间端点都按 `base + per_level_above_first × (等级 − 1)` 计算。铁砧沿用 R196 结算，保留非负的 `anvil_cost` 字段供读取。效果条件使用战利品条件。`minecraft:damage_protection` 每点减伤 4%，最多计 20 点。`minecraft:post_attack` 用 `enchanted` 指定附魔所在方，用 `affected` 指定效果目标。

在 `minecraft:damage` 和 `minecraft:damage_protection` 的 `effect` 中可以直接使用以下数值效果。数值参数接受常量、`minecraft:linear`、`minecraft:lookup` 或 `minecraft:levels_squared`（等级的平方加 `added`）。

| 类型 | 参数 | 计算方式 |
| --- | --- | --- |
| `minecraft:add` | `value` | 加上指定值 |
| `minecraft:multiply` | `factor` | 乘以指定系数 |
| `minecraft:set` | `value` | 覆盖当前值 |
| `minecraft:exponential` | `base`、`exponent` | 乘以 base 的 exponent 次方 |
| `minecraft:remove_binomial` | `chance` | 每个单位按指定概率移除，建议用于非负整数 |
| `minecraft:all_of` | `effects` | 按数组顺序传递计算结果，可嵌套 |

以下 `effects` 片段先按附魔等级每级增加 1.5 点伤害，再将结果乘以 1.2。

```json
{
  "minecraft:damage": [{
    "effect": {
      "type": "minecraft:all_of",
      "effects": [
        {"type": "minecraft:add", "value": {"type": "minecraft:linear", "base": 1.5, "per_level_above_first": 1.5}},
        {"type": "minecraft:multiply", "factor": 1.2}
      ]
    }
  }]
}
```

### 附魔实体和属性效果

`minecraft:post_attack` 对 `affected` 指定的目标生效。`minecraft:tick` 和 `minecraft:location_changed` 对装备者生效，后者在条件成立期间每次更新都会执行实体效果。以下类型可放入这三个组件的 `effect` 字段：

| 类型 | 参数与 R196 行为 |
| --- | --- |
| `minecraft:ignite` | `duration` 按秒取最近整数，正值调用宿主点燃逻辑 |
| `minecraft:apply_impulse` | `direction` 按目标视角旋转，再按世界坐标的 `coordinate_scale` 分轴缩放并乘以 `magnitude`。前两项均为三元素数组 |
| `minecraft:apply_mob_effect` | 从 `to_apply` 的效果 ID、列表或标签中随机选择一项。`min_duration`、`max_duration` 以秒计，`min_amplifier`、`max_amplifier` 从 0 起算 |
| `minecraft:damage_entity` | 在 `min_damage` 到 `max_damage` 间取值，使用注册的 `damage_type`，由装备者造成伤害，遵守宿主受伤判定 |
| `minecraft:play_sound` | `sound` 为单个声音或按等级排列的列表，超过列表长度时使用最后一项。`volume` 和 `pitch` 接受常量或浮点提供器 |
| `minecraft:spawn_particles` | `particle` 为带 `type` 的对象。提供 `horizontal_position`、`vertical_position`、`horizontal_velocity`、`vertical_velocity`，可选 `speed` 默认为 0 |
| `minecraft:all_of` | 依次执行 `effects` 中的效果，共用同一个目标 |

粒子位置的 `type` 可选 `entity_position` 或 `in_bounding_box`，均可设置 `offset`，只有后者可调整 `scale`。速度按（目标运动速度 × `movement_scale` + `base`）× `speed` 计算。内置客户端映射包括 `flame`、`smoke`、`crit`、`dripping_dripstone_water` 和 `dripping_dripstone_lava`。定向粒子需要两端均支持新格式。

`minecraft:attributes` 中直接填写属性条目。条件属性使用 `minecraft:location_changed` 中的 `minecraft:attribute` 效果，字段相同。每项使用独立的 `id`。修改器随装备、附魔等级和注册表快照更新，卸装后撤销。以下为 `effects` 的内容：

```json
{
  "minecraft:attributes": [
    {"id":"example:health","attribute":"minecraft:max_health","amount":2,"operation":"add_value"}
  ],
  "minecraft:post_attack": [{
    "enchanted":"attacker",
    "affected":"victim",
    "effect":{"type":"minecraft:all_of","effects":[
      {"type":"minecraft:ignite","duration":2},
      {"type":"minecraft:apply_impulse","direction":[0,1,0],"coordinate_scale":[0,1,0],"magnitude":0.25}
    ]}
  }]
}
```

### 耐久、挖掘、经验、掉落与弓箭

以下效果在服务端计算。物品条件使用 `minecraft:enchanted_item` 上下文，包含 `tool` 和 `enchantment_level`，没有实体和位置。数量在各项效果依次执行后向零取整，最低为 0。

| 组件 | 时机与条件 |
| --- | --- |
| `minecraft:item_damage` | 在 R196 耐久减免之前修改磨损量。带持有者和直接传世界的两条路径共用一次结算。不可破坏标记仍有效 |
| `minecraft:block_experience` | 采掘时以工具为条件。方块指定经验时使用指定值，否则汇总本次采掘的原生经验，在拆分经验球之前修改一次 |
| `minecraft:mob_experience` | 按 R196 记录的击杀玩家当前装备计算，实体条件指向死亡生物。结果交给 `LivingExperienceDropEvent` |
| `minecraft:equipment_drops` | 修改生物装备的掉落概率。每项填写 `enchanted`（`victim` 或 `attacker`）、`effect` 和可选的 `requirements`。先计算死者，再计算攻击者，保留宿主的特殊掉落判断 |
| `minecraft:prevent_equipment_drop` | 值为 `{}`，跳过生物死亡时该装备的掉落 |
| `minecraft:ammo_use` | 从弓读取附魔，`match_tool` 匹配箭。每次发射默认消耗 1 支，最多消耗当前箭堆。消耗为 0 时仍需备箭，创造模式沿用宿主规则 |
| `minecraft:projectile_count` | 以射手为条件，默认 1。数量为 0 时取消发射。为限制一次生成的实体数，R196 弓每次最多发射 64 支 |
| `minecraft:projectile_spread` | 多箭在左右指定角度之间均匀分布，单位为度。额外箭和免消耗箭仅创造模式可回收 |
| `minecraft:projectile_spawned` | 每支箭生成前执行实体效果，目标为箭。一次发射只触发一次射击事件与冷却 |

挖掘使用 `minecraft:attributes`。有效工具的原始强度大于 1 时加上 `minecraft:mining_efficiency`，再由 R196 计算相对挖掘速度。`minecraft:block_break_speed` 默认是 1，在 `BreakSpeed` 事件前乘到结果上。以下 `effects` 示例为二级附魔增加 5 点挖掘效率，并使每点磨损有 25% 的概率免除。

```json
{
  "minecraft:attributes": [{
    "id":"example:efficient","attribute":"minecraft:mining_efficiency",
    "amount":{"type":"minecraft:levels_squared","added":1},"operation":"add_value"
  }],
  "minecraft:item_damage": [{"effect":{"type":"minecraft:remove_binomial","chance":0.25}}]
}
```

### 装备属性示例

```java
var modifiers = ItemAttributeModifiers.builder()
    .add(Attributes.MAX_HEALTH, Identifier.parse("example:helm_health"),
         3.0, ItemAttributeModifiers.Operation.ADD_VALUE, EquipmentSlot.HEAD)
    .build();
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.EQUIPPABLE, new Equippable(EquipmentSlot.HEAD))
    .set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers)
    .set(DataComponents.ENCHANTABLE, new Enchantable(12))
    .set(DataComponents.REPAIRABLE, new Repairable(HolderSet.direct(ITEM.wrapAsHolder(Item.ingotCopper))))
    .build());
```

- `EQUIPPABLE` 使用 `net.minecraft.world.item.equipment.Equippable`。R196 有主手和四个护甲槽。穿戴检查实体范围、槽位、诅咒与扩展规则。swappable 控制对空穿戴和交换，dispensable 控制发射器，equipOnInteract 控制对生物穿戴，damageOnHurt 控制受击磨损。玩家原生护甲沿用 R196 的随机分配。生物装备和玩家的非原生护甲按格挡后、护甲减伤前伤害的四分之一向下取整，每件至少磨损 1 点。完全格挡和不可阻挡伤害不触发这项额外磨损。
- `BLOCKS_ATTACKS` 使用 BlocksAttacks 配置延迟、方向、伤害减免、耐久消耗、音效和破盾时间。`block_delay_seconds` 是格挡延迟。武器的 `disable_blocking_for_seconds` 乘以盾牌的 `disable_cooldown_scale` 决定破盾秒数。`item_damage` 定义 threshold、base 和 factor。`DAMAGE_RESISTANT` 保护物品自身，包括掉落物的提前转换与销毁。伤害过滤通过伤害类型注册表解析，例如 `#minecraft:is_fire`。
- `DEATH_PROTECTION` 在吸收结算后检查致死伤害，消耗主手一件并恢复到 1 点生命，然后依次执行效果。绝对伤害和能伤害创造模式玩家的来源绕过保护。
- `CAN_BREAK` 与 `CAN_PLACE_ON` 使用 AdventureModePredicate 匹配冒险模式下的目标方块。禁止编辑时，缺少相应组件会拒绝破坏或放置。放置规则检查点击的支撑方块，独立的方块激活仍可执行。
- `ATTRIBUTE_MODIFIERS` 替换物品默认修饰符，随后触发 `ItemAttributeModifierEvent`。每个属性、修饰符 ID 和槽位的组合必须唯一。
- `WEAPON` 使用 `new Weapon(每次命中的耐久损耗, 破盾秒数)`。`mite:melee_damage_bonus` 的攻击加成替换工具的基础攻击修饰符，额外的显式属性修饰符仍可叠加。
- `REPAIRABLE` 使用 `net.minecraft.world.item.enchantment.Repairable` 的 `HolderSet<Item>`。铁砧仍检查维修成本、技能和材料等级。空列表禁止材料维修和默认合并维修。
- `ENCHANTABLE` 采用 `{"value":12}`，值必须为正整数。附魔台沿用 MITE 分段衰减。原版特殊物品保留其专用处理。
- `ENCHANTMENTS` 和 `STORED_ENCHANTMENTS` 都使用 `ItemEnchantments`，分别保存生效附魔与书本附魔。原版与数据驱动附魔均使用注册名。未加载的定义保留原始等级。直接写组件适合生成指定物品，调用 `EnchantmentHelper.apply` 则检查等级、适用性与冲突。
- `ENCHANTMENT_GLINT_OVERRIDE` 可强制开关光效，移除后恢复自动判断。

## 采集、合成和熔炉

下面的工具对石头使用指定速度和损耗。实际损耗需要物品栈具有耐久。

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.TOOL, new Tool(List.of(Tool.Rule.minesAndDrops(
        HolderSet.direct(BLOCK.wrapAsHolder(Block.stone)), 7.5F)), 1.0F, 2, true))
    .set(MiteDataComponents.MATERIAL, Material.iron)
    .set(MiteDataComponents.HARVEST_LEVEL, 3)
    .build());
```

- `minecraft:tool` 使用方块注册名列表、采集速度及单次损耗。非空列表指定有效方块，空列表沿用原工具的适用范围。仍检查方块最低等级。普通物品需要显式列出方块。
- `mite:material` 指定本栈的材质判定、维修材质及采集等级来源，按注册名存档。显式 `mite:harvest_level` 优先。
- `mite:harvest_requirements`、`mite:crafting_skill`、`mite:repair_skill` 分别给采集工具、合成产物、维修对象附加 R196 技能位掩码。启用技能的世界要求玩家拥有全部指定技能。无玩家的预览不检查技能。
- `mite:crafting_difficulty` 指定产物基础难度。`mite:component_difficulty` 指定原料贡献，按实际合成格计算差额，随后应用品质修正和既有扩展。维修使用 `mite:repair_amount` 指定本次恢复的耐久量。
- `minecraft:cooking_fuel` 采用 `{"burn_time":600,"speed_multiplier":1.0}`，分别指定燃烧刻数和熔炼速度倍率。两者也可引用 context_int_provider 和 context_float_provider 中的常量，如 minecraft:cooking/time_coal 和 minecraft:cooking/speed_default。`mite:furnace_fuel` 表示热值等级。未指定热值时沿用已有热值，普通非燃料默认使用一级热。燃烧时间或热值为零会禁用燃料。燃料槽仍检查炉体最高热值。
- 输入物品的 `mite:minimum_heat` 仅可提高原版和配方要求的最低炉温。`mite:smelting_ticks` 指定冶炼周期，范围为 1 至 32767 刻。热值最大为 127。

### 消耗品与特殊物品组件

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.FOOD, new DataComponents.Food(3, 4, true))
    .set(DataComponents.CONSUMABLE, new Consumable(1.2f, ItemUseAnimation.DRINK))
    .set(MiteDataComponents.NUTRITION, new DataComponents.Nutrients(1, 0, 2, 3, 0))
    .set(DataComponents.USE_REMAINDER, new UseRemainder(new ItemStack(Item.stick)))
    .set(DataComponents.USE_COOLDOWN, new UseCooldown(2f))
    .build());
```

- Food 使用 `nutrition`、浮点 `saturation` 和可选的 `can_always_eat`。Consumable 使用 `consume_seconds` 和 `animation`，默认 1.6 秒和 `eat`。Nutrients 依次指定蛋白质、脂肪、植物营养素、糖和胰岛素。数值仍经过物品与玩家扩展。
- `Consumable`、`UseRemainder`、`UseCooldown` 和下述特殊内容值位于 net.minecraft.world.item.component。Consumable 可指定音效、粒子和有序 ConsumeEffect，支持施加、移除或清空状态效果、播放声音及随机传送。时长 0 表示立即完成。
- USE_REMAINDER 从物品栈保存注册名、数量与组件补丁。单件用尽后替换手持栈，仍有余量时入包，放不下时掉落。创造模式不额外返还。USE_COOLDOWN 的 `seconds` 单位为秒，可通过第二个参数 Optional.of(groupId) 共享组，省略时按物品注册名分组。服务端向持有者同步总时长与剩余时间。切槽不清除冷却，换维度保留进度，死亡重生后清除。
- FOOD 只提供营养。使用 Item.Properties.food 同时设置 FOOD 和 CONSUMABLE，或分别设置两者。使用期间切槽或修改消耗行为、营养、药水、返还模板、格挡或冷却组会中断使用。
- 服务端先处理 LivingEntityUseItemEvent.Tick，再调用 onUseTick。取消 Tick 或把剩余时间设为非正值会中止使用。成功发射原版箭矢或扣减数量后自动结算释放行为。自定义蓄力物品可通过 IItemExtension.didReleaseUsing 声明其他成功释放条件。
- DYED_COLOR 使用 24 位 RGB，PROFILE 使用 R196 头颅拥有者名称。MAP_ID 使用 net.minecraft.world.level.saveddata.maps.MapId，范围 0 到 32767。MapDecorations 使用字符串 ID 到 Entry(type, x, z, rotation) 的直接映射，type 为注册名。复制整份物品组件补丁。地图地形按 ID 共享，标记只在生成该栈的地图更新包期间合入。
- PotionContents 从 `minecraft:potion` 表读取基础配方，例如 `{"potion":"minecraft:swiftness"}`，附加效果引用 `minecraft:mob_effect` 表中的状态效果，例如 `minecraft:speed`，颜色可单独覆盖。喷溅仍由原版子类型决定。原版酿造台要求有基础配方，保留自定义颜色和效果。飞行中的投射物持有独立快照。其他可消耗物品也能在完成消耗时应用药水效果。
- WritableBookContent 与 WrittenBookContent 互斥。可编辑书最多 100 页，每页最多 1024 字符。已签名书标题最多 32 字符，页面支持文本组件。标题和页面支持 `raw`、`filtered`。每批最多 25 页，服务端收齐后更新同一槽位的原书。签名时服务端填写作者并重置代数，已签名的相同书籍可堆叠 16 本。完整组件补丁仍受 65535 字节限制。抄写保留原书并增加副本代数，第二代不能继续复制。
- Fireworks 保存 0 至 255 的飞行时长和爆炸列表，FireworkExplosion 保存形状、颜色、淡出颜色、拖尾及闪烁。无烟花星配方也按火药数写入飞行时长。发射时独立复制一枚火箭，空颜色列表仅在渲染时回落到黑色。
- ENTITY_DATA 在刷怪蛋生成时支持 CustomName、CustomNameVisible、Age 和羊的 Color、Sheared。BLOCK_STATE 使用 Name 与 Properties，放置时按方块注册的扩展属性恢复。BLOCK_ENTITY_DATA 允许普通玩家恢复 CustomName、告示牌文字和箱子战利品表，其他字段要求二级命令权限，始终保留方块实体类型和坐标。
- CONTAINER 使用 ItemContainerContents，最多 256 格，网络嵌套最多 16 层。放置到 IInventory 时按槽位恢复，容量、物品数量和槽位限制必须同时满足。放置前会检查目标容器，拒绝无法容纳内容的放置。

### 物品展示组件

```java
stack.applyComponents(DataComponentPatch.builder()
    .set(DataComponents.LORE, new DataComponents.ItemLore(List.of(Component.literal("深海打捞物"), Component.literal("仅供收藏"))))
    .set(DataComponents.RARITY, EnumRarity.rare)
    .set(DataComponents.TOOLTIP_DISPLAY, new DataComponents.TooltipDisplay(
        false, List.of(Identifier.parse("minecraft:attribute_modifiers"))))
    .set(DataComponents.TOOLTIP_STYLE, Identifier.parse("example:textures/gui/tooltip.png"))
    .set(DataComponents.ITEM_MODEL, Identifier.parse("example:relic"))
    .set(DataComponents.CUSTOM_MODEL_DATA, new DataComponents.CustomModelData(
        List.of(0.75f), List.of(true), List.of("blue"), List.of(0x4080ff)))
    .build());
```

- LORE 最多 256 行，使用文本组件。原版 display.Lore 与组件双向同步，战利品 set_lore 直接修改此组件。RARITY 取 common、uncommon、rare 或 epic，缺省时沿用物品自身判定。
- TOOLTIP_DISPLAY 的 hide_tooltip 为 true 时跳过整个提示框。hidden_components 按注册名隐藏组件追加器和已接入的原版提示项，包括说明、染色、附魔、属性、耐久、药水、烟花、签名书和地图信息。独立事件自行添加的行由事件处理器控制。TOOLTIP_STYLE 是背景纹理的完整资源路径，RenderTooltipEvent.Texture 仍可覆盖它。
- ITEM_MODEL 优先选择 ModelEvent.RegisterStandalone 注册的独立模型，其次查找已烘焙的物品模型。目标与原物品须使用同一图集。找不到资源时沿用本物品模型。选择条件仍读取原物品栈。
- CUSTOM_MODEL_DATA 每组最多 256 项。模型 JSON 中使用属性 minecraft:custom_model_data 和从零开始的 index。range_dispatch 读取 floats，condition 读取 flags，select 读取 strings。缺少对应项时选择回退分支。Highway 模型按图层或 tintindex 读取 colors，缺省时调用物品自身的颜色方法。

### 原版默认值和世界对象

默认组件修改事件使用子类型 0 作为物品原型。物品栈按实际子类型计算堆叠上限、食物、营养、使用动作、返还物、燃烧时间和药水内容。可以通过 `ModifyDefaultComponentsEvent.nativeValues(stack)` 查询该栈的原版基准。喷溅药水默认不继承饮用动作。

对具有子类型的物品，以上七项采用以下规则。

- 在物品声明或默认组件事件中设置的值适用于所有子类型。事件中移除某项也会阻止其他子类型重新提供该项。登录时会核对这些继承规则。
- 栈上调用 `set` 会固定该值，即使它正好等于当前默认值。`remove` 会持续禁用该项，即使当前子类型没有它。两种操作都会使 `hasNonDefault` 返回 true，复制、存档和网络传输均保留这种区别。继承规则不同的栈不能合并。
- 用 `resetComponent(type)` 恢复对当前子类型的继承。用 `restoreComponents(patch)` 替换整份差异时，补丁未包含的子类型也会恢复默认。批量写入子类型和其他组件时，按目标子类型校验整个组合。
- 固定默认值的组件仍会合并与默认值等价的写入。地图编号由 `MAP_ID` 单独维护。

采集速度和损耗按当前手持栈计算。TOOL 按声明顺序分别查找首个指定速度和首个指定掉落判定的匹配规则，未命中时使用默认速度且不判定为正确工具。移除原生 TOOL 后工具强度为零，玩家仍可按徒手规则挖掘。

TOOL 的 damage_per_block 必须非负，0 表示无损耗。可通过物品栈的 getHarvestWear、getAttackWear 和 getFoodValues 查询实际值。移除 FOOD 会取消营养收益，移除 CONSUMABLE 会禁止原生食用动作。

#### 实体和方块实体

Entity 和 TileEntity 实现 MutableDataComponentHolder。显式持久组件保存在 HighwayComponents 中，瞬态组件不写入存档。生物和方块实体名称、动物年龄、羊的颜色与剪毛状态、告示牌文字、库存和待生成的战利品使用原版字段保存。

- 使用 collectImplicitComponents 和 applyImplicitComponents 映射自定义字段。直接修改这些字段后调用 syncImplicitComponents()，通过组件 API 修改时自动发布。
- 组件类型使用 syncToTracking() 选择向跟踪玩家同步，需要提供网络编解码器。开始跟踪时发送快照，后续只发送变化和移除。放置期间的更新等事务提交后发送。单个消息连同地址最多 30000 字节。
- 跨维度复制组件，死亡重生仅复制标记 copyOnDeath() 的组件。itemOnly() 限制世界对象写入，noBlockTransfer() 禁止随方块放置和回收转移。宿主可通过 canApplyComponent 限制写入。
- 读取 CONTAINER 返回槽位快照。修改库存需要写回新值，写入时检查容量、堆叠量和槽位限制。CONTAINER_LOOT 包含 loot_table 和 seed。读取组件不会触发开箱。需要在同一补丁中移除旧库存并设置待生成战利品，反向切换也一样。

#### 放置、回收和选取

方块实体接收允许转移的模组默认值、栈覆盖值与显式移除。原生物品默认属性和子类型不随放置写入方块实体。带 CONTAINER 的物品放置后启用整箱回收。玩家采集时，只有与原方块匹配的单件掉落物成功生成才接收库存。已有内容或待生成战利品的掉落物不会被覆盖。没有合适的掉落物时散落内容，拆除被拒绝时恢复库存。方块破坏上下文中的 copy_components 跳过库存，避免与回收重复。显式移除的组件也会随方块实体保存并在回收时恢复移除标记。

机器模组应使用方块实体的 harvestWithComponents 包裹完整的拆除和掉落过程。方块实体可通过 carryInventory 按 PLAYER、MACHINE 和 EXPLOSION 决定是否携带库存。默认爆炸沿用原版散落行为。

创造模式 Ctrl + 中键只发送坐标。服务端检查创造模式、距离和区块加载状态。普通玩家可以选取状态和名称，具有二级 give 权限的玩家还可以复制库存、可转移组件和方块实体数据。坐标、类型、附件和持久化私有数据不会从物品标签导入。
