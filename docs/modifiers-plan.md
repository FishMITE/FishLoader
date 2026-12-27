# 阶段 36 · Loot、Biome、Structure Modifier

36A–O 已接入下列运行时路径、Datagen、管理员诊断和发布验收。各模块的支持范围见下文。双模组测试通过独立资源同时修改同一掉落来源、群系与结构，并验证同 ID 覆盖、条件过滤和禁用。

## 36A–C · 注册、资源和排序

- A 在 fish-highway 复用注册、条件和标签体系。公共接口沿用 net.neoforged.neoforge.common.loot 下的 IGlobalLootModifier 和 common.world 下的 BiomeModifier、StructureModifier。先定义可用的上下文、类型注册和构建器，逐项记录与 26.4 的签名差异。运行时适配留在 Fish 自有包，检查 HighwayExports 和独立服务端类加载。
- B 读取 data/<namespace>/loot_modifiers/<path>.json、data/<namespace>/neoforge/biome_modifier/<path>.json 和 data/<namespace>/neoforge/structure_modifier/<path>.json。资源 ID 与 type 分开。不同 ID 共存，同 ID 由高优先级包覆盖。支持 neoforge:none 禁用世界生成项。记录来源包、文件、条件和覆盖链。
- C Loot 默认按 26.4 的 priority 降序执行，默认值 1000，同优先级按资源 ID 升序。若存在有效的 data/neoforge/loot_modifiers/global_loot_modifiers.json，整个 Loot 集合切换到旧列表模式，仅执行列出的条目，按 replace 和 entries 合并，重复 ID 以最后位置为准。世界生成按 BEFORE_EVERYTHING → ADD → REMOVE → MODIFY → AFTER_EVERYTHING 全局分轮，同轮按资源 ID 排序。所有解析、绑定、校验在候选快照上完成，失败保留原快照。首次启动对无效必需引用明确报错。

验收覆盖反转模组发现顺序、同名不同命名空间、条件跳过、缺失目标、覆盖禁用和失败回滚。

## 36D–F · Loot

- D 在 LootPacks 统一封装顶层结算，覆盖已绑定方块、实体和 fillOnce 容器。LootTables 内部子表仅计算原始结果。保留成功空掉落的所有权和容器一次性标记。
- E 优先实现 neoforge:add_table，另提供 fish:add_item、fish:remove_item、fish:replace_item。复用已有条件，补表 ID 过滤。追加表也走原始结算，校验上下文、展开预算与递归路径。每条规则看到上一条的输出，未匹配规则不额外消耗随机数。
- F 单独接入未绑定 MITE 掉落。逐条核实普通破坏、收获、爆炸和实体死亡在实际生成物品前的出口，保留原物品数据、经验及其他副作用。能可靠捕获完整列表的路径才开放，缺失表 ID 时禁止误匹配表条件。列出支持矩阵。

验收要求嵌套表只修饰一次、空结果能追加、清空后不回退、重开箱不重滚、禁用全部规则后固定种子结果不变。

## 36G–I · Biome

- G 将群系 ID、标签与实际生成设置关联，从原始设置复制可编辑列表。先实现 add_features 和 remove_features，按生成步骤与 placed feature ID 去重，保留原始次序。修改后再交给 FeatureSorter，排序环报告参与的群系、特征和规则。
- H 接入 add_spawns 和 remove_spawns。将群系刷怪表接到服务端自然刷怪候选查询，核对实体 ID、类别、权重和组大小。SpawnCandidates 只提供位置查询。分别验证现代维度和 MITE 主世界。
- I 接入 add_carvers 和 remove_carvers，核实按来源群系选取雕刻器。MITE 旧装饰器需要独立桥接，先验证新增矿实际落块。未映射的硬编码矿脉不能声明可移除。spawn costs 待存在实际成本计算后开放。

世界生成设置随生成会话固定，修改在重新打开世界后生效。禁止原地修改正在使用的 WorldgenPipeline 或重写已生成区块。刷怪规则作用于后续刷怪查询。

## 36J–L · Structure

- J 建立结构 ID、标签、StructureStart 和空间查询之间的映射，区分整体边界与部件边界，跨区块通过已有引用查找，不触发新区块生成。
- K 对齐 AddSpawnsStructureModifier、RemoveSpawnsStructureModifier 和 ClearSpawnsStructureModifier。先以群系候选为基础，按结构覆盖语义选择列表。明确空覆盖与移除覆盖的区别，固定重叠结构优先级。
- L 验证离开结构恢复群系候选、存档重载、跨区块和多维度隔离。旧结构只开放具备可靠定位信息的类型。间距、盐值、结构集和模板替换另行设计，避免改变存档布局。

## 36M–O · 开发工具和发布

- M fish-datagen 提供 GlobalLootModifierProvider，群系和结构复用注册表生成入口。给出三个最小 Java 示例和对应 JSON，验证 runData、checkGeneratedResources 和 remapJar。
- N 增加 /fish modifier list、inspect、explain 和 dump。输出规则来源、阶段、匹配目标、覆盖原因、生效会话和未支持的适配路径。诊断不触发真实掉落或世界生成。当前报告已提交的服务端快照。
- O 增加 checkModifierRelease，串联双模组、整合包覆盖、失败恢复、固定种子、存档重开、专服与 Loom 两套映射。分别报告纯数据测试和游戏内验证结果。

## 当前 API 边界

模组在模组事件总线上监听 net.neoforged.neoforge.common.RegisterModifierTypesEvent，通过 registerLoot、registerBiome、registerStructure 提交 Identifier 和 MapCodec。三类独立注册，事件在标签绑定后派发。条件使用 neoforge:conditions，高层同 ID 资源条件不成立时屏蔽低层定义。文件顺序遵循[存档数据包](data-maps.md#存档数据包)的优先级。启动加载失败终止启动，内部重复加载失败保留旧快照，尚无公开热重载入口。

当前 Loot 使用 Fish LootDefinition 的 Drop 和 Context，世界生成使用 Identifier 与精简 Builder。与 26.4 的 ItemStack、Holder 和完整设置构建器签名存在差异。自定义 Codec 负责其引用校验。群系的运行时支持范围见下文。

## 36D–F 使用与验证

在 data/<namespace>/loot_modifiers/ 中为每条规则创建一个 JSON。内置修改器自动发现，额外掉落表仍需由所属模组调用 LootPacks.enable(modId) 加载。以下示例给原生猪的普通死亡掉落追加两根木棍。

```json
{
  "type": "fish:add_item",
  "entity": "minecraft:pig",
  "item": "minecraft:stick",
  "count": 2,
  "priority": 1000
}
```

| type | 参数 | 行为 |
| --- | --- | --- |
| fish:add_item | item、可选 count | 追加一组物品 |
| fish:remove_item | item | 移除所有匹配组 |
| fish:replace_item | item、replacement | 保留数量，用新物品的默认数据替换，超出堆叠上限时拆分 |
| neoforge:add_table | table | 按当前上下文执行原始子表，不再次执行修改器 |

目标选择用顶层 target_table、block 或 entity。block 和 entity 互斥，均可与 target_table 取交集。无选择器时仅作用于显式绑定表和 fillOnce。原生路径没有表 ID，必须显式指定 block 或 entity。condition 为一个 LootDefinition.Condition 对象，conditions 为全匹配数组，二选一。例如 `"condition":{"condition":"minecraft:killed_by_player"}`。条件和构建器仅支持 Fish 已实现的子集。Java 自定义规则接收只读列表，返回新列表，目前只对表结算开放。

| 路径 | 范围 | 验证 |
| --- | --- | --- |
| 绑定的方块、实体 | LootPacks 顶层结算，空结果仍归绑定表所有 | 客户端和服务端启动探针 |
| fillOnce | 同一链，保留容量检查和一次性标记 | 容器重开探针 |
| 原生方块 | 静态分发、基类直接调用、收获和爆炸包装的同步回调 | 专服沙块替换，收获与爆炸尚未分别实测 |
| 原生实体 | onDeath 中的 dropFewItems，早于 LivingDropsEvent | 专服猪的追加和事件取消 |

原生回调只捕获同世界同步 spawnEntityInWorld 的 EntityItem。未改动的实体保留原堆叠、运动及拾取延时。遇到未注册物品时整批原样放行。独立装备、稀有掉落、绕开这些入口的子类调用与延迟生成不在覆盖范围。经验不进入物品链。

## 36G–I 群系修改器

每条规则放在 `data/<namespace>/neoforge/biome_modifier/<name>.json`。以下示例引用独立的 placed feature 文件，完整示例见 tests/mods/dimensions/data/probe。

```json
{
  "type": "neoforge:add_features",
  "biomes": "#minecraft:is_overworld",
  "features": "probe:gold",
  "step": "underground_ores"
}
```

| 类型（neoforge 命名空间） | 参数 |
| --- | --- |
| add_features | features、step |
| remove_features | features、可选 steps，默认匹配 11 个标准步骤 |
| add_carvers、remove_carvers | carvers |
| add_spawns | spawners，每项包含 type、weight、minCount、maxCount |
| remove_spawns | entity_types |

biomes 接受 ID、#标签或列表。完整加载时从当轮数据包读取 tags/worldgen/biome，支持嵌套与 replace，预置 minecraft:is_overworld 包含 22 个 R196 主世界群系。自定义维度应指定实际群系 ID 或加入标签。features、carvers、entity_types 接受 ID 或 ID 列表。支持存档专属修改器，暂未接入特征标签、雕刻器标签或刷怪成本。

| 路径 | 运行时行为 |
| --- | --- |
| WorldgenPacks | 按原始设置复制列表，在 FeatureSorter 前按步骤增删 placed feature，新增去重。雕刻器按来源群系使用编辑后的列表。原始注册表保持不变，实际设置见 snapshot.biomes().settings(id)。 |
| GeneratedTerrain | 使用生成器返回的 Identifier 挑选刷怪规则，原始候选仍由映射后的 R196 群系提供。 |
| MITE 主世界 | 在 ChunkProviderGenerate 的群系候选分支应用刷怪规则，保留独立结构分支。原生装饰器仅桥接 underground_ores 新增矿脉，可移除本阶段追加的矿脉。硬编码矿脉、植被和洞穴不受修改。 |

原生矿脉使用 worldgen/placed_feature 引用 worldgen/feature。支持 Fish 的 ore 格式，state、target 使用注册方块 ID。placement 需要 in_square 和 height_range（absolute 或 uniform 绝对高度），可选 count。每条矿脉独立使用世界种子、区块位置与资源 ID 初始化随机数。重启后仅影响新装饰区块。刷怪修改影响后续候选查询，最终能否生成仍由 MITE 的环境和实体规则决定。

## 36J–L 结构内刷怪

文件路径为 `data/<namespace>/neoforge/structure_modifier/<name>.json`。structures 支持结构 ID、#标签或列表，标签放在 `tags/worldgen/structure`。选择结构定义的 ID，不能填结构集或模板池 ID。

```json
{
  "type": "neoforge:add_spawns",
  "structures": "#probe:bridges",
  "spawners": {
    "type": "minecraft:cow",
    "weight": 3,
    "minCount": 3,
    "maxCount": 4
  }
}
```

| 操作 | 对应效果 |
| --- | --- |
| neoforge:add_spawns | spawners 支持单项与列表。为相应生物类别新建覆盖列表或向已有覆盖列表追加。默认按结构部件判定。Fish 扩展字段 bounding_box 可选 piece 或 full，同一结构同一类别必须一致。 |
| neoforge:remove_spawns | entity_types 指定从已有覆盖列表移除的实体 ID 或列表。移除最后一项后保留空覆盖，该类别不再产生候选。 |
| neoforge:clear_spawns | categories 指定 monster、creature、ambient、water_creature 中的一项或多项，省略时清除全部。清除后继续查找重叠结构，无其他覆盖时恢复已应用群系规则的候选。 |

现代维度的结构索引跟随区块存取，NBT 键为 fish:structure_bounds_v1。记录结构 ID、整体边界和与当前区块相交的部件边界。坐标为含端点的世界坐标。仅整体判定包含部件之间的空隙。多个结构重叠时按完整 ID 字符串升序取首个命中且有该类别覆盖的结构。仅查询已加载区块，不因查询生成邻区块。旧存档中缺少索引的区块沿用群系候选，不自动回填。

MITE 主世界接入 minecraft:swamp_hut 的原有怪物候选分支，按原生位置判定。其他原生结构尚未接入。修改器不改变模板、间距、盐值或地形。

测试资源位于 tests/mods/dimensions/data/probe/neoforge/structure_modifier。tools/dimensions_live.py 在两个维度的跨区块桥上检查进入、离开、空覆盖、恢复群系、远程查询及存档重开。沼泽小屋测试使用模拟原生候选列表。

## 36M Datagen

完整可编译示例见 src/datagen/java/example/WorldgenData.java。在服务端数据入口注册提供器。Fish 的 PackOutput 不携带模组 ID，GlobalLootModifierProvider.add 使用完整 Identifier。ModifierData 只依赖数据类型，生成时不需要加载 R196 游戏类。

```java
event.createProvider(out -> new GlobalLootModifierProvider(out, event.getLookupProvider()) {
    protected void start() {
        add(Identifier.parse("example:zombie_bonus"),
                ModifierData.addItem(Identifier.parse("minecraft:stick"), 1)
                        .entity(Identifier.parse("minecraft:zombie")).priority(500));
    }
});
```

add 的可变参数可以传入 ICondition，生成 neoforge:conditions 资源加载条件。ModifierData.condition 指定掉落结算条件，二者独立。自定义类型可使用 ModifierData.encode(type, mapCodec, value)。生成器按 26.4 的独立文件形式输出，不自动创建旧全局列表。

群系与结构共用注册表生成器。在 bootstrap(RegistrySetBuilder builder) 中注册条目，再在服务端已有的 DatapackBuiltinEntriesProvider 上登记两个 Codec。

```java
builder.add(ModifierData.BIOME, ctx -> ctx.register(
        ResourceKey.create(ModifierData.BIOME, Identifier.parse("example:plain_ore")),
        ModifierData.features("example:plain", Identifier.parse("example:ore"), "underground_ores", true)));
builder.add(ModifierData.STRUCTURE, ctx -> ctx.register(
        ResourceKey.create(ModifierData.STRUCTURE, Identifier.parse("example:post_pigs")),
        ModifierData.addSpawn(ModifierData.STRUCTURE, "example:post", Identifier.parse("minecraft:pig"), 5, 1, 2)));

provider.add(ModifierData.BIOME, ModifierData.CODEC)
        .add(ModifierData.STRUCTURE, ModifierData.CODEC);
```

features 和 carvers 的最后一个参数为 true 时添加，为 false 时移除。刷怪接口还包括 removeSpawn 和 clearSpawns。生成阶段检查基本范围、重复 ID 和部分物品引用，世界生成引用由相应生成会话绑定时检查。

## 36N 管理员诊断

| 命令 | 输出 |
| --- | --- |
| /fish modifier list | 当前已提交的资源、类型、状态、阶段或优先级和排序序号 |
| /fish modifier inspect probe:bridge | 按规则 ID 列出覆盖链和选择器。同名的不同类别都会列出 |
| /fish modifier explain probe:span | 查找引用该 ID 的规则，包括匹配的群系与结构标签 |
| /fish modifier dump | 输出 debug/modifiers/rules.json，可通过 fish.modifier.reportDir 调整目录 |

报告使用当前服务端快照。生成设置需重开世界时，命令显示 requires_world_restart，JSON 的 requiresWorldRestart 按群系列出受影响的特征、雕刻器和矿物。active 表示已加载，overridden 表示被上层同 ID 文件覆盖，disabled 表示 neoforge:none，condition_false 表示加载条件未通过，unlisted 表示旧索引未选中。order 为各类别内从零开始的顺序，世界生成先按阶段分轮。explain 展示声明的关联，不模拟掉落概率、实际刷怪、动态自定义 Java 逻辑或具体存档状态。条件未通过的文件只保留来源和状态，可用 inspect 查找。

## 36O 发布验收

本仓库运行 `sh gradlew --offline checkModifierRelease` 检查分发、数据生成、启动、双模组和专服存档。完整验收运行 `sh tests/worldgen-loom/release.sh --offline`，还会在外部 Loom 项目中分别使用 intermediary:196 与 yarn:196+build.1，检查多次生成的字节一致性、提供器归属、remapJar 内容和两端加载。图形验收需要可用的本机客户端环境。
