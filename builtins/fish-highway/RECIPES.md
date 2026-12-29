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

数值较大者先匹配。未声明时为 0，数据配方同分按 Identifier 的自然顺序排列，先比较路径，再比较命名空间。R196 原版配方默认优先级为 0，同分时先按原生顺序匹配，再匹配数据配方。特殊修理使用 `minecraft:native/repair`，默认排在同分的普通原版合成之前，也可以单独调整优先级。熔炼先按输入选出配方，再检查原生热量下限、`fish:heat_level` 和产物空间。数据配方每次消耗一件，原生沙子和黏土的批量消耗仅在原生配方生效时使用。

## 注册、查询与同步

物品原料实现 `ICustomIngredient`，向 `NeoForgeRegistries.INGREDIENT_TYPES` 注册 `IngredientType`。流体原料继承 `FluidIngredient`，向 `FLUID_INGREDIENT_TYPES` 注册 `FluidIngredientType`。候选枚举必须覆盖所有可能通过谓词的类型。依赖数量、组件等栈状态时，`isSimple()` 必须为 false。

流体可以直接写 `"minecraft:water"`、`"#example:etchants"` 或 ID 数组。组合原料与物品共用类型名称。组件过滤的字段用 `fluids`。例如 `{"ingredient":"#example:etchants","amount":250}` 表示 250 mB，`SizedFluidIngredient.extract` 按事务提取。

`RecipeManager.current()` 返回已发布的配方。重载监听器用待发布资源的 `getRecipeManager()`。可按 `byKey` 查询，或用 `getRecipeFor` 搭配 `RecipeType.CRAFTING` 和 `CraftingInput`、`RecipeType.SMELTING` 和 `SingleRecipeInput`。索引包括原生、代码和数据配方。注册期可调用 `RecipeManager.register(id, factory)`，每次重载由工厂构建新配方，数据包中的同名定义优先。自定义机器需先向 `RECIPE_TYPE` 和 `RECIPE_SERIALIZER` 注册，完整定义只在服务端使用。

### 原版覆盖与查询

用 `getRecipes()`、`recipeMap().byType(type)` 或 `byOutput(item)` 查找 ID。原生合成 ID 使用产物、形状、原料和实现类生成，重复签名按注册顺序加后缀。原生熔炼 ID 使用输入的命名空间与路径。同名 JSON 可替换配方。要禁用沙子熔炼，在 `data/minecraft/recipe/native/smelting/minecraft/sand.json` 写入 `{"type":"fish:remove"}`。移除文件并重载即可恢复。

```java
var check = RecipeManager.createCheck(RecipeType.SMELTING);
var input = new SingleRecipeInput(new ItemStack(Block.sand, 4), 1);
check.getRecipeFor(input, world).ifPresent(holder -> {
    var output = holder.value().assemble(input);
    int cost = holder.value().consumption(input, 0);
});
```

`createCheck` 缓存当前代候选列表，每次重验完整输入，重载后自动切换。省略热量表示只查询配方。黏土批量按空输出槽估算，实际熔炼还会限制在输出槽剩余空间内。`byInput`、`byOutput` 用于查找候选，动态配方可能没有固定产物。用 `getRecipesFor` 查询所有匹配项，传入 `CraftingInput(grid, player)` 可保留修理上下文。调用 `assemble` 获取实际产物，`getRemainingItems` 返回按槽排列的剩余物，空槽为 null。

远程客户端收到合成与熔炼定义、优先级和槽位过滤集合。机器完整配方留在服务端。Mod 可通过 `RegisterRecipePropertiesEvent` 注册提取器，使用 `RecipePropertySet.current(key).test(stack)` 预筛选物品类型。执行操作前仍须用完整栈匹配。工作台容器通过 `IRecipeContainer` 提供矩阵和结果栏。

自定义载荷可通过 `RegistryFriendlyByteBuf` 使用物品与流体原料、定量原料、`ItemResource`、`FluidResource`、`FluidStack` 的 `STREAM_CODEC`。空资源使用 `OPTIONAL_STREAM_CODEC`。自定义原料类型可提供独立的流编解码器，默认使用带注册表上下文的有界 JSON。物品栈走 R196 网络包的 ID 映射、共享 NBT 和组件同步规则。
