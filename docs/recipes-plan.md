# 阶段 39 · 自定义配方与 Ingredient

**当前进度　39A–O 已接入。** 阶段 37 已支持工作台、熔炉的 JSON 配方和可回滚重载。阶段 38 让配方解码能访问本轮注册表。阶段 39 让模组注册自己的配方格式和加工类型，让存档包能给模组机器添加配方，也让现有工作台、熔炉能使用组合原料。

## 第一条可用链路

[WorldgenMod](../tests/mods/worldgen/WorldgenMod.java) 用 `DeferredRegister` 注册加工类型 `workshop:cutting`、序列化器 `workshop:cut` 和 `workshop:trim`，以及原料类型 `workshop:batch`。示例用单槽输入模拟切割机。报价来自测试模组的可重载表 `worldgen_example:offer`，引用同一轮的价格表。

[ExampleData](../src/datagen/java/example/ExampleData.java) 使用 `RecipeOutput.accept(id, serializerId, mapCodec, value)` 生成以下文件。运行 `sh gradlew --offline generateWorldgenFixture` 后查看 `build/worldgen-pack-test/data/workshop/recipe/cut_copper.json`。

```json
{
  "type": "workshop:cut",
  "ingredient": { "neoforge:ingredient_type": "workshop:batch", "minimum": 2 },
  "offer": "example:copper"
}
```

[WorldgenProbe](../tests/probes/java/smoke/WorldgenProbe.java) 把这份文件放进临时存档包的 `data/example/recipe/` 目录，因此运行时 ID 为 `example:cut_copper`。另一个文件 `example:trim_copper` 用交集和并集组合原料。

1. 一枚铜锭不匹配，两枚铜锭同时命中两种格式。按 ID 先选切割配方。示例用报价决定铜粒产量，预览不扣除输入。
2. 配方文件不变，报价从 1 调到 2，完整重载后预览产量变为 2，原生配方版本保持不变。把同一批量条件写进原生无序配方会导致重载失败，已提交的机器配方仍可用。
3. `/fish reload explain recipe example:cut_copper` 显示来源、执行位置、序列化器和加工类型。`/fish reload dump` 在 `debug/reload/current.json` 输出 `recipes` 和 `machineRecipeCounts`。

机器的库存操作、加工计时和界面由模组实现。模组包内置配方仍需调用 `CraftingPacks.enable(modId)`。存档包可以直接提供文件。自定义生成器应自行校验其业务字段和引用，通用输出处理序列化器 ID、条件、作用域、重复 ID 和文件写入。

### 工作台和熔炉

原生配方可在原料位置写入下面的对象。它表示标签内除铁锭外的物品。服务端在本轮标签视图下展开，再给客户端发送物品 ID。普通字符串、标签和数组仍按原格式处理。

```json
{
  "neoforge:ingredient_type": "neoforge:difference",
  "base": "#dimension_live:live",
  "subtracted": "minecraft:iron_ingot"
}
```

[DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 在双客户端登录后新增标签和使用差集的无序合成配方，检查远端收到的产物。机器配方不进入这份公开清单。运行时原料接口使用 R196 的 `ItemStack`，自定义原料必须准确声明 `isSimple()`。机器配方可以直接用 `Ingredient.CODEC` 读取复杂原料。

## 对齐范围

对照本地 NeoForge 26.4.x 的 `Recipe.DIRECT_CODEC`、`RecipeManager`、`IngredientCodecs` 和 `ICustomIngredient`。保留 R196 的 `net.minecraft.ItemStack`、`World` 和原生配方行为。下文记录实现范围和设计约定。

| 对象 | 示例 | 职责与生命周期 |
| --- | --- | --- |
| `BuiltInRegistries.RECIPE_SERIALIZER` | `workshop:cut` | JSON 顶层 `type` 选择的 `MapCodec`，启动注册 |
| `BuiltInRegistries.RECIPE_TYPE` | `workshop:cutting` | `recipe.getType()` 决定查询分组，多个序列化器可共用，启动注册 |
| `NeoForgeRegistries.INGREDIENT_TYPES` | `neoforge:difference` | 对象原料用 `neoforge:ingredient_type` 分派，表键为 `neoforge:ingredient_serializer` |
| `RecipeHolder` | `example:cut_copper` | ID 来自文件路径，每次完整加载重建机器配方和查询索引 |

继续由 `PackResources` 和 `CraftingPacks` 管理唯一的 `recipe/` 目录。三个类型表走静态注册流程。配方条目复用游戏数据快照，避免再为同一目录声明阶段 38 的动态表。工作台和熔炉继续由 R196 执行，首版 `RecipeManager` 只查询模组机器配方，不枚举 Legacy 或原版 Java 配方。

## 39A–C · 先让机器能读到配方

**39A　类型注册。** 在 `fish-highway` 增加 `RecipeType<T>`、`RecipeSerializer<T>` 和对应键，接入 `RegistryBootstrap`、`RegisterEvent`、`DeferredRegister`、冻结及公共导出。登记现有三个序列化器 ID 和 `minecraft:crafting`、`minecraft:smelting` 两个原生类型。内置序列化器适配原有定义，模组序列化器提供 `MapCodec<T>`。禁止重复注册、晚注册和模组配方冒用原生执行类型。

**39B　配方契约和读取。** 提供 `RecipeInput`、`SingleRecipeInput`、`Recipe<I>`、`RecipeHolder<T>`。约定 `matches(input, world)` 只读，`assemble(input)` 返回独立结果栈，`getSerializer()` 和 `getType()` 必须指向已注册实例。按 R196 处理空槽，空输入不匹配。先用单个物品 ID 做示例。打开存档时，在候选查询下按序列化器解码并检查返回的序列化器身份，错误附带配方 ID、来源和字段。

保留模组 `CraftingPacks.enable(modId)`、存档覆盖、条件为假屏蔽低层及同层重复检查。原生和机器共用 ID 空间，先选文件再分派。将现有 `cooking_time` 等禁用字段、固定产物和严格回编码检查限定在旧格式内。自定义字段由模组 Codec 校验。

**39C　服务端查询。** 在 `ReloadableServerResources` 中持有不可变机器索引，随现有快照发布。通过 `ReloadableServerResources.current().getRecipeManager()` 读取同一版本的 `byKey`、按类型枚举和 `getRecipeFor(type, input, world)`。同类型按配方 ID 升序取首个命中。消费前按当前版本和真实输入重新匹配，跨重载只缓存 ID。未打开存档时沿用服务端资源入口的无会话行为。

```java
// 测试模组在服务端预览切割结果，CUTTING 为延迟注册的加工类型
var input = new SingleRecipeInput(stack);
var manager = ReloadableServerResources.current().getRecipeManager();
var preview = manager.getRecipeFor(CUTTING.get(), input, world)
        .map(holder -> holder.value().assemble(input));
```

**验收**　外部模组用两种格式注册到同一加工类型。命中顺序稳定，存档覆盖产量后能取到新结果，未知序列化器失败时保留旧结果。

## 39D–F · 统一原料表达

**39D　兼容旧输入。** 新增运行时 `Ingredient`，支持物品 ID、`#标签` 和旧的物品 ID 数组。保留 `CraftingDefinition.Ingredient` 的构造器、工厂、旧 JSON 及无游戏环境的 datagen 路径。原生配方读到扩展原料后，先解析为可枚举的物品选择，再交给现有定义校验。普通输入保持原来的编码和顺序。

**39E　自定义原料。** 新增 `IngredientType<T>`、`ICustomIngredient` 和原料类型注册表。支持 `test(stack)`、`items()`、`isSimple()`、`getType()`、`toVanilla()`。实现须具备值相等语义，测试不得修改栈。简单原料的成员列表必须与匹配结果等价。复杂原料的候选项只用于枚举，匹配必须检查真实栈。用一个依赖栈状态的模组原料验证相同物品可以得到不同结果。

**39F　组合。** 提供 `neoforge:compound`（并集）、`neoforge:intersection`（交集），两者使用 `children`，以及 `neoforge:difference`（差集），使用 `base` 和 `subtracted`。允许嵌套，限制递归深度和节点总数。只要子项有复杂匹配就保留谓词，不能用默认栈试算后删除可能匹配的成员。拒绝无子项、未知类型、缺失必需标签和最终为空的原料。

## 39G–I · 接入 MITE 和动态数据

**39G　工作台。** 有序的 `key` 和无序的 `ingredients` 都接受简单对象原料。使用本轮标签展开，去重并按物品资源 ID 稳定排序，保留空格和重复槽位的语义。复用 `CraftingPacks.expand` 的容量预检与 `NativeRecipes` 的撤销记录。复杂原料在编译时指出配方和槽位，拒绝把 NBT、组件或耐久谓词降成物品 ID。

**39H　熔炉与成就。** 熔炉同样只接收简单原料，沿用按物品槽位查重、沙子特例、最低火力及输出上限。成就奖励仍只引用已有原生输出索引，制作触发器仍需真实工作台配方。存档包把被引用的工作台配方换成机器配方时，在写原生表前报告引用错误。机器完成事件和解锁机制留给后续需求。

**39I　动态引用。** 在机器示例中用 `RegistryFixedCodec.create(offers)` 读取 `Holder<Holder<Integer>>`。启动基线只有静态表，需在对机器文件求条件和解码前按已注册的序列化器分流。机器文件在打开存档或完整重载时才求条件、解码。被条件排除的未知类型仍遵守先过滤再报错的规则。原生扩展原料首版限定为静态物品和本轮物品标签可解析的形式。只刷新 Data Maps 时保留配方快照。

## 39J–L · 重载与客户端

```text
选中资源并判断条件 → 在候选注册表下解码
  ├─ 机器配方 → 构建服务端查询索引
  └─ 原生配方 → 编译原生计划 → 校验成就 → 预编码公开数据
两路准备成功 → 必要时切换原生表 → 一次发布完整快照
```

**39J　分开判断复用。** 现有 `CraftingPacks.prepare` 在清单和已读标签相同时复用整个状态。将判断限制在原生计划，比较时包含扩展原料解析结果。机器索引每次完整加载都重新构建，避免相同文件持有上一轮报价。只改机器配方时保留 `NativeRecipes` 身份、合成窗口版本和难度索引，避免重复执行构造器。失败时两个分支一起保留旧版。

**39K　同步公开配方。** `RegistryLayout` 的启动摘要、`requiresDefinitionSync()` 和 `ReloadWire` 继续使用原生清单。扩展简单原料由服务端转成旧格式的单个 ID 或 ID 数组，普通配方沿用原样。客户端按现有 `PackResources.remote` 路径重放，拒绝远端机器类型或未展开的对象原料。机器配方、报价、私有字段都不进入清单。机器数据变化仍可推进整轮版本并沿用现有确认流程。

**39L　生命周期。** 完整重载、移除覆盖、切档、断线分别核对查询与原生安装状态。内存连接复用服务端发布，远端只重算公开配方。原生计划变更时沿用窗口刷新与取出前版本检查。用现有双客户端探针核对一次标签变化前后的实际合成结果及机器数据缺席。

## 39M–O · 模组接入和收尾

- **39M　数据生成。** 为 `RecipeOutput` 和包装器补充显式序列化器 ID、数据 Codec 和数据值的输出路径，支持条件、上下文和重复 ID 检查。让原生扩展原料也能生成对象格式。旧构建器保留原有引用检查。自定义类型通过自己的 Codec 校验字段。示例使用测试模组的报价键，生成时无需初始化 MITE 的物品数组。
- **39N　诊断。** 扩展 `/fish reload explain recipe example:cut_copper` 和 `dump`，显示来源、序列化器、加工类型、执行位置、原生展开数量及失败字段。机器配方按类型汇总。诊断不要求重新执行模组的匹配逻辑。
- **39O　轻量验收。** 复用外部模组启动探针，直接读取生成的示例，覆盖报价单独变化、缺失引用回滚、复杂原料的机器匹配及工作台拒绝。联机只跑 39L 的场景，沿用阶段 37 的原生回滚覆盖，不重复做压力测试。

首版不引入配方书、自动摆放、流体原料、机器 UI、自定义机器配方全量下发，也不改写 R196 的工作台匹配和扣料算法。后续若需要让复杂谓词进入原生工作台，先单独验证匹配、难度、扣料、剩余物和客户端预测的一致性。

相关设计见[阶段 37](reload-plan.md)和[阶段 38](datapack-registries-plan.md)。
