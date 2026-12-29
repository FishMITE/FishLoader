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

当前阶段提供组件读写、默认值、校验和序列化。原版损耗、堆叠和品质字段仍由 R196 管理，组件修改尚未接管这些游戏行为。
