# 第十阶段 · 注册项引用与标签

10.0–10.4 已接入启动和联机校验。协议 9 要求客户端和服务端同时升级，世界格式仍为 8。当前行为见[注册表说明](README.md)。目标是让两个互不依赖的模组通过一份标签约定共享材料分类，并让客户端和服务端得出相同的判断。

## 用两种铜锭验收

FishHighway 在 `data/mite/tags/item/ingots/copper.json` 中声明内置铜锭。资源名来自 [vanilla.tsv](../../builtins/fish-highway/vanilla.tsv)。

```json
{
  "values": ["mite:copper_ingot"]
}
```

外部模组在自己的 JAR 里提供相同路径的文件，把它注册的铜锭追加进去。模组可以贡献其他命名空间下的标签。

```json
{
  "replace": false,
  "values": ["example:copper_ingot"]
}
```

消费方只引用标签。它可以在静态初始化时声明键，在标签就绪后查询。

```java
static final TagKey<Item> COPPER_INGOTS =
        TagKey.create(Registries.ITEM, Identifier.parse("mite:ingots/copper"));

static boolean accepts(ItemStack stack) {
    return Highway.is(stack, COPPER_INGOTS);
}
```

双端启动探针验证两种铜锭都匹配，铁锭不匹配。内置方块标签为 `mite:ores/copper`，通过 `BlockState.is(tag)` 判断。第十阶段只提供判断能力，现有合成、熔炼、挖掘和材料难度规则保持原样。

## 拆分与验收

| 步骤 | 交付 | 通过条件 |
| --- | --- | --- |
| 10.0 | `Holder`、`TagKey` 与注册表查询 | 按资源键、名称、数字槽和对象查询同一注册项，得到同一引用。相等但身份不同的对象互不串用 |
| 10.1 | `HolderSet` 与内存标签索引 | 正向枚举和反向判断一致。物品和方块可用同名标签，跨表查询不匹配 |
| 10.2 | 数据发现、JSON 合并、依赖解析 | 开发目录和发布 JAR 结果相同。测试追加、替换、嵌套、缺失、重复、循环及空标签 |
| 10.3 | 接入启动与游戏查询 | 两端在旧注册事件完成后绑定标签。通过测试模组验证铜锭、羊毛、空气和无物品形式的方块 |
| 10.4 | 联机校验和诊断 | 两端注册顺序与数字 ID 不同仍可连接。改变有效成员后拒绝连接，能从本地报告定位来源 |
| 10.5 | 回归和容量测试 | 复用第九阶段高编号、重连和读档用例，记录空标签集和大标签集的启动耗时、堆增量及查询成本 |

10.0–10.1 的行为由 [HolderTest](../../builtins/fish-highway/src/test/java/net/minecraft/core/HolderTest.java) 验证。注册表实现可以在冻结后通过受保护的 `MappedRegistry.bindTags` 绑定一次完整标签集，绑定失败可修正后重试。

## 10.0–10.1　引用和集合

沿用 1.21.1 原版的类型分工，资源名继续使用 FishHighway 的 `Identifier`。

| 类型 | 职责 |
| --- | --- |
| `Holder.Reference<T>` | 每个注册项持有一个稳定引用，记录所属注册表、键和值。只有成功注册的对象拥有引用 |
| `Holder.Direct<T>` | 包装未注册值，无注册键，不属于任何标签 |
| `TagKey<T>` | 由注册表键和标签资源名共同确定。按值比较，创建时无需访问游戏数组 |
| `HolderSet.Direct<T>` | 调用方明确给出的不可变引用列表 |
| `HolderSet.Named<T>` | 由标签键标识的只读集合，查询时从所属注册表读取当前成员 |

在 [MappedRegistry](../../builtins/fish-highway/src/api/java/net/minecraft/core/MappedRegistry.java) 的现有 `Entry` 上保存引用，复用 `byValue` 的身份语义。按名称和数字槽查询先取得对象，再取同一引用。保留 `register`、`getValue`、`byId` 和旧事件的签名。首版不创建未绑定占位引用，跨模组前向引用留给标签解析。

- `Registry.getHolder(...)` 支持 `Identifier`、`ResourceKey<T>` 和数字槽，缺失时返回空 Optional。`wrapAsHolder(value)` 优先返回注册引用。
- `Registry.getTag(key)` 区分未定义标签和已定义的空集合。`getTagOrEmpty(key)` 便于遍历可选标签。
- `holder.is(tag)`、`holder.tags()` 与 `named.contains(holder)` 共用同一份成员关系。不同注册表实例的引用不能混入同一个命名集合。
- 正向保存标签到有序去重成员的映射，反向只为有标签的引用保存成员关系。避免按最大数字槽或每个标签各分配一份全表数组。

通用类型放在 `fish-highway/src/api`，加入 [HighwayExports.PARENT](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java)。依赖 MITE 游戏类的常量和查询入口放在游戏侧，新增的 `net.minecraft.*` 游戏类加入 `KNOT`。沿用分发和双端类加载探针。阶段 11 再接 Codec 和依赖 DFU 的签名。

## 10.2　数据来源与合并

路径采用原版 1.21.1 单数目录 `data/<namespace>/tags/<registry>/<path>.json`。通用解析器覆盖现有六张表，目录分别为 `item`、`block`、`entity_type`、`block_entity_type`、`potion`、`enchantment`。首批内置数据只做物品和方块。

1. 为双端提供独立的数据源列表。现有 [ModResourceManager](../../src/main/java/net/xiaoyu233/fml/ModResourceManager.java) 会按 `assets` 过滤内置模块，直接复用会漏掉只有数据的模块。只列出已启用的主容器，别名不重复扫描。
2. 在 [builtins.gradle](../../gradle/builtins.gradle) 为 `src/main/data` 增加与 assets 并列的打包和校验规则，发布路径为 `META-INF/fishloader/builtins/<id>/data`。外部模组直接使用根目录下的 `data/`。
3. 低优先级到高优先级依次为 Highway 基础数据、其他内置模块、外部模组。每组按主模组 ID 排序，同一容器按根目录逆序处理，让首个根目录优先。按相对路径排序扫描，避免依赖文件系统枚举顺序。
4. 同名文件默认追加，`replace: true` 清除前面累积的条目。先合并再解析，已被覆盖的引用不参与依赖校验。保留模组 ID、文件和条目位置用于诊断。
5. 支持条目名、`#namespace:path` 嵌套引用，以及 `{"id":"other:ingot","required":false}`。可选引用缺失时跳过。按声明顺序展开并保留首次出现的成员。空标签合法。

首版采用严格校验。格式错误、缺失必需引用、有效定义中出现循环时阻止启动，列出引用链及来源。这比原版记录错误后继续加载更严格。只处理上述目录内的 JSON，不加载客户端材质包、世界数据包或 NeoForge 的 `remove` 扩展。

## 10.3　生命周期与 MITE 差异

在 [RegistryBootstrap.finish()](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 中，保留旧事件、映射和六张表的冻结顺序。在所有表冻结后、`RegistryLayout.initialize()` 前构建全部标签。全部校验通过后一次发布只读结果，失败沿用现有 `FAILED` 流程。注册项冻结和标签就绪是两个条件。

注册期允许声明 `TagKey`、查询已注册引用。标签就绪前读取注册表成员关系应明确报错，防止旧配方事件把暂时不可用的材料永久缓存为空。首版随游戏启动加载一次，阶段 14 再处理数据包优先级、热重载和服务端下发。

| MITE 情况 | 当前行为 |
| --- | --- |
| `minecraft:wool` 的不同颜色 | 都属于同一个方块标签。指定颜色需要额外判断 metadata，后续交给配方条件 |
| 方块和物品形式编号不同 | 分表独立声明。需要映射时走 `Highway.getBlockItem`，不按编号推断 |
| 无物品形式的方块 | 只能直接加入方块标签，不生成虚拟物品 |
| 空气 | R196 的空气是空槽。`BlockState.AIR.is(tag)` 返回 false，必需的 `minecraft:air` 方块引用按缺失报告 |
| 同一种方块的朝向和扩展颜色 | `BlockState.is(tag)` 只判断所属方块，属性由调用方另判 |

当前提供 `BlockState.is(TagKey<Block>)` 和物品判断 `Highway.is(stack, tag)`。后续若增加 `ItemStack.is(TagKey<Item>)`，需同时验证运行时注入和增强游戏 JAR 的编译可见性。

## 10.4–10.5　联机与回归

阶段 10 两端各自加载相同数据，沿用 [RegistryLayout](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 的登录校验。协议由 8 升到 9，世界格式 8 和区块节格式 2 保持不变。标签按当前模组集合计算，不写入物品、区块或世界快照。

- 注册表键和标签名排序，每个标签按最终遍历顺序写入成员资源名，明确编码长度及数量。空标签也参与。数字槽、文件路径、JSON 空白和重复项不参与。遍历顺序可观察，顺序不同也应拒绝。
- 使用 `-Dfish.debug.dumpRegistries=true` 在各端输出 `debug/registries/tags.json`，列出注册表、标签、有效成员和贡献文件。现有握手只传摘要，无法直接指出对端哪一项不同。需要逐项定位时比较两份报告。
- 用两端反序注册、高编号和同名跨表用例验证一致性。再分别测试成员改变、空标签删除、顺序变化和协议 8 客户端被拒绝。对比启用前后的旧配方结果，并用世界格式 8 的测试副本验证读档。

## 后续边界

原版标签机制允许自定义命名空间。示例选择 `mite:ingots/copper`，避免本阶段承诺通用材料目录。需要与其他模组生态互通时，可单独提供 `c:ingots/copper` 等数据文件引用现有标签，无需改动解析器或引入 NeoForge。阶段 13 的 `Ingredient` 可以直接持有命名集合，再单独处理 MITE 子类型与物品属性。

## 10.5　容量样本

在本机 Java 25 独立服务端中注册 10,000 个方块和对应物品、50,000 个独立物品。两组都保留内置铜锭和铜矿石标签。第二组通过仅含数据的测试模组将全部独立物品加入同一个标签，并逐项检查。每组一次，未加载独立贴图。

| 样本 | 注册耗时 | 冻结耗时（含标签和握手摘要） | 堆增量 | 同一引用查询 100 万次 |
| --- | ---: | ---: | ---: | ---: |
| 仅内置 | 352.14 ms | 234.90 ms | 299.00 MiB | 14.98 ms（未命中） |
| 增加 5 万成员标签 | 308.51 ms | 380.02 ms | 311.08 MiB | 30.68 ms（命中） |

堆增量按注册前与冻结后请求 GC 的差值计算。查询循环未单独预热，命中和未命中走不同分支，仅作回归参考。复现命令如下。

```sh
bash gradlew --offline :benchmarkHighway -PhighwayBlocks=10000 -PhighwayItems=50000
bash gradlew --offline :benchmarkHighway -PhighwayBlocks=10000 -PhighwayItems=50000 -PhighwayTags=true
```

## 10.5　实机联机

执行 `bash gradlew --offline :prepareHighwayLive` 和 `python3 tools/highway_live.py`。临时世界中，服务端灯槽 4096，客户端灯槽 4097。客户端首次连接和重连均匹配 `live:lamps`。测试通过掉落、重新放置和覆盖检查。服务端重启后反序注册到 4097，读回原位置，方块仍匹配标签，朝向 6、颜色 23。标签由当前模组数据重新构建。此次使用新建测试世界，未打开用户存档。
