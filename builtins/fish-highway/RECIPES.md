# FishHighway 配方与原料

Mod 在注册阶段调用 `CraftingPacks.enable(modId)` 加载自带配方。世界数据包可以直接使用 `data/<命名空间>/recipe/<路径>.json`。配方 ID 由命名空间和路径决定。

## 根据物品组件匹配

例如，下面的无序配方需要两格铜锭，其中至少一格带有指定组件。两格可以交换，单格堆叠两枚不满足条件。

```json
{
  "type": "minecraft:crafting_shapeless",
  "ingredients": [
    "#mite:ingots/copper",
    {
      "neoforge:ingredient_type": "neoforge:components",
      "items": "#mite:ingots/copper",
      "components": { "example:maintenance": true }
    }
  ],
  "result": { "id": "minecraft:stick" }
}
```

- 有序合成的 `key`、无序合成的 `ingredients` 和熔炼的 `ingredient` 共用 `Ingredient.CODEC`。支持物品 ID、ID 数组、标签和自定义对象。
- `strict` 默认为 false。设为 true 时会同时检查原型默认组件，拒绝额外组件。用 `"!example:maintenance": {}` 要求组件不存在。
- `neoforge:compound` 和 `neoforge:intersection` 用 `children` 表示并集和交集。`neoforge:difference` 从 `base` 排除 `subtracted`。`neoforge:block_tag` 的 `tag` 使用不带井号的方块标签 ID。
- `neoforge:custom_display` 用 `base` 匹配，用 `display` 指定示例栈数组。每项包含 `id`，可选 `components`、`amount` 和布尔值 `fluid`。用 `CraftingRecipe.displays()` 按格读取，空白格对应空 Optional。
- 工作台保留偏移、水平镜像和 `fish:workbench_tier`。无序配方按格分配，重叠的候选会重新匹配。每个配方仅占一个原生索引位置。R196 的 `IRecipe.getComponents()` 每格只能返回一个示例，实际匹配与合成难度使用当前输入。
- 普通合成每格消耗一件。堆叠数量谓词只控制是否匹配。机器需要按量消耗时，使用 `SizedIngredient` 或 `SizedFluidIngredient` 检查数量并在机器操作中扣料。

## 配方优先级

在 `data/neoforge/recipe_priorities.json` 中声明覆盖。各数据包从低到高依次合并，`replace` 为 true 时清空低层条目。移除覆盖并重载即可恢复。

```json
{
  "replace": false,
  "entries": { "example:marked": 10, "example:fallback": -1 }
}
```

数值较大者先匹配。未声明时为 0，数据配方同分按 Identifier 的自然顺序排列，先比较路径，再比较命名空间。R196 的无 ID 原生配方按优先级 0 处理，同分时保留原生顺序。正优先级可以覆盖原生列表中的配方，原生独立修理逻辑仍先执行。熔炼先按输入选出配方，再检查原生热量下限、`fish:heat_level` 和产物空间。数据配方每次消耗一件，原生沙子和黏土的批量消耗仅在原生配方生效时使用。

## 注册、查询与同步

物品原料实现 `ICustomIngredient`，向 `NeoForgeRegistries.INGREDIENT_TYPES` 注册 `IngredientType`。流体原料继承 `FluidIngredient`，向 `FLUID_INGREDIENT_TYPES` 注册 `FluidIngredientType`。候选枚举必须覆盖所有可能通过谓词的类型。依赖数量、组件等栈状态时，`isSimple()` 必须为 false。

流体可以直接写 `"minecraft:water"`、`"#example:etchants"` 或 ID 数组。组合原料与物品共用类型名称。组件过滤的字段用 `fluids`。例如 `{"ingredient":"#example:etchants","amount":250}` 表示 250 mB，`SizedFluidIngredient.extract` 按事务提取。

`RecipeManager.current()` 返回已发布的配方。重载监听器用待发布资源的 `getRecipeManager()`。可按 `byKey` 查询，或用 `getRecipeFor` 搭配 `RecipeType.CRAFTING` 和 `CraftingInput`、`RecipeType.SMELTING` 和 `SingleRecipeInput`。该索引只包含有 ID 的数据配方。

远程客户端收到合成与熔炼定义、优先级和槽位过滤集合。机器完整配方留在服务端。Mod 可通过 `RegisterRecipePropertiesEvent` 注册提取器，使用 `RecipePropertySet.current(key).test(stack)` 预筛选物品类型。执行操作前仍须用完整栈匹配。工作台容器通过 `IRecipeContainer` 提供矩阵和结果栏。

自定义载荷可通过 `RegistryFriendlyByteBuf` 使用物品与流体原料、定量原料、`ItemResource`、`FluidResource`、`FluidStack` 的 `STREAM_CODEC`。空资源使用 `OPTIONAL_STREAM_CODEC`。自定义原料类型可提供独立的流编解码器，默认使用带注册表上下文的有界 JSON。物品栈走 R196 网络包的 ID 映射、共享 NBT 和组件同步规则。
