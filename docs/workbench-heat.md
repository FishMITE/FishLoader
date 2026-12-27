# 工作台等级、熔炉和燃料

在模组事件总线上注册等级和方块。以下代码使用 `net.minecraft.world.level.block` 下的 `WorkbenchTier`、`WorkbenchBlock` 和 `FurnaceBlock`。两端需要安装提供相同等级定义的模组。示例使用已有的 `bus` 和模组材料 `titanium`。

```java
var tiers = DeferredRegister.create(Registries.WORKBENCH_TIER, "example");
tiers.register("titanium", () -> new WorkbenchTier(titanium, 0.8f));
var blocks = DeferredRegister.createBlocks("example");
var items = DeferredRegister.createItems("example");
var bench = blocks.register("bench", () -> new WorkbenchBlock(Identifier.parse("example:titanium")));
items.registerSimpleBlockItem(bench);

var pair = new FurnaceBlock.Pair(Identifier.parse("example:kiln"), Identifier.parse("example:lit_kiln"), 5);
items.registerSimpleBlockItem(blocks.register("kiln", pair::idleBlock));
blocks.register("lit_kiln", pair::litBlock);
tiers.register(bus);
blocks.register(bus);
items.register(bus);
```

方块注册时按名称引用等级，注册事件结束后检查引用和炉体配对。熔炉只给未点燃状态注册物品。默认外观继承原版工作台和圆石熔炉。模组可继承方块类自定义外观。

## 工作台配方

有序和无序配方均支持 `fish:workbench_tier`。未指定时保留 R196 的材料推导。指定时用该等级材料的 durability 作为最低要求，相同硬度可以互相替代。工作台速度加成与配方难度独立，示例的 0.8 表示速度加成 80%。原版等级位于 `mite` 命名空间，包括 flint、obsidian、copper、silver、gold、iron、ancient_metal、mithril 和 adamantium。

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": ["TT", " S"],
  "key": {"T": "example:titanium", "S": "minecraft:stick"},
  "fish:workbench_tier": "example:titanium",
  "result": {"id": "example:hammer"}
}
```

Datagen 在 ShapedRecipeBuilder 或 ShapelessRecipeBuilder 上调用 `workbenchTier(Identifier.parse("example:titanium"))`。模组内置配方沿用 `CraftingPacks.enable(modId)`。配方与燃料数据可重载，新增等级和炉体需要重启。

## 热量

炉体上限、燃料热量和配方最低热量均为 1 到 127，和 R196 存档及热量同步包的有符号字节兼容。有效热量须达到配方要求且不能超过炉体上限。配方不能降低原版材料的最低温度。燃烧时间单位为刻，超过 32767 时另存整数并拆分进度同步。

在 `data/mite/data_maps/item/fuel.json` 中添加[燃料映射](data-maps.md)。

```json
{"values":{"example:zinc":{"burn_time":90000,"heat_level":5}}}
```

熔炼配方放在 `data/example/recipe/titanium.json`，Datagen 使用 `SimpleCookingRecipeBuilder.heatLevel(5)`。

```json
{
  "type":"minecraft:smelting",
  "ingredient":"example:tin",
  "fish:heat_level":5,
  "result":{"id":"example:titanium"}
}
```

## 验证

运行 `sh gradlew --offline registryLaunchTest --tests '*LaunchTest.registryServerData'`。示例注册见 [HighwayMod](../tests/mods/highway/HighwayMod.java)，临时存档包、炉体配对、材料门槛、长燃料读档和错误重载回滚见 [SmeltingChecks](../tests/probes/java/smoke/SmeltingChecks.java)。测试直接调用熔炼和配方匹配，并未模拟玩家在世界里摆放方块。
