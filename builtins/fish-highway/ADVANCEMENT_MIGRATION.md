# Advancement 直接对齐 NeoForge 26.4 与 MITE 成就迁移

**实施状态**　已删除旧进度 API 和兼容入口。A1–A3 的代表性流程已通过启动和服务器测试。A4 已迁移 62 份定义与五页界面，A5 已接入部分标准触发器。以下按本地 NeoForge 26.4.x 的 Minecraft 26.4.1 patched 源码核对。旧存档迁移及网络协议不在范围内。

### 当前验收结果

| 检查 | 已验证 | 范围限制 |
| --- | --- | --- |
| 外部 Mod | [同一份源码](../../src/main/test/mods/highway/AdvancementContract.java) 在 FishLoader 和 NeoForge 编译。两侧对同一份 JSON 生成、解码、再编码，比较 OR 分组、空条件省略、经验和遥测标志 | 条件注册、自定义触发器、查询和撤销覆盖编译。外部触发器响应高级工具事件的运行测试在 FishLoader 执行 |
| 个人进度 | [启动测试](../../src/main/test/probes/java/smoke/AdvancementChecks.java) 验证两人隔离、真实配方匹配及取物、重复、撤销、NBT 读写、奖励连锁和溢出。命令支持 only、from、until、through、everything | R196 缺少配方书和函数管理器，加载时拒绝非空的 recipes 和 function 奖励 |
| 重载 | [ReloadChecks](../../src/main/test/probes/java/smoke/ReloadChecks.java) 验证覆盖工具条件后村庄位仍有效、失效引用回滚、定义删除及恢复 | 进度监听在下次访问时切换到新管理器 |
| R196 服务器 | [新建和重开](src/worldgenHost/java/example/WorldServerRoundTripTest.java) 覆盖实体拾取、工具能力、附魔台双路径、书架首获持久化、地幔挖掘和视线、骑乘、食用、酿造取物、昼夜入睡规则、tick 和位置 | 使用真实世界和 ServerPlayer，连接在内存中模拟。工具、附魔台和书架从构造好的结果槽取物，未逐个走原料配方 |
| 内置节点 | 62 项逐个验证 ID 和原生统计入口。57 项使用动作，另 5 项须匹配拾取或合成产物。地幔的两个动作共用一个 OR 组。[界面测试](../../src/main/test/probes/java/smoke/AdvancementScreenChecks.java) 检查五页数量、双父提示、隐藏节点、Toast 与窗口布局 | 尚未对 62 项逐个执行完整的游戏操作、近似反例和重复操作 |
| 标准触发器 | 已注册 10/58 个键。其中 inventory_changed、recipe_crafted、brewed_potion、consume_item、started_riding、slept_in_bed、location、tick 有宿主入口 | impossible 按定义不自动触发。crafter_recipe_crafted 只有数据模型。其余 48 项未注册，见附录 B |

### 复现方法

从 FishLoader 根目录运行。将 NEO 指向准备好 patched 源码的 NeoForge 26.4.x 工作区。首次运行需要 Gradle 下载依赖和游戏资源。

```sh
FISH="$PWD"
NEO="$(cd ../../NeoForge-26.4.x && pwd)"
bash gradlew :builtins:fish-highway:jar :builtins:fish-highway:test \
  :builtins:fish-highway:worldgenRoundTrip checkBuiltinIndex launchTest \
  --tests '*LaunchTest.highwayBeforeGameWithoutLegacy' --tests '*LaunchTest.registryServerData'
(
  cd "$NEO" || exit 1
  bash gradlew --no-configuration-cache -Dfishloader.root="$FISH" \
    -I "$FISH/gradle/dev/advancement-contract.gradle" \
    :neoforge:checkAdvancementContract :tests:junitTest --tests '*AdvancementCodecTest'
)
python3 gradle/dev/advancement-signatures.py "$NEO" > build/advancement-signatures.txt
```

[签名脚本](../../gradle/dev/advancement-signatures.py) 用 `javap -protected` 对比编译产物中的进度模型、触发器、谓词、服务端管理器、命令、生成器、事件及扩展。输出 missing 和 extra，包含内部公开类型、重载、泛型和编译器生成的桥接方法。脚本用于列出差异，退出成功只表示比较已执行。

本次扫描上游 200 个类型，FishLoader 87 个，81 个同名，其中 25 个签名集合完全相同。缺少的 119 个类型包括 74 个触发器相关类型与 45 个谓词相关类型，含嵌套类型。差异还包括 R196 的 ServerPlayer、Item 和 InventoryPlayer 包名，PlayerAdvancements 的存储接口，以及本次排除的网络 Codec。不能据此宣称完整源码或二进制兼容。下文列出目标契约和验收标准。

## 1. 先决定什么算完成

目标是让数据包作者能替换一项成就的条件，Mod 能增加触发器，MITE 的世界规则仍按各自的玩法执行。**用一套 Advancement 判定个人进度，单独记录世界首获，保留游戏行为自身的副作用。**

以制作高级工具为例，R196 的 `SlotCrafting.onCrafting` 在工具能开采黑曜石时授予 `buildBetterPickaxe`，同时设置村庄条件位 16。如果工具还对秘银块有效，同一次制作也能授予 `crystalBreaker`。这决定了代码与数据的分工。

| 问题 | 由谁回答 | 数据包改动的效果 |
| --- | --- | --- |
| 这次到底做出了什么工具 | 合成结算点提供实际产物和消耗的材料 | 不从预览槽或玩家当前手持物推断 |
| 大家能否用另一种工具完成进度 | 两份进度 JSON 各自匹配本次制作 | 可只替换其中一个条件，两个节点可同时完成 |
| 谁在本世界最先完成，在哪一天 | 世界首获记录 | 修改条件后保留已发生的首获事实 |
| 世界是否满足村庄的工具条件 | R196 合成分支继续调用 `WorldInfo.fullfillVillageCondition` | 修改、移除或用命令授予进度均不改变该条件 |

另一个方向也要保留。`WeightedRandomChestContent.tryAddArtifact` 会读取世界的 `bookcase` 解锁状态。该查询应读取世界首获记录。甲完成后，乙在同一世界也能满足这项检查，乙自己的进度仍为空。

## 2. 以 NeoForge 26.4 公开 API 为准

**一次性删除 Highway 旧进度 API。** 所有调用方直接使用本地 NeoForge 26.4.x 补丁后的包名、类型、泛型、可见性、构造器、重载和返回值。旧 Mod 需要改源码并重新编译，旧进度数据需要重新生成。没有过渡版本、同名转发类、`@Deprecated` 外壳、双 Codec、字段别名或自动转换。上游自身标记弃用的签名仍按该版本源码处理。

对照基准为 `projects/neoforge/src/main/java/net/minecraft/` 下的 `advancements/`、`data/advancements/`、`core/registries/`、`resources/RegistryDataLoader.java` 和 `server/`，以及 `src/main/java/net/neoforged/neoforge/` 下的扩展、事件和数据生成接口。以下均为实施目标。涉及旧文件的链接用于定位待删除或改写的代码。

### 2.1 一次切换的范围

| 当前依赖 | 处理方式 |
| --- | --- |
| `AdvancementDefinition` 及嵌套的 `Display`、`Frame`、`Criterion` | 整个文件删除。删除快捷构造器、`inventory` / `crafted` 工厂、手写字符串分派和独立校验器。发布物中不再出现这些类 |
| [Registries](src/main/java/net/minecraft/core/registries/Registries.java)、[AdvancementProvider](src/main/java/net/minecraft/data/advancements/AdvancementProvider.java)、[AdvancementSubProvider](src/main/java/net/minecraft/data/advancements/AdvancementSubProvider.java)、[DatapackBuiltinEntriesProvider](src/main/java/net/neoforged/neoforge/common/data/DatapackBuiltinEntriesProvider.java) | 注册键、bootstrap、输出、条件、引用校验和读回全部用 `Advancement`。删除按旧类型判断的写盘分支和旧 Codec 注册 |
| `AdvancementPacks` | 删除该类及 `State`、`Goal`、`Holder`、`Progress`。移除 `enable`、`definitions`、`order`、`obtained`、`crafted`、`scan`、`highway$progress` 等入口。清理所有编译依赖，包括旧同步代码对旧模型的引用。无需维护原协议 |
| [GameData](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/GameData.java)、[DataFiles](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/DataFiles.java) | 进度走可重载注册表。已挂载数据包中的进度自动参与加载，使用资源包优先级和 NeoForge 条件。删除进度专用的 Mod 白名单和二次启用步骤。配方侧是否启用沿用其独立规则 |
| [AdvancementTab](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/advancements/AdvancementTab.java)、[AdvancementsScreen](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/advancements/AdvancementsScreen.java)、Toast 和图标 | 只消费新树、`AdvancementHolder`、`DisplayInfo` 和 `AdvancementProgress`。删除旧定义和原生 `Achievement` 各自建树的逻辑。分页、拖动和世界首获视图留在宿主界面内部 |
| [HighwayExports](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java)、[ExampleData](../../src/main/test/datagen/java/example/ExampleData.java)、[HighwayMod](../../src/main/test/mods/highway/HighwayMod.java)、[EventProbe](../../src/main/test/mods/highway/EventProbe.java) 及测试 | 同批更新导出、导入、生成物、Mixin 和断言。删除 `AdvancementPacks.enable("highway_example")`。条件包测试直接查本轮的进度注册表或管理器 |

### 2.2 公开类型与调用约定

| 范围 | 26.4 约定 |
| --- | --- |
| `net.minecraft.advancements` | `Advancement` 的记录分量依次为 `Optional<Identifier> parent`、`Optional<DisplayInfo> display`、`AdvancementRewards rewards`、`Map<String, Criterion<?>> criteria`、`AdvancementRequirements requirements`、`boolean sendsTelemetryEvent`、`Optional<Component> name`。六参构造器从展示信息计算名称。`AdvancementHolder(Identifier id, Advancement value)` 按 ID 比较并计算哈希，支持 `wrap(Holder.Reference<Advancement>)` |
| 展示与奖励 | `DisplayInfo` 使用 `ItemStackTemplate`、两个 `Component`、`Optional<ClientAsset.ResourceTexture>`、`AdvancementType` 和三个展示开关。`AdvancementRewards` 提供 `experience`、`HolderSet<LootTable> loot`、`List<ResourceKey<Recipe<?>>> recipes`、`Optional<CacheableFunction> function` 及对应 Builder。宿主执行限制见第 4 节 |
| 构建与注册 | `Advancement.Builder.advancement()` 默认开启遥测标志，`recipeAdvancement()` 默认关闭。提供 `parent`、`rootDisplay`、`display`、`rewards`、`addCriterion`、`requirements`、`sendsTelemetryEvent`、`build`、`save` 的上游重载。`build(Identifier)` 只构建，`save` 注册后返回 `AdvancementHolder`。标志作为数据保留，本文不设计遥测上报 |
| NeoForge 扩展 | `net.neoforged.neoforge.common.extensions.IAdvancementBuilderExtension` 提供 `save(BootstrapContext<Advancement>, Identifier)` 及带 `ICondition...` 的重载，Builder 本身提供字符串重载。`AdvancementHolderExtension` 提供 `register(BootstrapContext<Advancement>, ICondition...)`。条件随注册项进入输出 |
| 数据生成 | `DatapackRegistryGatherer.advancement(AdvancementSubProvider.Factory, AdvancementSubProvider.Factory...)` 创建 `AdvancementProvider`，实现 `SingleRegistryBootstrap<Advancement>`。`Factory.create(BootstrapContext<Advancement>)` 返回子生成器，再调用 `generate()`。对齐受保护的 `output`、`damageTypes` 和 `isProjectile()`，补齐伤害类型查询依赖 |
| 注册表 | `Registries.ADVANCEMENT` 的类型为 `ResourceKey<Registry<Advancement>>`，在 `RegistryDataLoader.RELOADABLE_REGISTRIES` 使用 `Advancement.CODEC`。`Registries.TRIGGER_TYPE` 的类型为 `ResourceKey<Registry<CriterionTrigger<?>>>`，对应内置表 `BuiltInRegistries.TRIGGER_TYPES` |
| 服务端 | `MinecraftServer.getAdvancements()` 返回 `net.minecraft.server.ServerAdvancementManager`。该管理器从 `HolderLookup.Provider` 构建，提供 `get(Identifier)`、`tree()`、`getAllAdvancements()`。`ServerPlayer.getAdvancements()` 返回 `net.minecraft.server.PlayerAdvancements`，通过 `getOrStartProgress(AdvancementHolder)`、`award(AdvancementHolder, String)`、`revoke(AdvancementHolder, String)` 操作个人进度。后两者同步返回本次是否改变条件 |
| 树与进度 | `AdvancementTree` 和 `AdvancementNode` 组织主父关系。`AdvancementProgress.update(AdvancementRequirements)` 按名称维护 `CriterionProgress`。完成情况、比例、文本和剩余条件分别通过 `isDone()`、`getPercent()`、`getProgressText()` 和 `getRemainingCriteria()` 查询 |

R196 的实体、物品、背包和服务器类型是实施依赖。先核对映射后的完整签名和宿主方法注入点，缺失的 26.4 类型或成员列为待补项。禁止用 `Object`、裸泛型、原生 `IRecipe` 或 Highway 自有参数替换公开签名。MITE 的首获、分页和专属触发器独立实现，不给标准记录增加字段。

### 2.3 示例 Mod 的目标写法

以下示例由 `event.advancement(ExampleAdvancements::new)` 注册。它同时覆盖 `BootstrapContext` 查询、触发器工厂、Identifier 重载和奖励构建。`example:shaped` 由同一轮配方 bootstrap 提供。

```java
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.triggers.RecipeCraftedTrigger;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.advancements.AdvancementSubProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

final class ExampleAdvancements extends AdvancementSubProvider {
    ExampleAdvancements(BootstrapContext<Advancement> output) {
        super(output);
    }

    @Override
    public void generate() {
        var key = ResourceKey.create(Registries.RECIPE, Identifier.parse("example:shaped"));
        var recipe = output.lookup(Registries.RECIPE).getOrThrow(key);
        Advancement.Builder.recipeAdvancement()
            .addCriterion("make", RecipeCraftedTrigger.TriggerInstance.craftedItem(HolderSet.direct(recipe)))
            .rewards(AdvancementRewards.Builder.experience(5))
            .save(output, Identifier.parse("example:make_shaped"));
    }
}
```

正式示例另需覆盖 `example:copper` 的两个 `InventoryChangeTrigger.TriggerInstance.hasItems(...)` 条件和 `Strategy.OR`、`example:craft` 的两个独立配方条件和默认 AND，以及 `example:peer` 的 `save(output, id, conditions...)`。根节点用 `rootDisplay`，子节点用 `parent(rootHolder)` 和 `display`。条件未满足的可选 Mod 引用按输出条件校验。

### 2.4 数据定义与校验

- 定义使用 `data/<namespace>/advancement/<path>.json`。资源 ID 由路径给出。Builder、手写包和 Datagen 使用同一 Codec。`recipe_crafted` 要求 `recipes`，可选 `player` 和 `ingredients`。仅有旧字段 `recipe_id` 的输入缺少必填项，解码失败。
- `criteria` 非空。省略 `requirements` 时按 `AdvancementRequirements.allOf` 生成，组内任一满足，组间全部满足。引用名集合必须与条件名集合相同。空组按上游 `validate` 和 `test` 处理。例如 `[["a"], []]` 对唯一条件 `a` 可通过 26.4.1 的名称校验，但始终无法完成。界面分母取组数。
- `display` 可省略。无展示节点能判定、发奖励和作为父节点。可见根必须有背景，子节点不能声明背景。有展示时要求图标，去掉从首个 criterion 猜图标的逻辑。`hidden` 只影响展示。
- `parent` 负责树结构和命令遍历。父节点未完成时，子节点照常监听。上游 `AdvancementTree.addAll` 对无法挂接的节点记录错误，`ServerAdvancementManager` 对谓词验证问题记录警告。生成阶段单独报告缺父和循环路径。运行时区分这些诊断和注册表解码失败，禁止把所有诊断一律升级为整包失败。
- 删除现有 JSON 回编码后逐字段比较。默认值、可选字段和额外字段均按对应 Codec 处理。对确实无法解码的输入，报告包来源、进度 ID、条件名及字段路径。

下面两份目标 JSON 展示不同的判定。第一份展示第 2.3 节示例的核心字段，省略自动推导的要求和默认值。这是无展示的合成进度，完成一次指定配方获得 5 点经验。示例假设 `example:shaped` 已由同一包提供。

```json
{
  "criteria": {
    "make": {
      "trigger": "minecraft:recipe_crafted",
      "conditions": { "recipes": ["example:shaped"] }
    }
  },
  "rewards": { "experience": 5 }
}
```

第二份对应 `data/mite/advancement/husbandry/kill_cow.json`。R196 实际检查捡起皮革。玩家从箱子里取出皮革，或击杀牛却没有捡起皮革，都不应完成。这里的 `mite:item_picked_up` 是提议新增的通用拾取触发器。

```json
{
  "parent": "mite:adventure/build_club",
  "display": {
    "icon": { "id": "minecraft:leather" },
    "title": { "translate": "advancements.mite.kill_cow.title" },
    "description": { "translate": "advancements.mite.kill_cow.description" }
  },
  "criteria": {
    "pickup": {
      "trigger": "mite:item_picked_up",
      "conditions": { "item": { "items": "minecraft:leather" } }
    }
  }
}
```

## 3. 从游戏动作到条件

- `net.minecraft.advancements.triggers` 中的 `Criterion<T extends CriterionTriggerInstance>` 持有 `CriterionTrigger<T> trigger` 和 `T triggerInstance`。`CriteriaTriggers.CODEC` 按内置表的注册名分派，`Criterion.CODEC` 用各类型的 `codec()` 处理 `conditions`。自定义触发器按 `Registries.TRIGGER_TYPE` 注册，用 `createCriterion(T)` 构建条件。未知注册键按 Codec 报错。
- `CriterionTriggerInstance` 位于 `net.minecraft.advancements`，提供 `validate(ValidationContextSource)`。`SimpleCriterionTrigger.SimpleInstance.player()` 返回 `Optional<Holder<LootItemCondition>>`。`SimpleCriterionTrigger.trigger(ServerPlayer, Predicate<T>)` 通过 `PlayerAdvancements.getTriggerMapForType(this)` 查询 `TriggerInstanceKey(AdvancementHolder advancement, String criterion)` 对应的实例。先匹配动作，再用玩家上下文匹配 `player`。按用途使用 [ADVANCEMENT_ENTITY、ADVANCEMENT_LOCATION](src/main/java/net/minecraft/world/level/storage/loot/parameters/LootContextParamSets.java)。
- 删除 `net.minecraft.advancements.criterion` 旧包导出。[ItemPredicate](src/main/java/net/minecraft/advancements/predicates/ItemPredicate.java)、`MinMaxBounds`、`DamageSourcePredicate` 等迁入 `net.minecraft.advancements.predicates`，`EntityPredicate`、`MovementPredicate` 等迁入其 `entity` 子包。同步改写 Loot、附魔、组件、配方和 Mod，按上游 `ItemPredicate.test(ItemInstance)` 调用。旧包专有的辅助类型移入实现内部或删除。

### 第一批接入点

| 触发器 | 取值和时机 | 必须区分的行为 |
| --- | --- | --- |
| `minecraft:inventory_changed` | 槽位变更提交时记录变化堆栈。单个物品谓词匹配变化栈，多个谓词检查当时背包，同一栈可满足多个谓词。按需统计占用、满槽和空槽 | 拾取后同 tick 消耗仍能触发。覆盖直写槽位、合并、拆分和快捷移动，删除 [每 tick 扫描](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/runtime/PlayerAdvancementMixin.java) |
| `minecraft:recipe_crafted` | 扣料前复制这一次实际消耗的各输入栈，成功结算后用配方键派发。每个材料谓词从剩余输入中取走一个匹配项 | 一个输入不能同时匹配两项材料。预览、拒绝取出、过期结果不触发。批量操作按实际制作次数计算 |
| `mite:crafted_item` | 同次结算提供最终产物，匹配物品、工具能力和 MITE 分类 | 多配方同产物、没有稳定配方键的原生制作也能判断。保留 R196 分支顺序及同次多项命中 |
| `mite:item_picked_up` | 在 `EntityItem` 成功放入玩家背包后派发。用插入前的物品快照和实际转入数量 | 满包失败不派发，部分拾取只计转入量。普通槽位搬运、奖励直接进包不派发 |
| `mite:furnace_result_taken`、`minecraft:brewed_potion` | 玩家实际取出时检查产物，分别取熔炉和酿造台的结果 | 机器完成、自动化抽取和玩家领取分开。酿造台的普通水瓶应作反例 |
| `minecraft:impossible` | 只接受显式授予 | 可独立验证命令、撤销与奖励，无需伪造游戏事件 |

每个玩家只注册当前未完成进度中尚未获得的条件。派发先收集匹配项，再逐项授予，避免遍历时删监听器。完成后移除该进度的全部监听器，撤销后按剩余条件重建。换玩家实体时解除旧引用并绑定新实体，离开世界时清理。周期性位置、探索判定只运行有对应监听器的检查。

### 定义重载

1. 在 [GameData](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/GameData.java) 准备阶段让战利品、配方和进度共享本轮 RegistryOps 和 Lookup。为 [Recipe.LIST_CODEC](src/main/java/net/minecraft/world/item/crafting/Recipe.java) 提供本轮配方 Holder 查询，不能只传现有的 `craftingIds` 或从全局取上轮 RecipeManager。
2. 条件过滤后解析全部定义，验证引用、父子图、奖励与触发器上下文，注册表绑定完成后构造 `ServerAdvancementManager`，由它建立 `AdvancementTree`。即使 JSON 不变，标签或配方集合变化也需要重绑。准备失败时，当前树、进度、监听器和奖励保持原样。
3. 提交成功后清理旧监听器，按 ID 换用本轮 holder 并按条件名称保留完成时间。同 ID 的 holder 相等，须避免 Map 继续持有旧定义。丢弃已移除的条件，新增条件未完成，重新计算分组。改名表示新条件。删除整项时清除该项个人进度。重新挂载监听器期间不派发游戏动作，不补发奖励、首获或公告。

## 4. 个人进度与世界首获

新世界只保留两类可写状态。个人进度按世界、玩家、进度 ID 存放各条件的完成时间。`isDone()` 从当前 requirements 推导，避免旧实现中的永久 `done` 标志覆盖定义变更。死亡重生保留进度，退出再进入同一新世界可恢复。世界首获按世界、进度 ID 记录首位玩家和游戏日，跨维度共享。玩家统计和界面视图只读这些结果，不能反向重复授予。

| 操作 | 个人进度 | 奖励与事件 | MITE 世界记录 |
| --- | --- | --- | --- |
| 新获一项，仍未完成 | 写入完成时间 | 一次 ProgressEvent.GRANT | 无 |
| 由未完成变为完成 | 停止该项监听 | GRANT 后结算一次奖励，有 display 时按展示规则通知并发 EarnEvent | 对内置 62 项尝试首次写入 |
| 再次授予同一条件 | 不变 | 无 | 不变 |
| 撤销已获条件 | 删除该时间并重算，可能因其他 OR 分支仍然完成 | 一次 ProgressEvent.REVOKE，不追回奖励 | 不变 |
| 撤销至未完成后再次完成 | 按新授予处理 | 可再次获奖 | 不覆盖原首获者 |
| 读入、重生、重载 | 恢复或重算 | 无 | 不变 |

事件使用 `net.neoforged.neoforge.event.entity.player.AdvancementEvent` 的嵌套类型。`EventHooks.onAdvancementProgressedEvent` 和 `onAdvancementEarnedEvent` 在服务端通过 `NeoForge.EVENT_BUS` 同步发布，均不可取消。`AdvancementProgressEvent` 提供 `getAdvancement()`、`getAdvancementProgress()`、`getCriterionName()` 和 `getProgressType()`，枚举为 `AdvancementProgressEvent.ProgressType.GRANT` 和 `REVOKE`。

按 26.4.1 `PlayerAdvancements.award` 的顺序，条件变更后先更新监听器并发布进度事件，回调返回后再检查是否由未完成转为完成。完成时发奖励，有 `display` 时按规则公告并发布 `AdvancementEarnEvent`。无展示也发奖励，首获独立于展示和 EarnEvent。事件回调中再次调用 `award` 或 `revoke` 的效果和返回值遵循上游同步行为，覆盖回调撤销、重复授予和奖励触发其他进度的测试。

`AdvancementRewards.CODEC` 和 Builder 保留上游全部字段与方法，包括 `recipe`、`addRecipe`、`function` 和 `runs`。首批宿主执行经验与战利品奖励。用 `ADVANCEMENT_REWARD` 构建玩家、位置和幸运值上下文，复用现有 Loot 执行与修改器。物品先尝试入包，只有余量掉落。R196 缺少配方解锁和函数执行能力时，在宿主加载阶段对非空的 `rewards.recipes` 或 `rewards.function` 明确报告执行缺口，拒绝发布无法兑现的奖励。公开模型和生成器仍能读写这些字段。

`/advancement grant` 和 `revoke` 共用上述入口。命令授予可产生首获，撤销只影响目标玩家。命令不模拟实际拾取、制作或开采。重载仅因条件减少而完成的节点显示完成，但没有首获或奖励，直到发生真实的未完成到完成的授予。

## 5. 62 项如何生成与展示

[内置 JSON](src/main/data/mite/advancement) 提供稳定的 `mite:<分页>/<节点>` ID、主父关系与展示资源。[MiteAdvancements](src/main/java/org/moddedmite/fishloader/builtin/highway/game/advancements/MiteAdvancements.java) 将原生统计字段映射到这些 ID，供世界首获和页面分组使用。玩法条件只存在于生成的进度定义里，运行时不重新遍历 `AchievementList` 生成第二套规则。普通 Mod 节点默认只记录个人进度。

保留原先跨页父关系。例如 `mite:husbandry/kill_cow` 的主父节点仍是 `mite:adventure/build_club`。只在页面布局时把跨页边的子节点当成本页起点，提示保留来源。一个分页可以有多个起点，因此无需额外创建五个能被授予的假根节点。

| 默认分页 | 节点数 | 布局起点，沿用 R196 字段名 |
| --- | ---: | --- |
| story | 27 | openInventory |
| nether | 7 | portalToNether |
| end | 2 | theEnd |
| adventure | 9 | buildClub、explorer、seaworthy、wellRested、onARail、runegate、overkill |
| husbandry | 17 | buildHoe、seeds、fishingRod、fineDining、killCow |

- `enchantments` 的主父为 `diamonds`，第二条路径来自 `emeralds`。R196 的 `GuiAchievements.haveAllParentAchievementsBeenUnlocked` 接受任一完整路径。这条额外边由内置展示清单提供，只用于连线和可达提示。不要把两条路径写成两个必做条件，也不要把 UI 检查移到授予逻辑里。
- 普通 Mod 树按可展示根分页。无 display 的中间节点参与判定，布局时连接到最近的可见祖先。新增 Mod 子节点挂到内置节点时继承所属页。保留个人与本世界视图，世界视图展示首获人和游戏日。隐藏节点揭示前不生成命中区和连线。
- 数据包覆盖同 ID 后使用覆盖后的条件、主父与展示文本。删除节点后不显示它，不抹除已发生的世界首获。仍存活的子节点如果引用已删除父节点，按第 2.4 节记录无法挂接的节点，界面不虚构父节点。
- 在 ServerPlayer 的 `addStat` 和 `addStatForThisWorldOnly` 入口拦截已映射的成就，取消原生个人写入。保留普通统计、物品消耗、经验和村庄条件。

## 6. 实施顺序与验收

A1 和 A2 在同一变更中交付，按依赖拆分检查，不能在中间发布带旧 API 的过渡版本。A3 和 A4 验证 MITE 玩法。A5 独立核对标准触发器覆盖率。

**公开 API 验收**

1. 对照补丁后的 26.4 源码逐类检查公开及受保护成员，包括泛型、嵌套类、继承、接口和重载。用同一份外部 Mod 源码分别在两个工作区编译，覆盖第 2.3 节、带条件的 Builder、触发器注册、事件订阅、进度查询与撤销。禁止改写进度相关 import、引用 Highway 内部类或靠测试桩补齐签名。
2. 从干净构建的源码、导出清单、产物和示例中检查 `AdvancementDefinition` 及嵌套类、`AdvancementPacks`、`highway$progress` 和旧谓词包的残留。旧源码单独作为负例，导入旧类应编译失败。运行时不调用 `enable` 也能加载示例。只有 `recipe_id` 的旧数据应因缺少 `recipes` 失败。
3. 两侧分别生成同一示例，比较条件、默认值、分组和引用，用对方的 Codec 读回。分别报告源码编译、数据往返和真实行为测试结果。标准触发器的公开类型与工厂按附录 B 全量核对，缺签名或缺宿主行为分别列出，不能将阶段性通过写成完整对齐。

| 阶段 | 交付内容 | 通过条件 |
| --- | --- | --- |
| A1 定义与注册 | 标准模型、触发器注册、Builder、生成器、加载器。实现 impossible、背包、配方三类 | 旧 API 清理通过，示例 Mod 可自行注册并加载触发器。示例铜锭满足任一来源，双配方必须各完成一次。非法条件、缺父、环和失效引用均能定位 |
| A2 个人运行时 | 监听、授予、撤销、事件、经验和 Loot、命令、重载 | 两名玩家隔离。无展示奖励、部分撤销、奖励触发另一项、满包溢出各有断言。只改标签和配方时使用新内容，错误包回滚后原监听仍生效 |
| A3 代表性迁移 | 拾取皮革、制作高级工具与秘银工具能力检查、书架、附魔双路径、地幔两条入口。带齐相关父链 | 箱取与拾取不同，一次制作可完成两项。替换条件不破坏村庄位。世界首获只写一次，第二名玩家共享书架检查。双父提示和实际授予分别测试 |
| A4 全部内置节点 | 按附录 A 补齐余下行为、语言资源和五页布局。切断重复授予与旧界面建树 | 默认包恰有 62 个不同 ID，五页分别为 27、7、2、9、17。逐项有正例、近似反例和重复动作验证。无残留的原生重复写入 |
| A5 扩展覆盖 | 按附录 B 增加与 R196 等价的标准触发器，完成剩余命令选择范围 | 每个声明支持的触发器均能从数据生成、包加载走到真实玩法。上游独有机制保持明确缺项 |

扩展现有 [AdvancementChecks](../../src/main/test/probes/java/smoke/AdvancementChecks.java)、[AdvancementScreenChecks](../../src/main/test/probes/java/smoke/AdvancementScreenChecks.java) 和 [ReloadChecks](../../src/main/test/probes/java/smoke/ReloadChecks.java)。删除直接调用 `obtained`、`crafted` 以及按前五页原生对象断言的旧用例，改用真实槽位、拾取、合成、世界查询等宿主调用，按 ID 核对页面。只调用授予 API 无法证明游戏行为接入正确。

## 附录 A　R196 的 62 个成就入口

以下是静态审计结果。对 `build/generated/mite/1.6.4-MITE.jar` 用 `javap -p -c` 枚举 `AchievementList` 的字段初始化和各类对字段的直接引用。以主要玩法入口归组，排除纯展示、查询和格式化引用。字段名只用于定位源码。该清单没有验证每个分支的运行时可达性。

| 宿主入口 | 数量 | AchievementList 字段 |
| --- | ---: | --- |
| GuiInventory、GuiContainerCreative 构造 | 1 | openInventory |
| EntityItem.onCollideWithPlayer | 8 | stickPicker、mineWood、nuggets、killCow、diamonds、blazeRod、seeds、emeralds |
| SlotCrafting.onCrafting | 23 | cuttingEdge、buildWorkBench、buildShovel、betterTools、buildPickaxe、buildFurnace、buildHoe、flour、bakeCake、buildBetterPickaxe、buildClub、obsidianFurnace、enchantments、bookcase、buildAxe、buildScythe、buildChainMail、buildOven、buildTorches、fishingRod、netherrackFurnace、fineDining、crystalBreaker |
| SlotFurnace.onCrafting | 5 | acquireIron、makeBread、mithrilIngot、cookFish、adamantiumIngot |
| SlotBrewingStandPotion.onPickupFromSlot | 1 | potion |
| EntityPlayer.checkForArmorAchievements | 3 | wearLeather、wearAllPlateArmor、wearAllAdamantiumPlateArmor |
| EntityPlayer.addMountedMovementStat、EntityPig.fall | 2 | onARail、flyPig |
| EntityPlayer.onKillEntity、EntityPlayer.attackTargetEntityWithCurrentItem | 2 | killEnemy、overkill |
| EntitySkeleton.onDeath、EntityGhast.attackEntityFrom | 2 | snipeSkeleton、ghast |
| ServerPlayer.travelToDimension | 3 | portal、theEnd、theEnd2 |
| ItemInWorldManager.tryHarvestBlock 与 ServerPlayer.onUpdate | 1 | portalToNether |
| ServerPlayer.onUpdate | 2 | seaworthy、explorer |
| WorldServer.runSleepTicks、ServerPlayer.addToReferencedBooksRead、NetServerHandler.handleSimpleSignal | 3 | wellRested、enlightenment、runegate |
| ItemEgg.onItemUseFinish、ItemDye.onItemRightClick | 2 | eggs、plantDoctor |
| BlockGravel.dropBlockAsEntityItem、BlockFarmland.fertilize | 2 | flintFinder、soilEnrichment |
| BlockFarmland.checkForMyceliumConditions、BlockMushroom.tryGrowGiantMushroom | 2 | makeMycelium、supersizeMe |

### 容易误判的入口

- `portalToNether` 有两条入口。挖掘时检查相邻的 `mantleOrCore`，玩家更新时检查 `isUnderworldBottomBedrockVisible()`。用两项 criterion 和一组 OR 表达。只监听维度变化会漏掉两条路径。
- `theEnd2` 位于来源与目标都是维度 1 的特殊分支。普通的维度变化钩子可能不会执行。保留该分支作为独立行为，并分别核对进入末地和离开末地的流程。
- `fineDining` 在合成产物分支检查沙拉、汤或炖菜，吃下食物不能替代制作。`potion` 要求从结果槽取出药水且 subtype 大于零。
- `openInventory` 来自生存或创造背包界面打开。使用宿主已有的本世界统计入口辨认实际打开动作，不能由任意库存变化推断。`runegate` 保留 `prevent_runegate_achievement` 的抑制与复位逻辑。

## 附录 B　26.4.1 的 58 个标准触发器

取自本地 `advancements/triggers/CriteriaTriggers.java` 的注册键，表内省略 `minecraft:`。下表是安排工作量的分组。已接入的键和实际验证范围见文首。候选项需要核对宿主可提供的参数，无法等价实现时保留缺项。

| 批次 | 数量 | 注册键 |
| --- | ---: | --- |
| 基础与制作 | 4 | impossible、inventory_changed、recipe_crafted、brewed_potion |
| 战斗与实体候选 | 10 | player_killed_entity、entity_killed_player、player_hurt_entity、entity_hurt_player、summoned_entity、bred_animals、cured_zombie_villager、villager_trade、tame_animal、player_interacted_with_entity |
| 物品与方块候选 | 14 | enter_block、enchanted_item、filled_bucket、construct_beacon、used_ender_eye、item_durability_changed、placed_block、consume_item、effects_changed、fishing_rod_hooked、item_used_on_block、default_block_use、any_block_use、using_item |
| 位置与周期候选 | 9 | location、slept_in_bed、changed_dimension、tick、nether_travel、started_riding、lightning_strike、fall_from_height、fall_after_explosion |
| 需确认行为来源或依赖 | 7 | recipe_unlocked、killed_by_arrow、player_generates_container_loot、thrown_item_picked_up_by_entity、thrown_item_picked_up_by_player、player_sheared_equipment、ride_entity_in_lava |
| 暂缓，缺少对应玩法 | 14 | levitation、used_totem、channeled_lightning、shot_crossbow、spear_mobs、hero_of_the_village、voluntary_exile、slide_down_block、bee_nest_destroyed、target_hit、kill_mob_near_sculk_catalyst、allay_drop_item_on_block、avoid_vibration、crafter_recipe_crafted |

标准触发器按上游语义注册。MITE 独有动作优先抽取可复用的玩法事件，例如拾取、制作产物和熔炉取物，避免为每个成就创建一个同名触发器。能否覆盖 62 项原生行为与能否实现全部 58 个上游触发器分别验收。
