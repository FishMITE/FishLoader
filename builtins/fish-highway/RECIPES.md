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

- `Ingredient` 使用 `HolderSet<Item>`。标签原料写作 `"#example:ores"`。直接集合创建时排除空气和空列表，尚未绑定的命名集合延后解析。重载时重新创建原料，不能复用上次的方块物品投影。方块标签通过 R196 注册的物品形态映射，跳过没有物品形态的成员。
- 协议 20 的 `Ingredient.CONTENTS_STREAM_CODEC` 区分普通集合与自定义原料。注册自定义类型时同时检查配方 JSON 和网络往返。熔炉、酿造和自定义属性索引在准备期读取本次待应用的成员。
- 有序合成的 `key`、无序合成的 `ingredients` 和熔炼的 `ingredient` 共用 `Ingredient.CODEC`。支持物品 ID、ID 数组、标签和自定义对象。
- `strict` 默认为 false。设为 true 时会同时检查原型默认组件，拒绝额外组件。用 `"!example:maintenance": {}` 要求组件不存在。
- `neoforge:compound` 和 `neoforge:intersection` 用 `children` 表示并集和交集。`neoforge:difference` 从 `base` 排除 `subtracted`。`neoforge:block_tag` 的 `tag` 使用不带井号的方块标签 ID。
- `neoforge:custom_display` 用 `base` 匹配，用 `display` 指定示例栈数组。每项包含 `id`，可选 `components`、`amount` 和布尔值 `fluid`。用 `CraftingRecipe.displays()` 按格读取，空白格对应空 Optional。
- 工作台保留偏移、水平镜像和 `fish:workbench_tier`。无序配方按格分配，重叠的候选会重新匹配。每个配方仅占一个原生索引位置。R196 的 `IRecipe.getComponents()` 每格只能返回一个示例，实际匹配与合成难度使用当前输入。
- 普通合成每格消耗一件。堆叠数量谓词只控制是否匹配。机器需要按量消耗时，使用 `SizedIngredient` 或 `SizedFluidIngredient` 检查数量并在机器操作中扣料。

## 产物组件与部分匹配

有序合成、无序合成和熔炼都接受 `result.components`。下面的配方只接受模型数值中至少有一项达到 2 的铜锭，产物带有说明并移除默认自定义名称。

```json
{
  "type": "minecraft:crafting_shapeless",
  "ingredients": [{
    "neoforge:ingredient_type": "neoforge:components",
    "items": "mite:copper_ingot",
    "predicates": {
      "minecraft:custom_model_data": { "floats": { "contains": [{ "min": 2 }] } }
    }
  }],
  "result": {
    "id": "minecraft:stick",
    "components": {
      "minecraft:lore": ["精制"],
      "!minecraft:custom_name": {}
    }
  }
}
```

- 原料的 `components` 精确比较所列值，`predicates` 额外检查部分字段，两者必须同时满足。`strict` 接受精确值和部分谓词覆盖的组件，拒绝其余组件，包括未声明的原型默认值。物品谓词和配方原料共用部分匹配规则。
- `minecraft:container` 的 `items` 以及 `minecraft:custom_model_data` 的 `floats`、`flags`、`strings`、`colors` 可使用 `size`、`contains` 和 `count`。例如 `{"items":{"count":[{"test":{"count":{"min":3}},"count":1}]}}` 要求恰好一格至少有三件物品。空格不计入数量。
- `predicates` 按谓词注册名解码。范围字段支持数值或含 min、max 的对象。书页、烟花爆炸、药水自定义效果、装备属性、地图标记、消耗效果及格挡减免使用集合条件。要比较完整列表，请在 `components` 里写完整组件值。
- 仅检查组件存在时可以写 `"minecraft:custom_name": {}`。有同名专用谓词时用 `"?minecraft:enchantments": {}` 明确要求组件存在。生成器的 `any(type)` 统一写出带问号的存在条件，避免后续注册的同名谓词改变含义。实体、方块和物品条件的 `components` 与 `predicates` 位于同一层。
- 产物从物品默认组件开始，一次应用全部改动。删除键的值须为 `{}`。同一组件不能同时设置与删除。数据合成和熔炼采用 `ItemStackTemplate`，JSON 数量范围为 1 至 99，默认值为 1。加载时还会检查成品实际堆叠上限。
- 在注册表生成阶段使用 `DataComponentPatch.builder().set(type, value).remove(otherType).build()` 构造组件变更，再把补丁传入产物模板。构建配方时不创建运行时物品栈。

### 类型化条件与数据生成

下面的原料要求至少一个带拖尾的星形爆炸，且飞行时长至少为两刻。

```json
{
  "neoforge:ingredient_type": "neoforge:components",
  "items": "minecraft:firework_rocket",
  "predicates": {
    "minecraft:fireworks": {
      "flight_duration": { "min": 2 },
      "explosions": { "contains": [{ "shape": "star", "has_trail": true }] }
    }
  }
}
```

在 `GatherDataRegistryEntriesEvent` 中调用 `event.recipe(ExampleRecipes::new)`。构造器接收 `BootstrapContext<Recipe<?>>`，调用 `super(context, "example")` 设置默认命名空间。下例放在 `buildRecipes()` 内，输入需要至少 10 刻的指定组冷却，产物设置为同组 25 刻。

```java
var group = Identifier.parse("example:drink");
var rules = DataComponentMatchers.builder()
        .partial(DataComponentPredicates.USE_COOLDOWN,
                new UseCooldownPredicate(MinMaxBounds.Ints.atLeast(10), Optional.of(group)))
        .build();
var small = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("example:small_drink")));
var large = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("example:large_drink")));
var patch = DataComponentPatch.builder()
        .set(DataComponents.USE_COOLDOWN, new UseCooldown(25, Optional.of(group))).build();
shapeless(RecipeCategory.MISC, new ItemStackTemplate(large, 1, patch))
        .requires(DataComponentIngredient.of(rules, small.value()))
        .save(output);
```

有序、无序配方的 `save(output)` 从产物取得默认键。字符串形式的 `save` 会应用作用域命名空间，需要保留指定命名空间时传入 `ResourceKey<Recipe<?>>`。配方不附带解锁进度。熔炼、酿造和机器配方可通过 `output.accept(key, recipe, conditions)` 直接注册，使用注册过的序列化器。

`SpecialRecipeBuilder.special(factory)` 通过无参工厂创建配方。`CustomCraftingRecipeBuilder.customCrafting(category, factory)` 向工厂传入通知设置和配方书信息。两者的字符串 ID 均按原文解析，例如 `save(output, "workshop:cut_copper")` 会保留 workshop 命名空间。

旧数据包需要重新生成或更新条件。使用 `neoforge:conditions` 数组和完整类型名，例如 `{"type":"neoforge:mod_loaded","modid":"event_peer"}`。自定义条件仍使用 Mod 注册的 ID。没有旧命名空间别名。

下例在启动游戏前生成两种条件。运行时读取流体原料时传入 `RegistryOps.forLookup(lookup)`，让目标 ID 和标签绑定到对应的流体注册表。

```java
var rules = DataComponentMatchers.builder()
        .matching(DataComponentPredicates.MINIMUM_HEAT, MinMaxBounds.Ints.atLeast(2))
        .build();
var data = new ComponentData();
var fluid = data.fluidIngredient(PredicateTargets.parse("#example:hot_fluids"), rules, false);
var item = data.itemPredicate(PredicateTargets.EMPTY, MinMaxBounds.Ints.atLeast(1), rules);
```

`itemPredicate` 只接受精确值和部分谓词。带移除项的补丁可用于物品或流体原料及配方产物。配方产物的组件改动保存在 `ItemStackTemplate` 中。战利品的 `SetComponentsFunction.setComponents` 接受 ComponentData 或补丁。

在游戏启动前生成组件条件时，可把类型声明放在独立的数据定义类中。下例的 `heat` 同时用于生成、匹配和注册。实际注册时对同一个实例调用 `registerComponentType(heat)`。

```java
var key = new ComponentData.Key<>(Identifier.parse("example:heat"), Codec.INT);
var heat = key.type(builder -> builder.networkSynchronized(ByteBufCodecs.VAR_INT));
var present = DataComponentMatchers.builder().any(heat).build();
var exact = DataComponentMatchers.builder().exact(heat, 3).build();
```

组件值或谓词需要查询动态注册表时使用 `new ComponentData(lookup)`，其中 lookup 为 `HolderLookup.Provider`。配方模板由注册表输出阶段的 RegistryOps 编码。数据包重载保留本轮的注册表快照。

`DataComponentIngredient.of(rules, items)` 和 `DataComponentFluidIngredient.of(rules, fluids)` 从匹配器构造运行期原料。部分条件不会自动合成符合要求的示例栈，需要精确控制显示时使用自定义展示。

## 配方优先级

在 `GatherDataEvent.Server` 中注册 `RecipePrioritiesProvider`。字符串路径使用输出所属 Mod 的命名空间。跨 Mod 时传入完整的 Identifier。

```java
event.addProvider((output, lookup) -> new RecipePrioritiesProvider(output, lookup) {
    @Override
    protected void start() {
        add("trim_copper", 5);
        add(Identifier.parse("other:cut_copper"), -1);
    }
});
```

调用 `replacing()` 会清空所有低层包的覆盖。运行时读取某一层失败时记录错误并继续处理后面的包，该层出错前已应用的条目仍会保留。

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

流体可以直接写 `"minecraft:water"`、`"#example:etchants"` 或 ID 数组。自定义流体原料使用 `"neoforge:fluid_ingredient_type"` 分派字段，组合原料与物品共用类型名称。组件过滤的字段用 `fluids`。例如 `{"ingredient":"#example:etchants","amount":250}` 表示 250 mB，`SizedFluidIngredient.extract` 按事务提取。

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

### 精确预览与制作结算

原生组件按物品和子类型建立候选，32767 保留通配语义。槽位展示可通过 `SlotDisplay.Entry.subtype()` 读取子类型。调用 `Recipe.displayResults()` 获取已知候选产物。砂岩和玻璃都能通过 `byOutput` 找到同一个原生沙子熔炼 ID。具体结果仍取决于输入和热量。

```java
var context = new SmeltingContext(input, heat, furnaceBlock, existingOutput, slotLimit);
var plan = context.plan(RecipeManager.current());
if (plan.ready()) {
    ItemStack added = plan.result();
    int consumed = plan.consumption();
}
```

传入真实炉型和槽位限制才能检查最高温度和大件限制。空输出用 null 表示。结果栈只包含本次增加的数量。阻塞时通过 status() 区分无配方、温度、大件、原料数量、产物不匹配和空间不足。选中首条输入匹配的配方后不再按温度降级。实际熔炼时重新求值。黏土按剩余空间缩小批次，普通数据配方整批放不下时不扣料。

```java
CraftingPlan.evaluate(new CraftingInput(grid, player), world).ifPresent(plan -> {
    ItemStack output = plan.result();
    int ticks = plan.period();
    int xp = plan.experience();
    for (int i = 0; i < plan.size(); i++) {
        int cost = plan.consumption(i);
        ItemStack leftover = plan.remainingItem(i);
    }
});
```

evaluate 返回一次配方计算的快照。未提供玩家时仅计算基础时间，经验为零。读取已经选择品质的真实菜单时使用 CraftingPlan.menu(menu)，不可制作时返回 null。不要持有计划跨重载写入物品。领取时按扣料前的输入计算余物，每个非空槽一次。抄书会返还原书。原生容器与产物相同或同类器皿相互转换时，跳过重复的空容器。工作台拆件和硬币仍按 R196 规则结算。

客户端通过 fish:crafting 发出开始、取消和完成意图。服务端给当前菜单分配操作编号并确认时长与经验。仅在有食物能量时计时，完成请求不能提前结算。完成前复核矩阵、配方版本、输出、工作台、技能和经验，再由原版结果槽发放产物并扣料。关闭菜单、切换世界或计划失效时不得继续旧操作。旧 crafting_completed 信号不再结算。

## R196 动态规则

`MiteRules.Craft` 提供玩家、菜单、原始结果、当前产物和制作网格。工作台资格从材料硬度比较开始，依次应用物品的 `meetsWorkbenchRequirement` 和工作台的 `acceptsCraft`。`meetsCraftingSkills` 接收原版技能判断。无工作台时 `bench()` 返回空。传入玩家的计划查询和菜单领取都检查技能与工作台资格。

普通制作先按每个占用格计算 `getComponentDifficulty` 相对原始组件难度的差值，再应用品质和 `getCraftingDifficulty`。维修有独立成本，不叠加组件差值。`getCraftingExperience` 保留免经验标志，普通及以下品质不扣品质经验。基础耗时经过笨拙诅咒、等级和工作台速度修正，再交给物品和玩家的 `getCraftingTicks`，最终至少 25 tick。

`MiteRules.Repair` 区分待修栈、材料栈、玩家与可选铁砧。`canCombineForRepair` 控制同物品合并，`isRepairMaterial` 控制材料，`getChainRepairCost` 单独处理锁链装备。`meetsRepairSkills` 和 `getRepairQualityLimit` 控制技能与可维修品质。同物品合并要求两栈子类型相同且都可损坏。铁砧材料槽和快捷移动按实际待修栈检查材料。合成维修在领取前重新计算。`getRepairAmount` 的单位是恢复的耐久点数，非正值会拒绝维修。`getRepairResult` 可以修改传入的结果副本，返回空表示拒绝。

燃料通过 `getFuelDuration`、`getFuelHeat` 和 `getFuelRemainder` 调整燃烧时间、热量和容器返还。输入物品的 `canSmeltIn` 与炉体的 `acceptsSmeltingInput` 共同限制炉型。`getMinimumSmeltingHeat` 可进一步提高原版、配方和 `MINIMUM_HEAT` 三者中的最高要求。手动放入和快捷移动都会按栈检查食物加工技能。自动输入也受炉体最高温度和大件限制。物品和炉体可按 `SmeltingContext` 调整 `getSmeltingTicks`，范围为 1 至 32767 tick。槽位筛选不要求已经点火。
