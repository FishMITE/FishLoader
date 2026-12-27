# FishLoader Data Maps

Data Map 按注册表条目共享属性。同种物品的所有物品堆读取同一份值。需要每个物品堆独立存储的数据时，请使用 Data Component。

## 动态注册表

在 `NewDatapackRegistryEvent` 中声明的世界表和可重载表也能注册服务端 Data Maps。例如，注册表 `worldgen_example:price` 的映射 `example:cost` 可用以下两个文件给一组条目赋值。

- `data/example/tags/worldgen_example/price/common.json` 写入 `{"values":["example:copper"]}`。
- `data/example/data_maps/worldgen_example/price/cost.json` 写入 `{"values":{"#example:common":10}}`。

完整重载会重新解析两类表的标签和映射。世界表条目需重开存档才能改变。可重载表每轮重建，旧 Holder 不会读取新表的映射，请按键重新查询。监听器要读取候选映射，请排在 `NeoForgeReloadListeners.DATA_MAPS` 之后。`DataMapLoader.reload()` 保留动态表的已提交结果。对于声明了网络 Codec 的世界表，可在映射构建器上使用 `.synced(networkCodec, mandatory)`。其余动态表的映射只在服务端生效。

## 给已有物品添加燃料属性

在模组资源目录新建 `data/mite/data_maps/item/fuel.json`。以下例子假设模组已注册 `example:carbon`。

```json
{
  "values": {
    "example:carbon": {"burn_time": 3200, "heat_level": 3}
  }
}
```

燃烧时间为正整数，热度取 1 到 127。参见[工作台与熔炉等级](workbench-heat.md)。熔炉找不到映射时沿用原物品逻辑。方块易燃性使用 `data/neoforge/data_maps/block/flammable.json`，值为包含非负整数 `ignite_odds` 和 `burn_odds` 的对象。

## 声明和读取

在模组事件总线上订阅 `RegisterDataMapTypesEvent`，该事件在注册表条目注册完成后触发。

```java
public static final DataMapType<Item, Integer> COST =
    DataMapType.builder(Identifier.parse("example:cost"), Registries.ITEM, Codec.INT)
        .synced(Codec.INT, false).build();

@SubscribeEvent
public static void registerMaps(RegisterDataMapTypesEvent event) {
    event.register(COST);
}
```

复用同一份 `COST` 实例。通过 `holder.getData(COST)` 获取可空的 Integer，通过 `BuiltInRegistries.ITEM.getDataMap(COST)` 获取只读快照。缓存查询结果的模组应在游戏总线的 `DataMapsUpdatedEvent` 中用 `event.ifRegistry(Registries.ITEM, ...)` 更新缓存。

## 资源与生成

文件路径由映射 ID 和注册表 ID 决定，其他模组也能提供同路径文件。注册表属于 minecraft 时省略其命名空间。

| 映射 | 注册表 | 路径 |
| --- | --- | --- |
| example:cost | minecraft:item | data/example/data_maps/item/cost.json |
| example:cost | example:magic | data/example/data_maps/example/magic/cost.json |
| example:rain | minecraft:worldgen/biome | data/example/data_maps/worldgen/biome/rain.json |

```json
{
  "values": {
    "#example:metals": 10,
    "example:carbon": {"value": 15, "replace": true},
    "extra:ore": {
      "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "extra"}],
      "neoforge:value": 20
    }
  },
  "remove": ["example:scrap"]
}
```

每层先判断文件条件，再执行文件级 replace、标签赋值、直接 ID 赋值和 remove。同类选择器按名称排序。未通过条件的条目跳过值解码。默认后层覆盖前层。高级类型可通过 merger 和 remover 自定义行为，回调应返回新值，避免修改标签成员共享的数据。

在 `GatherDataEvent.Server` 注册 `net.neoforged.neoforge.common.data.DataMapProvider`，在 gather 中调用 `builder(COST).add(id, 15, false)`。生成阶段保留条件，运行时判断。可参考 [ExampleData](../src/datagen/java/example/ExampleData.java) 和 [PackCheck](../src/datagen/java/example/PackCheck.java)。

## 存档数据包

在 `<存档>/datapacks/balance/data/mite/data_maps/item/fuel.json` 写入本文开头的燃料映射，打开该存档即可覆盖模组数据。也可以把 `balance` 目录内的内容打成 ZIP，确保打开压缩包后第一层能看到 `data/`。目录包和 ZIP 默认按文件名升序加载，后面的包优先。

如果只想启用指定的包，可创建 `<存档>/fish-datapacks.json`，按从低到高的优先级列出完整文件名。

```json
{"enabled":["balance","overrides.zip"]}
```

未列出的存档包关闭，列出的包缺失会中止本次打开。删除配置文件可以恢复自动发现。修改包顺序或标签后执行 `/reload`，地形生成部分仍需重开存档。原料标签变化会重新编译对应的合成和熔炼配方。远端登录限制见[阶段 37 当前进度](reload-plan.md#当前进度)。

存档包也支持 `loot_table/`、`loot_modifiers/`、`neoforge/biome_modifier/`、`neoforge/structure_modifier/`、`recipe/` 和 `advancement/`。例如，存档包中的 `data/example/recipe/shaped.json` 可以替换模组的 `example:shaped`。配方、掉落表和成就先选最高优先级的存档定义，再判断条件。若条件不成立，该定义停用。删除覆盖文件可恢复模组定义。若停用的配方仍被成就引用，整批加载会失败。

## 联机与重载

- 不调用 synced 时只读本地数据。第二个参数为 true 时，服务端要求客户端在登录时声明支持该映射。双方需约定一致的网络 Codec。
- TCP 登录后与服务端成功重载后会发送同步映射的完整快照，单次上限为 8 MiB。客户端忽略未知映射。只将允许所有连接客户端读取的字段放入网络 Codec。
- 对服务端未提供的可选映射，高级类型可通过 clientDefaults 提供默认值。断线时恢复本地快照。单人游戏内存连接共享注册表。
- 在游戏线程调用 `DataMapLoader.reload()` 重读静态注册表映射，沿用当前存档已选的包和已提交标签。加载失败保留旧快照。世界生成映射随 WorldgenPacks 会话加载，不参与静态同步，离线工具可使用 withDataMap 显式声明类型。

## 排查冲突

管理员可以执行以下命令。多个注册表使用同一个映射 ID 时，使用 list 输出的完整名称。

```text
/fish datamaps list
/fish datamaps get mite:fuel example:carbon
/fish datamaps trace minecraft:item/mite:fuel example:carbon
/fish datamaps dump
```

dump 在服务端的 `debug/data_maps/` 写入 index.json、values.json 和 history.json，记录静态映射、最终值和来源操作。可用 `-Dfish.debug.dumpDataMaps=true` 开启自动导出，用 `-Dfish.dataMaps.reportDir=路径` 更改目录。文件级条件排查可额外开启 `-Dfish.debug.dumpConditions=true`。
