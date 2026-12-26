# 模组数据生成 · 16A–20F 首批接口

在 [Loom 工程](../worldgen/loom-datagen.md) 启用 dataGeneration，注册 [DataEntrypoint](../worldgen/datagen.md#接入)，参照 [ExampleData](../../src/datagen/java/example/ExampleData.java) 在两个 gatherData 重载中调用 event.createProvider。生成进程使用纯资源名，不初始化 MITE。以下路径省略命名空间之前的 assets 或 data 根目录。

| 事件 | 提供器 | 目录 |
| --- | --- | --- |
| Client | SoundDefinitionsProvider | sounds.json |
| Server | AdvancementProvider、AdvancementSubProvider | advancement/ |
| Client | ModelProvider | blockstates/、models/block/、models/item/、items/ |
| Client | LanguageProvider | lang/en_us.json、lang/zh_cn.json |
| Server | TagsProvider、ItemTagsProvider、BlockTagsProvider、BlockItemTagsProvider | tags/注册表名/ |
| Server | RecipeProvider | recipe/ |
| Server | LootTableProvider、BlockLootSubProvider、EntityLootSubProvider | loot_table/ |

语言文件用实际翻译键，语言代码会转为小写。重复键报错。标签与运行时共用 TagFile.CODEC，支持 replace、普通成员、嵌套标签和可选成员。BlockItemTagsProvider.copy 复制调用时已添加的条目，两个映射函数分别负责物品和嵌套标签。返回 null 会跳过可选项，必需项缺映射会失败。目标的 replace 单独设置。见[联合生成测试](../../builtins/fish-datagen/src/test/java/net/minecraft/data/ContentProviderTest.java)。

## 配方接入

模组在主初始化期间、Highway 冻结前用实际的 **模组 ID** 开启读取。以下示例的模组 ID 是 highway_example，资源命名空间是 example。入口依赖 fish-highway，运行时不加载数据提供器。

```java
import org.moddedmite.fishloader.builtin.highway.game.CraftingPacks;

// 在 onInitialize 内调用
CraftingPacks.enable("highway_example");
```

加载指定模组各 data 根下的所有 recipe 目录。只应在这些目录都采用当前支持的格式时启用。标签由 Highway 独立加载。配方在启动标签绑定后、合成统计收集前按资源 ID 追加，已有配方优先。启用后生效的配方 ID 和定义参与注册表握手摘要。更改数据需要两侧更新并重启。

- 首批使用 ShapedRecipeBuilder 和 ShapelessRecipeBuilder 导出的规范 JSON。有序图案至多 3×3，空格表示空槽。无序输入 1–9 项。支持单一物品、物品标签、CraftingDefinition.Ingredient.of 提供的多个候选。结果数量需在 1–64 且不超过物品栈上限。
- 同名定义、缺失物品、缺失或空标签、额外字段和非规范编码会导致启动失败。尚未支持解锁进度、组件、指定子类型或配方热重载。当前接受生成器输出的格式，不能直接导入所有高版本 JSON。
- 每个输入位置独立展开为 R196 原生配方。两个位置各有三种候选，会消耗九个产物配方槽。注册前按产物累计检查剩余容量，超限拒绝启动。没有改动物品数组大小。输入按默认子类型创建，难度沿用 MITE，模组需为自定义材料配置合成难度。容器返还和特殊品质物品尚未单独验证。
- 测试工程中 [HighwayMod](../../tests/mods/highway/HighwayMod.java) 追加铜锭到 mite:ingots/copper。生成的 example:copper 嵌套这个标签。有序示例用铜锭和木棍，无序示例同时使用铜锭标签和指定铜锭。测试产物仅用于检查匹配，不是正式平衡配方。

## 17D 熔炼

在同一个 RecipeProvider 的 buildRecipes 中调用。以下示例的 copper 是物品标签，输入也可传 Identifier 或 CraftingDefinition.Ingredient。配方通过同一 CraftingPacks.enable 入口加载。

```java
SimpleCookingRecipeBuilder.smelting(copper, Identifier.parse("mite:copper_nugget"))
    .heatLevel(2)
    .count(2)
    .save(recipes, Identifier.parse("example:smelt_copper"));
```

输出文件为 `data/example/recipe/smelt_copper.json`，类型为 `minecraft:smelting`。每次消耗一件输入，count 默认 1，最多 64 且不能超过物品堆叠上限。只有输出槽能容纳整批产物时才熔炼。Fish 扩展字段 `fish:heat_level` 取 1–4，默认 1，实际要求取该值和 R196 原有热度下限的较大值。炉型、物品大小限制、燃料和速度沿用 MITE。暂不支持自定义经验、烹饪时长和其他高版本炉型，读取不支持的字段会报错。

R196 熔炼表按输入物品 ID 索引，不能按子类型分配不同配方。标签和候选集会展开为多个输入。任何输入命中原有熔炼表、沙子的特殊规则或其他新增配方，都会在写入前拒绝整批数据，报错包含配方路径。熔炼不占用工作台的产物配方槽。17D 将 RecipeBuilder.build 和 RecipeOutput.accept 的公共配方类型扩展为 RecipeDefinition，自定义实现和以前编译的提供器需按新接口重新编译。

## 18A–C 战利品

在服务端 gatherData 中创建一个 `net.minecraft.data.loot.LootTableProvider`，传入 PackOutput 和多个 LootTableSubProvider。BlockLootSubProvider 和 EntityLootSubProvider 的 add 方法分别给目标路径加上 blocks/ 和 entities/。普通子提供器直接接收表 ID，适合公共表和 chests/。完整示例见 [ExampleData](../../src/datagen/java/example/ExampleData.java)。

```java
var nugget = Identifier.parse("mite:copper_nugget");
event.createProvider(out -> new LootTableProvider(out, new BlockLootSubProvider() {
    protected void generate() {
        add(Identifier.parse("example:copper_ore"), new LootDefinition(List.of(
                new Pool(1, List.of(Entry.item(nugget, 3, 2), Entry.empty(1)),
                        List.of(Condition.exploded(false))))));
    }
}));
```

此例中，非爆炸破坏时有 75% 概率得到两个铜粒。Pool、Entry、Condition 是 Highway API 中 LootDefinition 的嵌套类型。生成和加载共用同一 Codec，接口采用纯 ID 和固定数量，支持以下子集。

- 池级条件全部满足后抽取固定次数。每次以正整数权重在 item、empty、loot_table 中选一项。物品支持一次固定 set_count，启动时检查物品堆叠上限。概率范围为 0 到 1。LootTables.roll 接受调用方的 RandomGenerator。
- 条件包括 chance、tool、metadata、state、exploded、killer 和 playerKill。工具和击杀者用精确注册名，state 按破坏前记录的属性名称和值匹配。缺少属性时条件不成立。工具、状态、爆炸和击杀者类型使用 fish 命名空间。
- 引用表需一起提交给同一个提供器。拒绝重复 ID、缺失引用、环、上下文冲突、权重溢出及过大的展开。每池最多 1024 次，引用深度最多 32，单表最坏路径工作量上限 65536。游戏加载器要求生成器的规范格式，暂不接收任意高版本 JSON。

在模组初始化时使用 `org.moddedmite.fishloader.builtin.highway.game.LootPacks`。enable 的参数是提供资源的模组 ID，绑定使用注册名和表 ID。

```java
LootPacks.enable("highway_example");
LootPacks.bindBlock(Identifier.parse("example:copper_ore"), Identifier.parse("example:blocks/copper_ore"));
LootPacks.bindEntity(Identifier.parse("minecraft:zombie"), Identifier.parse("example:entities/zombie"));
```

方块按 BlockBreakInfo 实例只结算一次，覆盖采掘、精准采集、爆炸和通用分发入口。未绑定时继续调用旧回调，绑定后空结果也会阻止旧掉落。实际生成物品沿用 R196 的物品生成和爆炸损耗。第三方直接调用自定义覆写且绕过这些入口时，需自行接入。实体仅接管 onDeath 的 dropFewItems 调用，沿用原有幼体、摔落和 doMobLoot 判断。playerKill 使用 R196 的近期玩家命中标志，killer 来自伤害源的责任实体。装备和容器内容沿用原逻辑。

模组在服务端调用 `LootPacks.fillOnce(inventory, data, table, seed)`，为每个容器保存独立的 NBTTagCompound data，并随存档持久化。按种子打乱空槽，每个结果占一个可用槽，空间不足返回 false 且不写入。成功后写入 `fish:loot_filled`，即便抽空也不重复填充。旧世界箱子不自动接入。

[执行器测试](../../builtins/fish-datagen/src/test/java/net/minecraft/data/LootTableTest.java) 覆盖固定种子、边界及错误引用。[启动探针](../../tests/probes/java/smoke/LootChecks.java) 验证生成表加载、回调分发、抽取和真实 InventoryBasic 填充。未在完整世界内模拟采掘、爆炸及实体死亡后的物品落地。

## 19A–C 方块状态与图标模型

在 `GatherDataEvent.Client` 中使用 `net.minecraft.client.data.models` 下的三个类。这里用资源名替代游戏实例。以下两个 ID 假设由模组注册，方块带同名物品形态。

```java
event.createProvider(out -> new ModelProvider(out, "demo") {
    @Override protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
        blocks.createTrivialCube(Identifier.parse("demo:brick"));
        items.generateFlatItem(Identifier.parse("demo:sheet"));
    }
});
```

将 PNG 放在 main 资源的 `assets/demo/textures/block/brick.png` 和 `assets/demo/textures/item/sheet.png`。执行 `runClientData` 生成 JSON。方块物品的 `items/brick.json` 直接引用 `demo:block/brick`，平面物品的 `items/sheet.json` 引用 `demo:item/sheet`。重复写入同一个物品定义会失败。

在模组初始化时调用 `org.moddedmite.fishloader.builtin.highway.game.ModelBindings`。这里只记录资源名，专服无需加载渲染类。

```java
ModelBindings.bindBlock(Identifier.parse("demo:brick"));
ModelBindings.bindItem(Identifier.parse("demo:sheet"));
```

- `createHorizontalFacingBlock(block, front, side, top)` 需要名为 facing 的属性，四个值依次为 north、east、south、west。传入的纹理 ID 带 `block/` 前缀。方块放置逻辑决定朝向。Y 轴每次旋转 90 度会换面，顶底纹理的 UV 方向保持不变。
- 用 `cube(model, texture)` 和 `variants(block, choices, inventory)` 可单独指定世界与背包模型，见 [ExampleData](../../src/datagen/java/example/ExampleData.java) 的 lit 扩展属性。绑定方块时需要同名 items 定义。使用完整状态索引，允许选择器省略属性，每种状态须恰好匹配一次。单方块最多展开 65536 个状态。
- 客户端在图集重载时读取最高优先级资源，解析父链和 # 变量。支持以 `minecraft:block/cube_all`、`minecraft:block/orientable`、`minecraft:item/generated` 结束的父链，最多 64 层。物品定义支持 `minecraft:model`。解析失败或图集缺图时记录资源名，该绑定回退到原图标，其他绑定继续生效。生成校验仅检查提供器输出，状态覆盖与实际图集可用性在客户端检查。
- 暂不支持 multipart、随机模型数组、自定义几何、X 轴旋转、UV 锁定、多图层和特殊物品变换。自定义渲染器若绕过 Block.getBlockTexture、Block.getIcon 或 Item.getIconFromSubtype，也会绕过此适配。
- [客户端探针](../../tests/probes/java/smoke/ModelChecks.java) 使用真实资源管理器和模拟图集，检查放置时的状态恢复、六面图标、背包与手持入口、资源覆盖和失败回退。尚未在图形窗口内验证实际放置、GPU 拼图和最终画面。

## 20A–B 进度与配方解锁

在服务端 gatherData 中把 `event.getGenerator().getExistingFileHelper()` 传给 AdvancementProvider。每个 AdvancementSubProvider 用 ID 和 AdvancementDefinition 提交进度。同一提供器内检查父链，父节点用于组织树。requirements 外层全部满足，内层至少满足一个。所有条件名都必须出现在 requirements 中。示例的根节点接受两种铜锭，解锁 example:shaped。子节点要求完成两种不同的合成。

```java
// 主初始化期间，传模组 ID
CraftingPacks.enable("highway_example");
AdvancementPacks.enable("highway_example");
```

启动时检查物品、配方和进度引用。Criterion.inventory 按主背包内的物品 ID 匹配，入包成功和玩家更新时检查。Criterion.crafted 按合成格取出结果时的原生 IRecipe 实例匹配，同一配方展开的标签变体共享 ID。仅支持 Highway 已安装的命名合成配方作为合成条件。rewards.recipes 记录配方解锁，可用 `((AdvancementPacks.Holder) player).highway$progress().unlocked(id)` 在服务端查询。MITE 原有合成门槛及成就事件保持原样。

玩家 NBT 的独立复合标签 `fish:advancements` 使用整数 version=1，entries 按完整 ID 保存 criteria 和 done，recipes 按配方 ID 保存解锁标记。重生复制，重登读取。首次完成时独立判断玩家弹窗和全服广播。读档和重生只恢复进度，不重播通知。保留未加载模组的条目，遇到未知版本原样传递并停止授予。此行为要求 Highway 仍在加载。标题和说明首批支持字符串，命令奖励另行规划。

## 20C 声音事件

在客户端 gatherData 中使用 SoundDefinitionsProvider。将原始 OGG 放到 `src/main/resources/assets/example/sounds/copper.ogg`，Loom 会把主资源目录加入已有资源根。生成器检查文件存在性，支持正整数权重、正数音量和音调、字幕翻译键和同一命名空间内的事件引用。文件 ID 省略 sounds 前缀和 .ogg 扩展名。事件链最长 32 层。

```java
// 初始化时传资源命名空间
SoundBindings.enable("example");
// 客户端使用原有 SoundManager
soundManager.playSoundFX("example:tap", 1f, 1f);
```

客户端重载时读取优先级最高的 sounds.json，整份替换该命名空间的事件。文件头或引用无效时跳过该命名空间，未命中的名称继续走原生声音池。嵌套事件逐级抽取，音量和音调逐级相乘。字幕键由 ClientSounds.Playback 暴露，未加入字幕界面。仅接入普通音效、实体、远距离和位置声音，未改动音乐与流式播放。

[进度探针](../../tests/probes/java/smoke/AdvancementChecks.java) 用独立玩家 NBT 验证保存恢复、部分条件、重复通知和未知版本。[声音探针](../../tests/probes/java/smoke/SoundChecks.java) 使用游戏解码器读取打包 OGG，验证重载清理，并在开启 Legacy 时检查旧声音事件次数。未进入实际世界或打开扬声器。

## 20D–F 统一成就界面

启用 Highway 后，原来的 GuiAchievements 入口直接显示[统一界面](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/advancements/AdvancementsScreen.java)。采用 26.4 的 252×140 居中窗口和 234×113 画布。多页时点击四边的物品标签切页，每组最多 26 页。左键拖动，滚轮竖向平移，Shift 加滚轮横向平移。顶部显示本地化的“进度”标题，底部为宽 200 的“完成”按钮。若 MITE 允许切换视图，切换按钮与“完成”按钮并排居中。悬停时画布逐渐变暗，浮窗按可用空间换行和翻转，显示说明和条件进度。点击“完成”、按 Esc 或背包键关闭。

资源包可提供 `assets/minecraft/textures/gui/advancements/window.png` 和 `assets/minecraft/textures/gui/sprites/advancements/` 下的标签、任务框、目标框、挑战框和悬停提示。提示使用 `title_box.png`、`box_obtained.png` 和 `box_unobtained.png`，按 200×26、边距 10 的九宫格绘制。缺失时沿用客户端现有成就窗口和创造栏标签纹理，已获得的节点使用金色边框。画布读取 `assets/minecraft/textures/gui/advancements/backgrounds/` 下的 stone、nether、end、adventure、husbandry PNG。缺失时分别平铺石头、下界岩、末地石、苔石或泥土纹理。

- MITE 从 AchievementList 读取已注册成就，按主线、下界、末地、冒险、农牧业分为五个顶部标签。每页按 28×27 网格从左向右排布，按同列分支轮廓压紧间距并以整棵树居中。保留节点物品图标和特殊标记，同页绘制双前置连线，跨页前置通过悬浮提示显示。下界和冒险标签使用 MITE 下界砖和空地图。解锁及前置判定沿用 MITE，个人、当前世界、全部世界的切换条件与原版一致。当前世界视图显示首获者。原有成就数据无需迁移。
- 模组每个无父节点的进度生成一个独立页，标题取根进度标题。根节点图标同时用于页签。若没有指定图标，则使用按条件名排序后的第一个物品或合成产物。每组条件满足任一项即计为一组，悬停查看已完成组数。模组页只显示当前玩家的进度。
- 双端需加载相同进度定义，注册表握手会校验。服务端首次更新和重生后按排序后的进度 ID 索引分批同步，之后只发送有条件变化的条目。客户端数据随连接隔离。原有成就继续读取游戏自身的统计。

[界面探针](../../tests/probes/java/smoke/AdvancementScreenChecks.java) 通过原 GuiAchievements 初始化并切换页面，检查原生成就、铜锭进度树和世界视图按钮。探针不创建 OpenGL 窗口。

## 验证

```sh
sh gradlew --offline runData checkGeneratedResources checkWorldgenRelease
sh gradlew --offline :builtins:fish-highway:test --tests '*TagLoaderTest' --tests '*ModelResolverTest'
sh gradlew --offline launchTest --tests '*highwayBeforeGameWithoutLegacy' --tests '*highwayWithLegacy' --tests '*highwayFurnaceConflict'
sh tests/worldgen-loom/check.sh --offline
```

Highway 启动探针直接检查原生 IRecipe.matches 和 getCraftingResult。[熔炉探针](../../tests/probes/java/smoke/SmeltingChecks.java) 替代世界中的炉块查询，调用原生 smeltItem 验证热度、数量、容量和沙子规则，另测注册冲突。未模拟完整世界的燃料计时。外部 Loom 工程在两套映射下检查资源是否进入重映射 JAR。世界生成示例没有开启配方加载。


### 自定义模组进度

在 [ExampleData.java](../../src/datagen/java/example/ExampleData.java) 的服务端提供器中，使用 `AdvancementDefinition.Display` 配置显示。旧的标题和说明构造方法仍可用，采用下表中的默认值。新协议会在同步时标记首次完成，客户端和服务端需要一起更新 FishLoader。

```java
var display = new AdvancementDefinition.Display(
        "熔炼金属", "收集一枚铁锭",
        Optional.of(Identifier.parse("minecraft:iron_ingot")),
        Optional.of(Identifier.parse("demo:gui/copper")),
        AdvancementDefinition.Frame.GOAL, true, false, false);
entries.accept(Identifier.parse("demo:root"), new AdvancementDefinition(
        Optional.empty(), display,
        Map.of("got", AdvancementDefinition.Criterion.inventory(Identifier.parse("minecraft:iron_ingot"))),
        List.of(List.of("got")), List.of()));
```

假设模组 ID 为 `demo`，将平铺背景放到 `src/main/resources/assets/demo/textures/gui/copper.png`。FishLoader 自动注册模组 ID 对应的资源命名空间，使用其他命名空间时要确保客户端已注册该命名空间。客户端按 16×16 逻辑像素平铺。自定义命名空间的背景在生成阶段通过 ExistingFileHelper 校验，minecraft 命名空间可使用客户端自带资源。客户端找不到背景时使用石头。启动时检查图标物品是否已注册。

| display 字段 | 默认值 | 用途 |
| --- | --- | --- |
| icon | 由条件推断 | 物品图标，例如 `{"id":"minecraft:diamond"}`。目前只读取物品 ID |
| background | 石头 | 仅根节点可设置，填写 `demo:gui/copper`，省略 textures/ 和 .png |
| frame | task | 可选 task、goal、challenge，对应普通、目标、挑战 |
| show_toast | true | 首次完成后在本人客户端排队显示图标与标题 |
| announce_to_chat | true | 首次完成时向全服广播玩家、进度类型和标题 |
| hidden | false | 完成前隐藏本节点和下游分支，隐藏根节点会隐藏整个页签 |

隐藏仅影响界面，不改变条件判定和奖励。打开界面期间，隐藏节点完成后会重新排布。需要静默完成时同时关闭 `show_toast` 与 `announce_to_chat`。示例中的 `example:copper` 只弹窗，`example:craft` 在完成两组合成后出现并只广播。

## 21A–C 引用、缓存与发行验收

从 FishLoader 根目录运行。离线模式需要已缓存依赖。

```sh
sh gradlew --offline runData checkGeneratedResources -PdataDependencies=tests/worldgen-loom/dependencies.txt
sh gradlew --offline checkDatagenRelease
sh tests/worldgen-loom/release.sh --offline
```

第一条生成并校验示例。第二条独立运行本地 Worldgen 发行检查、严格清单示例生成和 Highway 启动探针，包含 Legacy 开关及熔炼冲突。第三条包含第二条，再运行外部工程，需 Python 3、JDK 25 和同级 fish-loom（可通过 LOOM_DIR 指定）。不会发布到 Maven。

### 引用清单

DataMain 接受 `--dependencies 文件路径`。FishLoader 根工程可用上面的 Gradle 属性。外部 Loom 工程可复制[示例配置](../../tests/worldgen-loom/build.gradle)中给四个 JavaExec 任务追加参数的代码。将[清单](../../tests/worldgen-loom/dependencies.txt)放在模组工程根目录，按实际依赖修改。每行一个注册表路径和 ID，标签在注册表路径前加 #，支持空行和以 // 开头的整行注释。

```text
item minecraft:stick
block demo:ore
item demo:ore
#item mite:ingots/copper
```

清单代表所有可用注册项，含 MITE、自身与依赖模组。已生成或在已有资源目录找到的标签无需重复列出。未指定清单时，无法确认的键会显示为 `Unverified external`。指定清单后，缺失的可选标签成员显示为 `Optional missing`，必需引用报错。引用错误按来源和字段排序，在缓存写入前汇总，例如 `demo/server/Recipes demo:torch key.S -> item minecraft:stick`。编解码、父子图及循环错误仍由各提供器直接报告。

| 提供器 | 检查的引用 |
| --- | --- |
| 标签、配方 | values 内普通、嵌套和可选项，key、ingredient、ingredients 和 result.id |
| 掉落表 | 物品条目、工具及击杀者条件，表间引用由 LootTables 检查 |
| 模型与方块状态 | items 和 blockstates 对应注册项，variants 和物品模型引用，纹理槽。minecraft 自带模型与纹理由客户端提供 |
| 进度 | display.icon.id、背景、背包物品、合成条件及配方奖励。仅运行服务端生成时跳过客户端背景 |
| 声音 | 文件型条目的 OGG，事件引用由声音提供器检查 |

文件先查本轮输出和显式资源根，不把上次生成目录当成依赖。自定义提供器可在 run 中调用 CachedOutput.file、item 或 registry 声明引用。任意手写 JSON 不会被自动推断。

### 过期文件

DataMain 对本轮完整收集的每个模组及每一侧分别确认范围。提供器改名或移除后，只有缓存中属于该范围且内容仍与摘要一致的旧文件可清理。未选中的侧、其他模组和未托管文件保留。手改过的过期文件会阻止写入。直接创建 DataGenerator 时默认只清理本次已运行的提供器，完整枚举后才可调用 `completeScope("demo/server")`。单独执行 checkGeneratedResources 仅读取和比较，不清理文件。

### 外部工程

[验收脚本](../../tests/worldgen-loom/check.sh)在 build/worldgen-loom.* 下组装独立工程，可从中复制 src、build.gradle、settings.gradle 和 dependencies.txt。构建参数见脚本中的 run_loom。提供器示例见 [ExampleData](../../src/datagen/java/example/ExampleData.java) 和 [WorldgenData](../../src/datagen/java/example/WorldgenData.java)。

MCP 和 Yarn 各自从 clean 开始，校验后分别运行单侧和全量生成，再比较两套映射的完整输出及重映射 JAR 内 data 和 assets 的路径和字节。外部 JAR 用于客户端、专服和双模组 Worldgen 启动探针，另跑双端无模组对照。外部示例仅启用世界生成示例逻辑，配方、掉落、进度等实际消费由本地 Highway 示例验证。
