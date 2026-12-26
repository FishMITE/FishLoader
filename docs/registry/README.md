# fish-highway 资源标识符与注册表

设计草案见 [突破方块和物品的固定容量](capacity.md)、[第九阶段规划](stage-9.md) 和 [第十阶段规划](stage-10.md)。下文记录已实现的各阶段行为。

`fish-highway` 是客户端和服务端必选的内置模块，依赖 `fish-mite`。公共 API 使用 [1.21.11 Mojmap 的 Identifier 命名](https://mappings.dev/1.21.11/net/minecraft/resources/Identifier.html)，由父加载器共享。分发包包含 Mojang DFU 8.0.16，协议 10 的注册表头和同步组件使用适配 MITE 数据流的 StreamCodec。尚未引入 Brigadier。游戏侧转换工具由 Knot 加载。

```java
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.ResourceLocations;

var ore = Identifier.fromNamespaceAndPath("example", "copper_ore");
var texture = ore.withPrefix("textures/blocks/").withSuffix(".png");
var location = ResourceLocations.toResourceLocation(texture);
var restored = ResourceLocations.fromResourceLocation(location);
```

`Identifier.parse("stone")` 和 `Identifier.parse(":stone")` 都使用 `minecraft`。非法字符会使 `parse` 抛出 IllegalArgumentException，`tryParse` 则返回 null。标识符按字符集校验，转成 MITE 文件位置时还会拒绝空段、单点和双点。转换使用双参数构造器，保留单字符 namespace。MITE 会将普通文件位置加入资源验证队列，纯身份比较请直接用 Identifier。

运行 `sh gradlew :builtins:fish-highway:test` 验证纯 Java API。运行 `sh gradlew checkBuiltinIndex checkBuiltinBaseline checkLaunchClasspath checkPublication` 验证模块、双端启动和本地产物。

## 第二阶段 2.1–2.3

首次主动访问 `BuiltInRegistries` 时，Knot 在游戏侧创建两张表并绑定 MITE R196 原有对象。普通模组在游戏初始化入口使用。不要在字节码转换器、preLaunch 或 Block、Item 自身尚未完成的静态初始化中查询内置对象。只需要名称时可以提前构建 Identifier 和 ResourceKey。

```java
import net.minecraft.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

var stone = ResourceKey.create(Registries.BLOCK, Identifier.parse("stone"));
Block block = BuiltInRegistries.BLOCK.getValueOrThrow(stone);
Identifier name = BuiltInRegistries.BLOCK.getKey(block);
int slot = BuiltInRegistries.BLOCK.getId(block);
```

- `getValue`、`getKey` 和 `byId` 未命中返回 null，`getId` 返回 -1。反查按对象身份。不同表可使用同一个 Identifier，跨表传递 ResourceKey 会查询失败，跨表注册会抛异常。
- `Registry.register(registry, id, value)` 绑定已构造的对象。普通 MappedRegistry 顺序分配编号，内置表检查 MITE 数组中的原对象并使用最终 blockID 或 itemID。空气保留 0 空槽。迭代跳过空槽，`size()` 是条目数。自建表可在单线程注册后调用 `freeze()`，请勿在模组中冻结共享内置表。
- [vanilla.tsv](../../builtins/fish-highway/vanilla.tsv) 记录静态字段、正式名称和可选的方块物品名称。构建阶段检查重复键并生成字段访问代码。221 个方块各有一个 ItemBlock，另有 446 个独立物品。20 个方块物品需要单独名称，例如 `minecraft:bed` 对应独立的 Item.bed，`minecraft:bed_block` 对应 Block.bed 的 ItemBlock。未写入 itemsList 的 Item.genericFood 不参与绑定。
- [HighwayExports](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java) 列出允许发行的 Mojmap 类。父加载器提供不引用游戏类的通用 API，Knot 提供 Registries 和 BuiltInRegistries。新增类后运行上面的发行和启动检查。
## 第二阶段 2.4　无数字 ID 注册

在普通模组的公共初始化入口注册。完整示例见 [HighwayMod.java](../../tests/mods/highway/HighwayMod.java) 和 [fish.mod.json](../../tests/mods/highway/fish.mod.json)。客户端与服务端都必须执行相同的注册代码。

```java
import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.Item;
import net.minecraft.Material;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class Content {
    public static final CopperOre ORE = Highway.registerBlock(
            Identifier.parse("example:copper_ore"), CopperOre::new);
    public static final Ingot INGOT = Highway.registerItem(
            Identifier.parse("example:copper_ingot"), Ingot::new);

    public static final class CopperOre extends Block {
        CopperOre() { super(Material.stone, new BlockConstants()); }
    }

    public static final class Ingot extends Item {
        Ingot() { super("copper_ingot", 1); }
    }
}
```

- `registerBlock` 自动创建同名 ItemBlock，两个注册表分别绑定方块和物品。第三个参数可传自定义方块物品工厂，例如 `MyBlockItem::new`，构造器接收已初始化的方块。R196 的 `initializeBlock()`、邻面亮度缓存、堆叠上限和合成难度由 Highway 处理。贴图和翻译仍由模组配置。
- `registerItem` 支持 Item 子类调用 `super(String)`、`super(String, int)`、`super(Material, String)` 和 `super(Material[], String)`。不要使用原有的无参占位构造器。只增强 Block 和 Item 两个基类，现有 BlockOre 等子类的构造签名保持原样。
- 工厂必须在本线程构造并返回一个新对象。禁止提前实例化、嵌套注册、在工厂内冻结表或重复消费槽位。重复键、表已冻结和容量不足会在工厂执行前报错。工厂失败后会清理线程上下文并阻止后续 Highway 注册。MITE 构造器会修改全局数组，无法安全回滚，请让异常终止本次启动。
- 分配器在 256–4095 范围内同时检查方块和物品槽位，独立物品使用 4096–31999。内部处理 Item 构造器的 256 偏移。保留原版数字构造器，拒绝后来的数字构造器覆盖 Highway 槽位。旧模组直接写数组仍能绕过检查。
- 即时注册按调用顺序分配。批量注册按 `Identifier.compareTo` 排序，先为整批检查键和预留槽位，构造与核验全部成功后再写表。返回的 Supplier 在整批注册完成后才能读取。排序仅影响同一批次。

```java
var batch = Highway.batch();
var ingot = batch.item(Identifier.parse("example:tin_ingot"), TinIngot::new);
var ore = batch.block(Identifier.parse("example:tin_ore"), TinOre::new, TinOreItem::new);
batch.register();
Item tin = ingot.get();
Block tinOre = ore.get();
```

### 编译和验证

运行 `sh gradlew enhanceHighway shadowJar`。模组编译时使用 `build/generated/1.6.4-MITE-highway.jar` 和 `build/libs/fishloader-<版本>-all.jar`。开发 JAR 仅供本地编译，启动仍使用正常游戏输入。Knot 在 Mixin 之前应用与开发 JAR 一致的 [ASM 规则](../../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java)。独立构建可用以下命令处理已映射、已应用访问拓宽的 R196 JAR。

```sh
java -cp "$FISHLOADER_ALL" org.moddedmite.fishloader.builtin.HighwayConstructors "$MITE_AW" "$MITE_HIGHWAY"
```

运行 `sh gradlew :builtins:fish-highway:test launchTest --tests '*LaunchTest.highway*'` 验证分配边界和双端注册。外部模组只用两个 JAR 编译，启动探针禁用 fish-legacy，覆盖即时注册、批量注册、ItemStack、重复注册、数字槽位冲突、冻结和异常清理。

## 第二阶段 2.5　旧注册事件兼容

**新模组在公共初始化入口使用 Highway。** 通过 `BuiltInRegistries.BLOCK.getKey(block)` 或 `BuiltInRegistries.ITEM.getKey(item)` 获取 Identifier。对同一对象只注册一次，不再调用旧事件或 `setNamespace`。新模组可以关闭 fish-legacy。

从 4.1.1 起，`ItemRegistryEvent`、`BlockRegistryEvent`、`INamespaced`、`IdAllocator.getItemId` 和 `getBlockId` 已标记弃用。旧签名和事件总线继续可用。保留原来的贴图、翻译键与创造栏设置，迁移时请在自己的工厂或构造器中配置这些属性。

### 旧模组的行为

- [LegacyRegistryBridge](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/LegacyRegistryBridge.java) 在旧 Item 和 Block 事件都成功后提交，在成就与配方事件之前完成。回放时也能接收单次旧调用。原有对象和 ItemBlock 直接复用，不重新构造。
- Highway 先连接两张表再读取游戏静态字段。旧事件可能在 `Block.<clinit>` 中触发，早于表创建的绑定先排队，在表连接时处理。内置对象由 vanilla.tsv 的实际绑定标识，旧 getter 不触发游戏初始化。
- 旧分配器的命名映射和显式 `legacy-*.json` 映射可提供候选键；事件 namespace 不参与匹配。旧对象的数值构造参数会在模组类被识别时改成 Highway 分配的内部槽位。仅有贴图名、翻译键或 namespace 而没有稳定 path 的对象需要补显式映射，不能猜出注册键。
- Highway 避让已加载旧模组配置中的编号和已申请的槽位。旧模组在 Highway 分配之后才首次加载的固定编号无法提前预知，冲突时受保护的槽位会拒绝覆盖。旧事件的显式数组别名不会成为第二个注册键。
- [LegacyNamespaceBridge](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/LegacyNamespaceBridge.java) 不保存旧 setter 的值。已注册对象从正式键读取 namespace；未绑定旧对象返回 `"Minecraft"`。ItemBlock 栈查 Block，其余栈查 Item。

[混合启动探针](../../tests/probes/java/smoke/HighwayLegacyProbe.java) 与独立新模组一起运行，覆盖客户端、服务端、提前加载与常规入口、旧事件回放和配方查询。可运行 `sh gradlew launchTest --tests '*LaunchTest.highwayWithLegacy'`。

## 第二阶段 2.6　自动冻结与诊断

在公共初始化入口完成注册即可。加载器负责 `BuiltInRegistries.bootStrap()` 和 `BuiltInRegistries.freeze()`，模组可用 `BuiltInRegistries.isFrozen()` 查询状态。首次直接访问 `BLOCK` 或 `ITEM` 也会触发两张表的初始化。共享表禁止提前单独冻结，模组自己的 `MappedRegistry` 仍可独立冻结。

[RegistryBootstrap](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 在客户端 `Minecraft.<init>` 和服务端 `MinecraftServer.main` 各自调用 `StatList.nopInit()` 之后结束注册。其他位置提前加载 StatList 不会触发冻结。此时 Loader 必须已完成公共和对应端的入口。启用 fish-legacy 时还会检查旧物品、方块事件是否已经成功提交。旧模组的同步回放须在冻结点之前完成。

- 冻结前逐项核对正式名称、运行时 ID、对象身份和 MITE 数组，检查 Highway 方块与同名 ItemBlock 的配对。构造失败、已注册槽位被覆盖或校验失败会阻止本次启动继续注册。请修复冲突并重新启动。
- 缺少正式名称的旧对象保留数字槽位并记录警告。数组别名单独列出，不分配新的正式名称。
- 冻结后仍可查询。Highway 工厂、内置表写入、旧注册事件和写入数组的数字构造器都会拒绝新增内容。直接修改公开数组仍可绕过这些检查。

在 JVM 参数中添加 `-Dfish.debug.dumpRegistries=true` 可在成功冻结后导出六份按键排序的 JSON 文件。默认关闭，写入失败只记录警告。

| 游戏目录下的文件 | 内容 |
|---|---|
| `debug/registries/block.json` | 方块 Identifier 对应的 runtimeId 和类名 |
| `debug/registries/item.json` | 物品 Identifier 对应的 runtimeId 和类名 |
| `debug/registries/entity_type.json` | 实体类型的运行时编号、实现类和 R196 名称 |
| `debug/registries/block_entity_type.json` | 方块实体类型的运行时编号、实现类、R196 名称和有效方块 |
| `debug/registries/unresolved.json` | 只有编号的对象，例如 `item/6000` |
| `debug/registries/aliases.json` | 额外数组槽位，例如 `item/6100` 的 runtimeId 为 3005 表示它指向主槽位 3005 |

运行 `sh gradlew :builtins:fish-highway:test launchTest --tests '*LaunchTest.highway*'` 验证自动冻结、提前加载、旧事件回放、写入保护、损坏槽位和调试导出。双端自动冻结测试实际执行客户端构造器和服务端 main，到达冻结点后立即退出，不进入世界。

导出文件只供调试，启动时不会读取。

## 第三阶段 3.0　ItemStack 持久化

**请使用新测试世界。** 物品栈根节点的 `id` 只接受完整的字符串标识符。旧版数字物品栈不支持读取，也没有旧世界迁移逻辑。区块方块见下文 3.1，计划刻和村庄农田见 3.3，实体和方块实体见 [3.4](#entity-references)，统计和成就见 [3.5](#statistics)。联机换号范围见 [3.6](#network)。模组私有数据仍可能依赖数字映射。旧模组依赖的处理见 [3.8](#id-extend-retirement)。

新模组正常调用 `ItemStack.writeToNBT` 和 `ItemStack.loadItemStackFromNBT` 即可。例如铜锭会写成下面的格式。

```snbt
{id:"example:copper_ingot",Count:16b,damage:0,subtype:0s}
```

- [ItemStackSerialization](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/ItemStackSerialization.java) 按物品对象反查 `BuiltInRegistries.ITEM`。冻结后首次使用时缓存正式名称。读取先还原运行时编号，再交给 MITE 处理数量、耐久、子类型、品质、神器、引用书和自定义标签。方块物品一律查物品表，床的两个键分别为 `minecraft:bed_block` 和 `minecraft:bed`。
- 修改范围包括所有调用这些方法的代码。仅读写物品栈根节点的 `id`，不递归替换同名字段。附魔编号仍为 short。自定义背包或嵌套数据应对每件物品调用标准读写方法。旧模组如果手动调用 `getShort("id")` 或单独保存 itemID，需要自行适配。唱片机只写 `RecordItem`。
- 玩家背包、Anvil 掉落物和容器校验使用完整名称的 Java `String.hashCode()` 作为物品身份输入，保留各自原有的其他计算步骤。校验值仅用于游戏原有的一致性检查，映射查找始终使用完整名称。
- `loadItemStackFromNBT` 仍将空复合标签视作空装备。非空栈缺少 id、数字 id、缩写、非法或未知键会抛出 `MissingRegistryEntryException`。背包和末影箱的键在替换玩家物品前检查。区块读取捕获到此异常时会向上抛出，阻止把读档失败当成区块不存在。3.2 增加了世界级注册名检查，打开世界时不会遍历所有区块。

### 给旧模组配置正式物品名

使用 `-Dfish.debug.dumpRegistries=true` 启动后查看 `debug/registries/unresolved.json`。若存在只有数字编号的物品，客户端内置服务器和独立服务端都会在加载世界前拒绝继续。开启 fish-legacy 后，可在 `config/fish-highway/legacy-items.json` 中填写最终 `Item.itemID` 与正式名称。

```json
{
  "6000": "oldmod:copper_ingot",
  "6001": "oldmod:tin_ingot"
}
```

[LegacyMappings](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/LegacyMappings.java) 在 Item 初始化时预留槽位，旧事件回放完成后、冻结之前绑定。配置应使用主槽位，不能填构造参数或别名。多个槽位指向同一对象时只为主槽位配置一次。非法键、重复条目、缺失对象、与已有正式键或显式 namespace 冲突都会导致启动失败。旧模组固定编号变化时请更新配置中的编号，并保留相同的正式名称。对没有显式 namespace 的对象，配置者须自行核实槽位归属。

### 验证

运行 `sh gradlew launchTest --tests '*LaunchTest.highwayStackRoundTrip' --tests '*LaunchTest.highwayWithLegacy'`。跨进程测试使用 [HighwaySaveProbe](../../tests/probes/java/smoke/HighwaySaveProbe.java) 写入压缩 NBT，在缺少铜锭的进程中检查失败保护，随后将旧槽位分给锡锭并读取。覆盖背包、箱子、唱片机、嵌套栈、物品校验和原有网络物品包格式。测试不会打开玩家世界。

## 第三阶段 3.1　Anvil 区块方块调色板

**仅用于新测试世界。** 本阶段改变了 R196 的磁盘格式，3.0 创建的数字区块也无法读取。区块版本在读取该区块时检查。3.2 在打开世界前另行检查 level.dat。没有引入旧档迁移或世界级编号表。

每个 16×16×16 的 Section 独立保存实际用到的方块。下面是单一方块 Section 中的 `block_states`。

```snbt
{palette:[{Name:"example:copper_ore"}]}
```

- `Level.HighwaySectionVersion` 为整数 1。`Level.HighwaySectionMask` 的第 Y 位表示该高度有一个 Section。空列表也写版本和掩码。
- [Palette](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/palette/Palette.java) 按 `(y << 8) | (z << 4) | x` 的顺序第一次遇到名称时分配局部索引。只有运行时槽位 0 固定表示空气，对应保留名称 `minecraft:air`。调色板第 0 项可以是任意方块。旧别名与主槽位共用正式名称。
- 多种方块时，`block_states.data` 为 IntArray。每个局部索引使用能表示最大索引的最少位数，从低位开始填充 32 位整数，索引不跨整数，余位补零。单一方块省略 data。磁盘不写 `BlockData` 或 `Add`。保留 `Data`（metadata）、`BlockLight` 和 `SkyLight`，各 2048 字节。
- [SectionSerialization](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/SectionSerialization.java) 将 MITE 的坐标与种子校验分量、Y、名称、索引、metadata 和光照一起计算 CRC32C，存入整型 `Blocks`。运行时换号不会改变这个校验值。该校验用于检查数据一致性。
- [AnvilSectionMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/AnvilSectionMixin.java) 在写入队列前生成独立的磁盘数据。读取时先核对坐标、格式、各节名称、数组、索引、校验和掩码，再将临时低字节和可选高半字节数组交给 R196 原有循环重建计数。运行时仍使用 `ExtendedBlockStorage`，方块上限为 4095。
- 缺失注册名、损坏的调色板或校验错误会向上传播，阻止区块提供器把解析失败当成缺少区块。移除了 fish-id-extend 的旧区块转换数组扩容和忽略方块校验失败的分支。[3.8](#id-extend-retirement) 起，实体和方块实体校验失败也会中止区块加载。

### 旧模组的方块名称

开启 fish-legacy 后，在 `config/fish-highway/legacy-blocks.json` 中按最终 `Block.blockID` 配置主槽位，范围 1–4095。文件示例为

```json
{
    "3005": "compat:aliased_block"
}
```

[LegacyMappings](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/LegacyMappings.java) 分别在 Block 和 Item 初始化时读取对应配置并预留槽位。两张表独立解析。未命名的 ItemBlock 还需要在 `legacy-items.json` 配置物品主槽位。加载世界前会检查两张表。已正式绑定的新模组无需配置。

### 验证

运行 `sh gradlew :builtins:fish-highway:test launchTest --tests '*LaunchTest.highwaySectionRoundTrip' --tests '*LaunchTest.highwayWithLegacy'`。测试使用临时目录和替代的世界服务，通过 R196 Anvil 读写实际区域文件。四个进程依次写入、缺失方块、换号后读取并重存、再次换号读取两个区块。第二个区块在重存过程中保持未加载。测试还覆盖写入时槽位被替换、错误坐标、旧格式、重复高度、越界索引、错误长度、校验失败和光照保留。未启动完整游戏世界。

<a id="world-validation"></a>

## 第三阶段 3.2　世界版本与注册表快照

**当前可读取格式 8 和 9，保存时写入 9。** 3.2 之前的世界缺少快照，3.2 的版本 1 仍用数字保存计划刻和农田作物，3.3 的版本 2 仍用数字保存部分实体引用，3.4 的版本 3 仍按数字保存统计和成就。版本 4 仍用旧名保存实体和方块实体。版本 5 仍按数字保存刷怪蛋，刷怪笼也沿用旧名。版本 6、7 缺少后续格式要求的数据。加载器阻止 R196 自动转换旧地图。

[SaveHandlerMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/SaveHandlerMixin.java) 在单人模式首次保存和服务端带玩家信息的保存过程中，都会将快照写入 `level.dat` 的 `Data.FishHighway`。每次保存写入全新的 NBT 对象，沿用 MITE 的文件轮换流程。

| 字段 | 含义 |
| --- | --- |
| `Data.version` | Anvil 存储版本 19133，单人模式首次保存也写入 |
| `Data.fml_version` | 保留旧模组使用的 FML 版本，独立于 Highway |
| `Data.FishHighway.DataVersion` | 整数 9，兼容读取 8 |
| `Data.FishHighway.Registries["minecraft:block"]` | 全部已注册方块的正式名称，按字符串排序，不含虚拟空气 |
| `Data.FishHighway.Registries["minecraft:item"]` | 全部已注册物品的正式名称，包括 ItemBlock |
| `Data.FishHighway.Registries["minecraft:entity_type"]` | 全部实体类型的正式名称 |
| `Data.FishHighway.Registries["minecraft:block_entity_type"]` | 全部方块实体类型的正式名称 |
| `Data.FishHighway.RegistryChecksum` | 六组有序名称的 CRC32C，用于检查列表损坏 |

[RegistrySnapshot](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/RegistrySnapshot.java) 只记录完整的 `namespace:path`。数字编号、别名、旧 namespace 大小写和调试导出都不参与比较。六张表分别校验，同名条目不能跨表补位。

- **增加内容**可以打开世界。下次保存时，快照会包含新增名称。该策略覆盖所有注册项，因此即使没有实际使用，随后移除也会阻止加载。
- **注册名丢失或改名**会停止加载，日志按注册表列出缺少的名称。单人模式启动时会显示错误界面。请恢复缺少的模组或原有正式键。
- **只改变运行时编号**可通过快照校验。模组私有 NBT 仍可能保存数字，请继续保持这些内容的编号稳定。快照不会扫描所有玩家和区块文件。
- **主文件存在**时优先检查主文件。读取失败、格式或校验错误、缺少注册名都不回退到较旧的备份。主文件缺失且没有中断写入的 `level.dat_new` 时，才允许读取 `level.dat_old`，它也必须通过相同检查。
- **缺少主文件和备份**时，[WorldRegistryValidator](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/WorldRegistryValidator.java) 只允许空目录及初始化产生的 `session.lock`、空的 `data` 和 `players` 目录、`.DS_Store`。其他残留内容或孤立的 `level.dat_new` 会阻止创建世界，避免覆盖原有数据。存档列表的只读预览仍沿用游戏逻辑。

### 验证

运行 `sh gradlew launchTest --tests '*LaunchTest.highwayWorldRoundTrip' --tests '*LaunchTest.highwayAutomaticFreeze'`。四个进程在临时目录中使用真实的 AnvilSaveHandler 依次执行首次保存、增加内容并保存玩家数据、缺模组时拒绝加载和覆盖、换号后重存。测试比较主文件与备份的原始字节，覆盖版本错误、损坏的 NBT、快照截断、重复键、仅有备份和中断写入。客户端测试拦截实际显示调用来确认错误界面类型，不启动渲染器。

## 第三阶段 3.3　计划刻和村庄农田

**请使用新世界。** 本阶段将 `Data.FishHighway.DataVersion` 从 1 升到 2，进入世界前就会拒绝原先的数字引用格式。区块调色板本身没有变动，`HighwaySectionVersion` 仍为 1。也不会改动 R196 的 Anvil 版本或 `fml_version`。

### 计划刻

[AnvilTickMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/AnvilTickMixin.java) 只将 `Level.TileTicks[].i` 写成方块注册名。计划刻可以引用本节调色板中没有的方块，每条记录独立查 `BuiltInRegistries.BLOCK`。

```snbt
{TileTicks:[{i:"example:copper_ore",x:65,y:128,z:49,t:31,p:-3}]}
```

[ScheduledTickSerialization](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/ScheduledTickSerialization.java) 在 R196 调用第一次 `scheduleBlockUpdateFromLoad` 前解析整张列表。仅临时副本中的 `i` 会换成当前数字编号。坐标、相对延迟 `t` 和优先级 `p` 保留原有整数语义，包括负值。没有计划刻时允许省略列表。未知名称、数字引用、缺字段和错误类型会阻止调度整个列表，异常会传回区块加载器。

### 村庄结构

[VillageFieldMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/VillageFieldMixin.java) 接入 R196 的两种农田组件，沿用 `MapStorage` 和 `MapGenStructureIO`。结构类型和普通整数字段保持原义。

| 组件 | 结构 id | 保存为方块注册名的字段 |
| --- | --- | --- |
| ComponentVillageField | ViDF | CA、CB、CC、CD |
| ComponentVillageField2 | ViF | CA、CB |

已核对 R196 结构组件的 NBT 整数写入点。朝向、边界框、村民数量、地面高度、生成种子等保持原格式。区块的 `pending_sand_falls` 记录局部位置和高度，也保持数字格式。旧 McRegion 转换器的 `TileTicks` 复制路径仍由 3.2 禁止执行。

### 验证

运行 `sh gradlew launchTest --tests '*LaunchTest.highwaySectionRoundTrip' --tests '*LaunchTest.highwayWorldRoundTrip'`。四进程区块测试使用实际的区域文件和 `data/Village.dat`，用测试队列接收 R196 的计划刻调度调用。覆盖换号后重存、4095 号方块、延迟与优先级、两种农田、缺失模组和损坏引用。区块中仅计划刻引用缺失方块时也会拒绝加载，不向测试队列提交部分结果。测试没有运行完整世界的时间循环。

<a id="entity-references"></a>

## 第三阶段 3.4　实体和方块实体的方块、物品引用

世界格式升至 3。以下字段写入完整注册名，读档时按当前进程的注册表解析。实体和方块实体本身的类型名仍由 R196 处理。只转换已确认语义的字段，不遍历改写模组私有数据。

| 对象 | 存档字段 | 保留的数据和约束 |
| --- | --- | --- |
| 下落方块 | `BlockState.Name` 和字节 `BlockState.Meta` | 移除 `Tile`、`TileID`、`Data`。保留计时、伤害和嵌套的 `TileEntityData`。拒绝空气，防止被游戏替换为沙子 |
| 自定义矿车外观 | `DisplayTile` | 保留显示数据和偏移量，区分默认外观和显式空气 |
| 移动活塞 | `blockId` | 保留 `blockData`、朝向和进度 |
| 末影人 | `carried` | 空手写入 `minecraft:air`，另存 `carriedData` |
| 箭、投掷物、火球、鱼钩 | `inTile` | 从完整的整数槽位取名，保留坐标和嵌入状态 |
| 箭 | `arrow_item_id` | 按物品表解析，目标必须是 `ItemArrow` |

缺少引用、数字标签或无效注册名会触发注册表读写异常。下落方块使用临时副本向 R196 提供数字字段。投射物读取时跳过原有的单字节编号，在方法返回前恢复完整编号。

末影人的 DataWatcher 第 16 项改为 short，可携带方块表扩至 4096 项。箭的生成包仍用两个字节存放方块和元数据，首字节为编号低 8 位，次字节高 4 位为编号高位、低 4 位为元数据。客户端和服务端须一起升级。3.6 起由连接映射换算这些字段。

### 验证

运行 `sh gradlew launchTest --tests '*LaunchTest.highwayEntityRoundTrip' --tests '*LaunchTest.highwayWorldRoundTrip'`。[实体探针](../../tests/probes/java/smoke/HighwayEntityProbe.java) 在独立进程间传递压缩 NBT，检查替换旧槽位、缺失注册名、错误物品类型、数值标签和源数据完整性。服务端另写出 DataWatcher 与连续的箭生成包，客户端检查 0、128、255、256、2652、4095 和包边界。测试使用无世界实体和字节流，不启动完整联机游戏。

<a id="statistics"></a>

## 第三阶段 3.5　统计与成就

世界格式升至 4，需新建世界。[StatSerialization](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/StatSerialization.java) 在注册表冻结时补齐晚于 StatList 初始化的方块、物品和配方统计。游戏内的 StatBase、数字数组、成就注册事件和网络包沿用 R196 接口。请在冻结前完成注册。

玩家 `stats` 按类别分组，每组内用完整注册名作键。读取时先校验所有字段，再更新玩家统计。计数用 int，游戏时间和距离用 long，成就用 byte。

| 类别 | 名称来源 |
| --- | --- |
| `minecraft:mined` | 方块表 |
| `minecraft:used`、`minecraft:broken`、`minecraft:crafted` | 物品表，包括 ItemBlock |
| `minecraft:custom` | 普通统计的未翻译名称，例如 `stat.jump` 对应 `minecraft:jump` |
| `mite:achievement` | 成就构造时传入的名称，例如 `openInventory` 对应 `mite:open_inventory` |

模组可直接将 `example:first_pick` 作为成就构造器的名称参数。普通统计和成就优先使用显式注册名，无命名空间的驼峰名称转为下划线形式，其他旧名称用 `fish_legacy` 和原文的 UTF-8 十六进制编码保存。同类别重名会中止启动。世界记录的 `achievements[].stat_id` 使用相同的成就名称，保留玩家名和日期。缺失或重复的世界成就会阻止加载。

客户端在游戏目录的 `fish-highway/stats/` 保存本地统计，沿用原有 JSON 结构，使用 `minecraft:mined|example:copper` 形式的组合键参与校验。旧数字统计文件留在原处。读取错误会阻止本次会话覆盖损坏的客户端统计。

关键验证用 `sh gradlew launchTest --tests '*LaunchTest.highwayStatRoundTrip'`。[统计探针](../../tests/probes/java/smoke/HighwayStatProbe.java) 覆盖方块、工具和成就换号，检查玩家 NBT 编解码、世界成就和客户端文件。

<a id="network"></a>

## 第三阶段 3.6　联机注册表同步

**客户端和服务端必须同时升级。** 5.10 起网络协议版本为 4，世界格式保持 6。两端可以按不同顺序注册同一批内容。服务端使用自己的数字编号，客户端为每条 TCP 连接建立独立的换算表。例如服务端 4095 和客户端 1024 同为 `probe:high` 时，接收区块后客户端会在本地存入 1024。

1. 冻结注册表时，[RegistryLayout](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 按名称排序，计算方块、物品、实体类型、方块实体类型、统计和成就的 SHA-256 摘要。物品形式、基础耐久和统计值类型也参与比较。运行时编号不参与摘要。
2. Packet2 保留原有模组检查，在 signatures 中增加 `fish-highway/5/<摘要>`。服务端要求原始 FishModLoader 标记和唯一匹配的 Highway 标记。缺失、重复、协议或内容不一致都会拒绝登录。纯客户端模组可以保留，但双方须具有相同的注册项。
3. Packet1 在原始登录数据之前写入协议标记、摘要和各表按相同顺序排列的编号。方块、物品和已绑定实体类型的编号各占两个字节，统计各占四个字节。客户端按本地表长度读取，检查重复、越界和 ItemBlock 配对，随后解析登录包内的世界成就。
4. [RegistryConnection](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryConnection.java) 在读包、发包和处理队列时绑定当前连接。映射相同时沿用原编号。独立连接不共享映射，不改变全局注册表或存档。单人内存连接没有网络编解码。

| 路径 | 换算位置 |
| --- | --- |
| ItemStack、手持物、右键、地图 | 创建物品栈前换算，发回服务端时反向转换，保留空槽 |
| Packet51、56 | 在 `Chunk.fillChunk` 合并低字节和高四位后，执行 `removeInvalidBlocks` 前换算 |
| Packet52、53、54、97 | 单块更新、方块事件和多块更新。52 使用 R196 的 12+4 位布局，97 支持每条 5 或 6 字节 |
| 生成包、实体元数据和特效 | 下落方块、箭、末影人、矿车、破坏特效及部分 R196 信号 |
| 登录成就、Packet91、93、200 | 根据统计名称换算。Packet91 在选择数值宽度前完成转换 |

模组自定义包、插件消息、私有 NBT 和自行打包的整数没有通用字段定义，仍需由发送方和接收方约定。建议在这类数据中传完整注册名。协议不改变实体实例编号、药水、包号等其他编号。

运行 `sh gradlew launchTest --tests '*LaunchTest.highwayNetworkRoundTrip'`。[双进程探针](../../tests/probes/java/smoke/HighwayNetworkProbe.java) 使用游戏封包读写和字节流，验证换号、连续封包边界、客户端回包、区块高位、多块更新、错误摘要和连接隔离。该测试不启动完整的多人游戏。

<a id="runtime-slots"></a>

## 第三阶段 3.7　运行时编号与旧接口

新模组继续用 `Highway.registerBlock` 和 `Highway.registerItem`。注册名决定内容身份，R196 在内存里仍用数组下标。[RuntimeSlots](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RuntimeSlots.java) 定义容量和构造器偏移。世界格式保持 4，联机协议保持 1。

| 对象 | 运行时约定 |
| --- | --- |
| 方块 | `Block.blocksList` 和光照表各有 4096 项。0 代表空气，数字构造器只接受 1–4095。Highway 从 256 起同时预留方块及物品槽位。 |
| 物品 | `Item.itemsList` 保持 32000 项，独立新物品从 4096 起分配。旧 `Item` 构造器将实参加 256，最后一个合法实参为 31743。 |
| 区块 | World、Chunk 及其优化读取统一调用 `getExtBlockID` 合并低 8 位和高 4 位。写入超范围值会在修改区块前抛出异常。 |

旧模组若用 `Block.blocksList[stack.itemID]` 判断物品类型，独立物品可能越界。请先检查 `stack.getItem() instanceof ItemBlock`，再用 `getBlock()` 取方块。需要按编号查询时可用带范围检查的 `Block.getBlock(int)`。地图计数和选色循环、火焰表及方块初始化循环均覆盖 4096 项。

两个 `IdUtil` 和 `reload.utils.id` 包由必需模块 fish-highway 提供，保留原包名及 Knot 归属。旧 `PacketIds` 转发到与 `PacketRegisterEvent` 相同的计数器。旧事件仍需启用 fish-legacy。配置保留 `config/id/!ranges.cfg` 和每个模组的 `.cfg`，新分配的编号随当次调用保存。

例如 `IdAllocator.getItemId` 从内部值 31487 计算得到 31743。旧模组先减 256 再构造会占用 31743，直接构造则占用 31999。分配器会为两种写法预留位置。已有配置的值保持原样，无法唯一判断的名称仍需手动映射。

<a id="id-extend-retirement"></a>

## 第三阶段 3.8　移除 fish-id-extend

独立子项目、内置模块声明和旧 Mixin 配置已移除。新模组在 `fish.mod.json` 里依赖 `"fish-highway": "*"`。旧清单里的 `fish-id-extend` 由 fish-highway 提供为别名，按当前加载器版本参与依赖解析。按旧 ID 查询会取得同一个模组，初始化和握手都不会多出一个模块。旧的 `org.moddedmite.fishloader.builtin.id_extend.api.PacketIds` 保留为弃用转发类。

| 旧职责 | 当前实现 |
| --- | --- |
| 装备渲染和掉落物爆炸 | [BlockItemSlots](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/BlockItemSlots.java) 用 `ItemBlock.getBlockID()` 取得实际方块编号。玩家、人形生物、雪人和女巫的类型判断和查表使用同一编号。普通物品即使编号低于 4096 也不会进入方块分支。 |
| 药水编号 | [fish-mite](../../builtins/fish-mite/src/main/java/org/moddedmite/fishloader/builtin/mite/game/mixin/PotionMixin.java) 保留 256 个槽位，与 Packet41 的单字节字段一致。药水继续使用数字编号。 |
| NBT 数值读取 | 恢复 R196 的 `getByte`、`getInteger` 和 `getLong` 行为。字段不存在时仍返回零，类型不匹配时报告错误。模组读取可选的多类型字段时，应先用 `getTag` 检查类型。 |
| 实体与方块实体校验 | [AnvilItemChecksumMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/AnvilItemChecksumMixin.java) 检查 `Entities`、`TileEntities` 两个整数校验值和对应的 `EntityData`、`TileEntityData` 列表。物品身份沿用注册名计算，校验不匹配时中止加载。 |

区块提供器会向上抛出校验失败及 NBT 类型错误，避免将读取失败的区块当成空缺并重新生成。遇到此类错误，保留原区域文件，根据日志中的坐标检查备份和模组配置。世界格式仍为 4，联机协议仍为 1。

可用 `sh gradlew checkBuiltinIndex launchTest --tests '*MixinTest.appliesBuiltinMixins' --tests '*LaunchTest.highwayWithLegacy' --tests '*LaunchTest.highwaySectionRoundTrip' --tests '*LaunchTest.highwayStackRoundTrip'` 复查两种加载器包、双端注入、旧模组兼容和损坏区块处理。渲染测试检查注入与方块解析，未启动图形窗口。

## 第四阶段 4.0　默认翻译键和贴图标识符

通过 Highway 无编号构造器创建的物品和方块可以直接调用 `getDescriptionId()`。例如 `example:metals/copper` 的物品默认返回 `item.example.metals.copper`，方块和对应的 ItemBlock 返回 `block.example.metals.copper`。斜杠只在翻译键中转为点，注意避免与含点路径的翻译键重名。可重写该方法自定义翻译键。数字构造器仍沿用 MITE 的未本地化名称。

物品构造器用 `super((String) null)` 选择默认贴图，显式字符串原样保留。方块默认使用注册名，子类可调用 `setTextureName` 覆盖。默认图标名保留完整的 `example:metals/copper`。本阶段仍使用 MITE 图集目录和原有显示名称查询，现代语言文件和贴图目录分别留给 4.3 和 4.4。更新开发环境时重新执行 `sh gradlew enhanceHighway shadowJar`。

## 第四阶段 4.1　Item.Properties

普通物品可以直接构造，自定义物品可在子类里调用 `super(new Item.Properties()...)`。两者均须在 Highway 物品工厂中创建。示例见 [HighwayMod](../../tests/mods/highway/HighwayMod.java)。

```java
public static final Item CHIP = Highway.registerItem(Identifier.parse("example:chip"),
        () -> new Item(new Item.Properties()
                .material(Material.stone)
                .stacksTo(32)
                .craftingDifficulty(10)));
```

- 普通物品默认沿用 R196 的 16 件堆叠，`stacksTo` 接受 1 到 64。材料和合成难度分别写入 MITE 的材料列表和作为配方成分的难度。
- `durability(500)` 将堆叠上限设为 1。子类须实现 `IDamageableItem` 并提供 `getNumComponentsForDurability()` 和 `getRepairCost()`。R196 通过该接口判断能否损耗。
- 可选的 `setId(ResourceKey<Item>)` 校验声明和注册键一致。省略时直接使用工厂的注册名。`texture(Identifier)` 仅覆盖图标名。
- 旧字符串构造器继续可用。若之前使用 `super(null)`，重新编译时需改成 `super((String) null)` 或 `super(new Item.Properties())` 以消除重载歧义。

## 第四阶段 4.2　BlockBehaviour.Properties

使用 `net.minecraft.world.level.block.state.BlockBehaviour.Properties` 声明方块属性。继续使用 MITE 的 `net.minecraft.Block` 和 `Material`。子类可以调用 `super(properties)`，普通方块可以直接构造。

```java
public static final Block ORE = Highway.registerBlock(Identifier.parse("example:ore"),
        () -> new Block(BlockBehaviour.Properties.of()
                .material(Material.stone)
                .strength(3.0F, 5.0F)
                .lightLevel(10)));
```

- 必须指定材料。`constants(BlockConstants)` 可传入 MITE 构造参数，省略时每次创建新的 BlockConstants。`setId` 可校验方块键，`texture` 可覆盖默认图标。
- `strength(hardness, resistance)` 分别指定硬度和爆炸抗性。硬度允许 -1 表示不可破坏，抗性必须非负。单参数版本用硬度作为抗性，最低为零。`instabreak()` 将两者设为零。R196 的 setResistance 不写入属性，因此在 Block.getExplosionResistance 读取显式抗性。未设置时保留原版查询。
- `lightLevel(int)` 接受 0 到 15 的固定亮度，`randomTicks()` 开启随机刻。属性在 initializeBlock 和配对 ItemBlock 创建之前生效。不引入 BlockState 或按状态计算亮度的回调。

## 第四阶段 4.3　客户端翻译

使用 Highway 无编号构造器的物品、方块和配对 ItemBlock 在客户端优先查询 `getDescriptionId()`。例如 `assets/example/lang/zh_cn.json` 可以直接写成

```json
{
  "item.example.copper_ingot": "铜锭",
  "block.example.copper_ore": "铜矿石"
}
```

物品与方块使用不同前缀，方块物品默认沿用方块的键。现代键在当前翻译表中缺失时继续执行 MITE 原有名称查询。数字构造器创建的旧物品和方块保留原查询行为。自定义显示方法若完全覆盖基类逻辑，仍由模组自行处理。

客户端按语言、资源包优先级、文件格式的顺序合并。同一资源包中依次读取 `zh_CN.lang`、`zh_CN.json`、`zh_cn.json`，相同键后读覆盖先读。语言重载后重新查询，不缓存显示结果。服务端不加载客户端语言包。

## 第四阶段 4.4　客户端图集贴图

新模组可直接按注册名放置 PNG。普通物品 `example:metals/copper_ingot` 对应 `assets/example/textures/item/metals/copper_ingot.png`，方块 `example:copper_ore` 对应 `assets/example/textures/block/copper_ore.png`。使用 `texture(Identifier)` 时按指定图标名解析，不在标识符里写目录前缀和扩展名。

客户端构建图集时逐包从高到低查找。在同一包里优先使用 `textures/item/` 和 `textures/block/`，然后查找旧的 `textures/items/` 和 `textures/blocks/`。沿用选中路径读取相邻的 `.png.mcmeta`。资源包变化时清空按域缓存的包顺序。单字符命名空间也会保留。

此规则只应用于默认资源管理器下非 minecraft 域的图集加载。直接调用 ResourceManager.getResource 仍需使用实际文件路径。未接入 JSON 模型。

## 第四阶段 4.5　无物品形式的方块

```java
public static final Block INTERNAL = Highway.registerBlockOnly(
        Identifier.parse("example:internal"),
        () -> new Block(BlockBehaviour.Properties.of().material(Material.stone)));
```

`registerBlock` 继续创建默认或自定义 ItemBlock。`registerBlockOnly` 和批量版本 `batch.blockOnly` 只写入 BLOCK，仍执行方块初始化和亮度缓存计算。MITE 会用 blockID 索引物品数组，因此同编号的物品槽保持为空并受写入保护，冻结时再校验一次。同一批次允许用相同 Identifier 注册独立普通物品，分配不同的运行时编号。

无物品方块的基类行为禁止携带、精准采集、自身掉落和中键选取，不生成创造栏物品栈。需要掉落其他物品时由子类明确指定。不要用此类方块构造 ItemStack。方块存档和网络同步继续使用方块注册表，世界版本和握手协议保持不变。

## 第四阶段 4.6　类型化注册键与查询

`Highway.itemKey(id)` 和 `Highway.blockKey(id)` 从 Identifier 创建对应的 ResourceKey，无需访问游戏数组。立即注册和批量注册的所有入口都接受类型化键，原有 Identifier 重载继续可用。提交其他注册表的键会在工厂运行前失败。

```java
var chipKey = Highway.itemKey(Identifier.parse("example:chip"));
var oreKey = Highway.blockKey(Identifier.parse("example:ore"));
var batch = Highway.batch();
var chip = batch.item(chipKey, () -> new Item(new Item.Properties().stacksTo(32)));
var ore = batch.block(oreKey, CopperOre::new);
batch.register();

Item value = BuiltInRegistries.ITEM.getValueOrThrow(chipKey);
ResourceKey<Item> key = BuiltInRegistries.ITEM.getResourceKeyOrThrow(chip.get());
Optional<ItemBlock> form = Highway.getBlockItem(ore.get());
```

批量句柄在 register 成功后才能读取。查询必需条目时，getValueOrThrow 接受 Identifier 或 ResourceKey。可选条目使用 getOptional 和 getResourceKey。getBlockItem 按已注册方块的槽位和实际对象关系查询，支持名称不同的原版方块物品。无物品方块即便存在同名普通物品也返回空。

## 第四阶段 4.7　旧事件与资源接口

4.1.2 保留旧事件总线、接口类名和方法签名。旧 namespace 和资源方法补充了弃用标记，旧模组仍可通过 fish-legacy 调用。

| 旧用法 | 新模组写法 |
| --- | --- |
| ItemRegistryEvent、BlockRegistryEvent | 在公共初始化入口调用 Highway.registerItem、registerBlock 或 registerBlockOnly |
| setNamespace | 在注册时传入完整的 Identifier 或 ResourceKey |
| getNamespace、hasNamespaceSet | 对所属注册表调用 getResourceKey(value)，从返回的键读取 identifier().getNamespace() |
| IItemStack.getNamespace | 用物品栈的 getItem() 查询 ITEM，需注意旧接口对方块物品返回的是方块的 namespace |
| setItemTextureName、setBlockTextureName、getTexturePrefix | 默认沿用注册名，需要时使用 Properties.texture 和 Identifier.withPrefix |
| setBlockUnlocalizedName | 使用默认翻译键，也可重写 getDescriptionId() |

Highway 无编号工厂预留槽位后，旧注册事件会在修改名称、贴图、创造栏或创建方块物品之前拒绝这些目标。构造期间也不能通过 setNamespace 抢先写入旧值。旧分配器和物品数组别名避开预留槽，包括无物品方块对应的空槽。原有旧方块仍能先通过方块事件注册，再通过物品事件补上 ItemBlock。

这些检查覆盖加载器提供的注册入口。旧 namespace 参数和 setter 无效，旧数字注册参数不决定内部槽位；缺少稳定键的旧对象需要显式迁移映射。显示名称、贴图和创造栏参数仍按原义处理。

<a id="entities"></a>
## 第五阶段总结　R196 实体与方块实体

**第五阶段当时使用世界格式 6、联机协议 4。** 当前格式已由第七阶段升级到世界格式 7、联机协议 5。客户端和服务端一起升级，使用新世界。旧 Mod 可以继续通过 fish-legacy 注册，旧数字存档不提供迁移。以下按开发任务列出当前入口，5.0 至 5.13 各节记录实现过程。

| 开发任务 | 推荐入口 | 说明 |
|---|---|---|
| 注册实体 | [Highway.registerEntityType](#entity-registration) | 在公共初始化入口传入稳定资源名、精确实现类和工厂。客户端渲染器另行注册 |
| 注册方块实体 | [EntityBlock 和 BlockEntityType](#block-entity-provider) | 方块实现提供者接口，先注册方块，再绑定方块实体类型 |
| 保留旧事件 | [fish-legacy 名称映射](#legacy-entity-types) | 旧游戏名用于兼容查询，持久化使用正式资源名 |
| 保存自定义字段 | [实体 NBT](#entity-storage) | 游戏负责类型键，Mod 自行读写业务字段。跨启动保存引用时使用完整资源名 |
| 非生物实体首次生成 | [SpawnData](#entity-spawn-data) | 在加入客户端世界前读取一次，最多 4096 字节 |
| 追踪期间同步变化 | [SynchedEntityData](#entity-metadata) | 通过 DataWatcher 发送初始值和增量。支持物品栈、UUID、方块状态和资源名 |
| 排查绑定冲突 | [冻结校验和报告](#entity-diagnostics) | 使用 `-Dfish.debug.dumpRegistries=true` 检查正式名称和游戏映射 |

区分三种身份。以投射物为例，`example:bolt` 是跨启动的类型键，EntityList 的整数是本次运行的类型编号，`entityId` 指向世界中的某一个投射物。登录按类型键协商编号映射，转换类型编号时保留实例编号。不要把报告中的 runtimeId 固化到配置或 NBT 中。

可编译示例见 [外部 Mod](../../tests/mods/highway/HighwayMod.java)。[实体存档探针](../../tests/probes/java/smoke/HighwayEntityProbe.java) 展示换号读档和缺失类型保护，[联机探针](../../tests/probes/java/smoke/HighwayNetworkProbe.java) 展示父子类字段、生成数据和跨端换号。探针使用独立 JVM 和实际封包字节流，未覆盖完整多人游戏中的放置、渲染或断线重连。

## 第五阶段 5.0　实体类型与方块实体类型

`BuiltInRegistries.ENTITY_TYPE` 和 `BLOCK_ENTITY_TYPE` 使用独立的键空间，与方块和物品一起冻结。通过 `Highway.entityTypeKey(Identifier)` 或 `Highway.blockEntityTypeKey(Identifier)` 创建键，向 Builder.build 和 Registry.register 传入同一个键。使用注册表的 getResourceKeyOrThrow 可从类型对象反查键。

`EntityType.Builder.of((type, world) -> new MyEntity(world), MobCategory.CREATURE)` 保存工厂，调用类型的 create(world) 时才创建实例。5.0 只记录尺寸、追踪范围和更新间隔，5.7 起接入游戏运行时。`BlockEntityType.Builder.of(MyTileEntity::new, block)` 接受一个或多个有效方块，提供 create() 与 isValid(block)。

5.0 仅建立类型定义和注册表。表内索引不能用作 EntityList 编号。内置类型绑定、游戏实例反查、旧事件、存档和网络仍沿用 R196 原路径。

## 第五阶段 5.1　R196 内置类型绑定

`VanillaEntityBindings` 在方块、物品绑定之后注册 85 个实体类型和 21 个方块实体类型。内置实体沿用 R196 的 EntityList 编号，包括 200 的 `minecraft:end_crystal` 和 512 起的 MITE 实体。方块实体仅有表内索引。模组类型的游戏编号绑定见 5.2。

```java
var zombie = Highway.getEntityType(EntityZombie.class).orElseThrow();
var key = BuiltInRegistries.ENTITY_TYPE.getResourceKeyOrThrow(zombie);
var strongbox = Highway.getBlockEntityType(TileEntityStrongbox.class).orElseThrow();
boolean valid = strongbox.isValid(Block.chestCopper);
```

按精确类反查，未绑定的子类返回空。R196 的 Mob 和 Monster 是抽象基类，仅支持查询，调用 create 会抛出 UnsupportedOperationException。金属箱共用 `mite:strongbox`，普通箱和陷阱箱共用 `minecraft:chest`。方块实体工厂提供无参实例，实际放置仍由游戏方块提供者处理。此阶段保留原有实体创建、旧事件、存档和网络路径。

<a id="entity-registration"></a>
## 第五阶段 5.2　无编号实体注册

在公共初始化入口绑定具体实现类。MITE 需要在首次创建前建立类到名称和编号的反查，因此这里显式传入 Class，注册时不会调用工厂。

```java
var projectile = Highway.registerEntityType(
        Identifier.parse("example:projectile"), Projectile.class,
        EntityType.Builder.of(Projectile::new, MobCategory.MISC));
var storage = Highway.registerBlockEntityType(
        Identifier.parse("example:storage"), Storage.class,
        BlockEntityType.Builder.of(Storage::new, ModBlocks.STORAGE));
```

实体工厂接收类型和 World，只有 World 参数时用 `(type, world) -> new Projectile(world)`。方块实体工厂使用无参 Supplier。两者都要求工厂返回声明的精确类。也可用 `Registry.register(registry, key, builder.build(key, implementation))`。5.0 的单参数 build(key) 仅创建注册表定义。

实体编号从 541 开始查找，跳过已占用的 Highway 和 EntityList 编号，最大 32767。方块实体只绑定名称与类。按名、按编号和从 NBT 创建新注册的类型时会调用工厂。新增的 Entity.getType() 与 TileEntity.getType() 可在增强开发包和运行时使用，未绑定的类会抛出 IllegalStateException。需要兼容未绑定类型时可使用 Highway 的 Optional 查询。

旧事件分配器、世界快照和联机映射见 5.3 至 5.6。自定义非生物实体的追踪和发包见 5.9 至 5.10。完整示例见 [HighwayMod](../../tests/mods/highway/HighwayMod.java)。

<a id="legacy-entity-types"></a>
## 第五阶段 5.3　旧实体注册兼容

fish-legacy 保留并弃用 `EntityRegisterEvent`、`TileEntityRegisterEvent` 和 `EntityUtil`。事件仍在 R196 对应类初始化时发布。先于 Highway 的注册会暂存，在内置类型绑定后导入。后续事件直接写入对应注册表。冻结前会触发尚未初始化的旧表，冻结后拒绝注册。

| 旧事件输入 | 默认正式键 |
| --- | --- |
| 实体 namespace 为 Compat，名称为 OldProjectile | `compat:old_projectile` |
| 实体旧重载省略 namespace，名称为 OldProjectile | `minecraft:old_projectile` |
| 方块实体 OldStorage | `legacy:old_storage` |
| 任一事件传入 example:OldStorage | `example:old_storage` |

两个事件都保留原名查找和原有反查结果，并额外接受正式键。旧实体的刷怪蛋颜色、显式编号和旧 namespace 视图保留。旧工厂沿用公开的 World 构造器或方块实体无参构造器。旧事件没有提供方块列表，因此导入的方块实体类型不会通过 isValid 声明适用方块，放置仍交给游戏。

可在 `config/fish-highway/legacy-entities.json` 和 `config/fish-highway/legacy-block-entities.json` 中用区分大小写的旧名称指定正式键。配置优先于默认命名规则。例如方块实体配置可写为

```json
{"OldStorage":"compat:custom_storage"}
```

旧名称、实现类、正式键及实体编号发生冲突时拒绝覆盖。旧分配器避开 200 的末影水晶和 512 至 540 的 MITE 实体。Highway 自动分配会跳过旧分配器已加载的范围和已分配编号。已有配置如指定了冲突编号，须先修正配置。旧事件类型同样参与 5.4 的存档转换和 5.6 的联机映射。

<a id="entity-storage"></a>
## 第五阶段 5.4　实体和方块实体存档

**需要新世界。** `Data.FishHighway.DataVersion` 升至 5。旧版本在进入世界前就会被拒绝。世界快照把实体类型和方块实体类型分别纳入名称校验和 CRC32C，添加类型或改变运行时编号仍允许读取。移除快照中已有的类型会阻止加载和覆盖保存。

普通实体和骑乘实体分别通过 `writeToNBTOptional` 和 `writeMountToNBT` 写入完整的类型键。方块实体由 `TileEntity.writeToNBT` 写入类型键。旧事件注册的类型也使用正式键，原名仍可用于游戏内创建和查询。玩家自身的数据、实体实例编号、UUID 和模组自定义字段沿用现有路径。

读取时按所属注册表解析字符串 `id`，调用对应工厂并校验实例类型，再交给游戏恢复字段。Anvil 在挂载实体前预先检查 EntityData、嵌套 Riding 和 TileEntityData。未知键、裸名、错误的标签类型或工厂失败会中止加载。刷怪笼和刷怪蛋中的类型引用见 5.5，联机映射见 5.6。

## 第五阶段 5.5　刷怪蛋、刷怪笼和刷怪矿车

**需要新世界。** `Data.FishHighway.DataVersion` 升至 6，以免旧区块里的数字刷怪蛋在实体换号后指向其他类型。注册表快照仍沿用 5.4 的四张表。

| 位置 | 存档写法 |
| --- | --- |
| `ItemMonsterPlacer` 的 `subtype` | 实体键字符串，例如 `minecraft:zombie`。其他物品继续使用 short |
| 刷怪笼和刷怪矿车的 `EntityId` | 当前生成的实体键 |
| `SpawnPotentials[].Type` | 每个候选的实体键，保留 Weight |
| `SpawnData` 和候选 `Properties` | 转换存在的实体 id 及其 Riding 链，保留其他字段 |

读取时检查实体键能否解析到当前 EntityList 绑定，刷怪蛋恢复本地编号，刷怪笼恢复游戏名称。旧事件声明的刷怪蛋沿用原有颜色和生成规则。仅注册 EntityType 不会自动添加刷怪蛋。刷怪笼的 setMobID 接受旧游戏名和完整资源名。转换在副本上执行，输入 NBT 和运行时的候选属性保持独立。

运行 `highwayEntityRoundTrip` 验证刷怪蛋换号、权重、嵌套骑乘、矿车、缺失类型和非法 subtype。联机数字映射在 5.6 处理。

## 第五阶段 5.6　实体类型联机同步

5.6 引入协议 2，5.9 引入协议 3，5.10 引入协议 4。此次升级不改变世界格式。登录摘要包含两个类型表的正式键。实体是否有游戏绑定、是否属于 EntityLiving、是否声明刷怪蛋及物品是否为 ItemMonsterPlacer 也参与比较。编号和 Java 类名不参与比较。

Packet1 在统计编号之后追加已绑定实体的服务端编号。客户端按双方一致的键顺序建立每条连接的双向映射，拒绝重复编号、0 和超过 32767 的编号。仅有注册表定义的类型没有游戏编号，不传输槽位。

| 数据 | 处理方式 |
| --- | --- |
| Packet24MobSpawn | 解码后转换 type，保留 entity_id 和原有元数据处理 |
| 刷怪蛋 | 在 Packet.readItemStack 的构造参数中换算 subtype，写回服务端时反向转换，保留本地物品栈 |
| Packet132TileEntityData | 核对方块实体注册表名称，保留 NBT 资源名和 actionType 操作码 |
| Packet23VehicleSpawn | 保留协议类别和已有的下落方块、箭矢转换。5.9 补充自定义非生物实体生成 |

`highwayNetworkRoundTrip` 在两个 JVM 中交换实体、方块和物品编号，验证生物创建、刷怪蛋双向传输、普通物品子类型、刷怪笼更新、错误编号和连接隔离。测试使用 R196 封包编解码与字节流，不启动完整多人游戏。

<a id="block-entity-provider"></a>
## 第五阶段 5.7　实体尺寸、追踪与方块实体工厂

通过 `EntityType.create(world)` 创建实体时，显式设置的 `.sized(width, height)` 会在构造完成后生效，并按当前位置重算碰撞箱。省略时保留子类构造器设置的尺寸。

对于通过 Highway 工厂绑定且 R196 已支持追踪的实体，`.clientTrackingRange(4).updateInterval(7)` 表示追踪半径 64 格、每 7 tick 更新一次。默认值为 5 个区块和 3 tick。服务端仍按视距限制半径，速度同步沿用 R196 规则。自定义非生物实体的生成见 5.9。

新方块要让游戏在放置时自动创建方块实体，声明时实现 `net.minecraft.world.level.block.EntityBlock`。先注册方块，再绑定类型。以下示例假设 Storage 有无参构造器。

```java
// CopperChest extends Block implements EntityBlock
var chest = Highway.registerBlock(
        Highway.blockKey(Identifier.parse("example:copper_chest")), CopperChest::new);
var storage = Highway.registerBlockEntityType(
        Highway.blockEntityTypeKey(Identifier.parse("example:copper_chest")),
        Storage.class, BlockEntityType.Builder.of(Storage::new, chest));
```

R196 在 Block 构造时检查提供者接口。仅给普通方块绑定类型可以用 `Highway.getBlockEntityType(block)` 查询，无法开启自动创建。覆盖 `breakBlock` 时应调用父类实现以清理方块实体。一个类型可绑定多个已注册方块，同一方块只能绑定一个类型。`getValidBlocks()` 返回只读集合。

实体和方块实体的 `getDescriptionId()` 分别生成 `entity.example.bolt` 和 `block.example.copper_chest` 这样的翻译键。实体缺少翻译时沿用游戏名称，自定义名称优先。方块实体可覆盖默认容器名称。

<a id="entity-diagnostics"></a>
## 第五阶段 5.8　冻结校验与类型诊断

新 Mod 在初始化期间调用 `Highway.registerEntityType` 或 `Highway.registerBlockEntityType`，传入资源名、实现类和 Builder。需要通过实例的 `getType()`、存档或 R196 工厂查找类型时，必须绑定实现类。单参数 `build(key)` 只声明注册表条目，报告中标为 `registryOnly: true`。方块实体还需要先注册有效方块，自动创建见 5.7。

启动冻结时，Highway 核对已绑定类型的实现类和 R196 名称双向映射，检查实体数字编号能否查回同一个类，以及有效方块能否查回同一个方块实体类型。校验不会调用 Mod 工厂。现代类型的 R196 名称须与资源名一致，内置和旧事件类型可保留原名。

遇到 `Inconsistent MITE name` 时，按异常中的资源名和类名排查直接修改 EntityList 或 TileEntity 映射的代码。冻结失败后注册表停止接受写入，修复后重启。诊断文件只在成功冻结并开启 `-Dfish.debug.dumpRegistries=true` 时生成，失败启动后目录里可能仍有上次的文件。报告中的 `runtimeId` 只适用于本次运行，跨启动引用请使用资源名。

## 第五阶段 5.9　自定义非生物实体生成

协议 3 要求两端一起升级，世界格式仍为 6。通过 Highway 绑定实现类且不继承 EntityLivingBase 的实体自动使用通用生成包。内置实体、旧事件注册的实体和生物保留原有路径。握手摘要区分通用生成包、原有生物和其他原有实体，防止两端对同一资源名选择不同的生成方式。

```java
var bolt = Highway.registerEntityType(Identifier.parse("example:bolt"), Bolt.class,
        EntityType.Builder.of(Bolt::new, MobCategory.MISC)
                .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(7));
```

Bolt 构造器接收 EntityType<Bolt> 和 World。服务端用 `bolt.create(world)` 创建实例，设置位置和速度后调用 `world.spawnEntityInWorld(entity)`。追踪器会发送 Packet23 类别 127，该类别借用 throwerEntityId 传输正整数类型编号。客户端通过登录时按资源名建立的连接映射取得本地类型，调用工厂并按原实例编号加入世界。Mod 无需分配包类别或固定类型编号。

5.9 的通用包只携带类型、实例编号、位置、朝向和初速度。坐标和角度使用 SpatialScaler，速度采用 float。5.10 增加了发射者和可选的附加数据。客户端渲染器仍由 Mod 提供。

`highwayNetworkRoundTrip` 在两个 JVM 中以不同顺序注册实体，验证追踪器生成包、连接换号、客户端工厂重建和拒绝错误生物类型。

<a id="entity-spawn-data"></a>
## 第五阶段 5.10　发射者与生成附加数据

**客户端和服务端须同时升级到协议 4，世界格式保持 6。** 仅 Highway 的 Packet23 类别 127 追加发射者实例编号、无符号短整型长度和最多 4096 字节的附加数据。原版和旧事件的生成包保持原格式。

继承 EntityThrowable、EntityArrow 或 EntityFireball 的 Highway 实体自动同步发射者。客户端在加入世界前按实例编号查找发射者，然后读取附加数据。若此时发射者尚未加载，不会自动重试。依赖发射者的代码需要处理空值。

自定义属性可实现 `net.minecraft.world.entity.SpawnData`。例如在 Bolt 中添加以下成员。

```java
private int charge;

@Override
public void writeSpawnData(java.nio.ByteBuffer buffer) {
    buffer.putInt(charge);
}

@Override
public void readSpawnData(java.nio.ByteBuffer buffer) {
    charge = buffer.getInt();
}
```

服务端在开始追踪时记录快照。使用相对写入方法，无需调用 flip。客户端按相同顺序读完只读缓冲区。超长、截断或未读完的数据会导致生成失败。握手核对两端是否实现接口，字段顺序和版本由 Mod 自行保持一致。附加数据不自动转换注册表数字编号，引用物品等注册项时应传资源名。后续属性变化需要另行同步。

<a id="entity-metadata"></a>
## 第五阶段 5.11　实体属性持续同步

使用 `net.minecraft.network.syncher` 下的类型声明可变属性。以下成员放在 Bolt 类内。父类和子类都能声明字段，子类覆写时要调用父类的定义方法。

```java
private static final EntityDataAccessor<Integer> POWER =
        SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.INT);

@Override
protected void defineSynchedData(SynchedEntityData.Builder builder) {
    super.defineSynchedData(builder);
    builder.define(POWER, 0);
}

public int getPower() {
    return getEntityData().get(POWER);
}

public void setPower(int power) {
    getEntityData().set(POWER, power);
}
```

在服务端调用 setPower。R196 的追踪器通过 DataWatcher 发送初始值和后续变化，重复设置同一个值不会产生新变化。需要在客户端加入世界前读取的数据仍用 SpawnData。持续同步不会自动写入存档。

- 在所属类的 static final 字段中调用 defineId。两端必须保持字段声明顺序、类型和旧索引布局一致。5.12 起握手会核对新接口的逻辑字段布局。
- Entity 构造期间先调用原有 entityInit，再调用 defineSynchedData。此时子类实例字段尚未初始化，使用 builder 设置默认值。构造完成后通过 getEntityData 读写。
- 支持 BYTE、BOOLEAN、SHORT、INT、FLOAT 和 STRING。BOOLEAN 使用一个字节，STRING 最长 64 个 UTF-16 代码单元。
- 逻辑编号与 DataWatcher 的物理槽位独立。新字段跳过 entityInit 已占用的槽位。不要在后续构造器里手动抢占槽位。R196 共 32 个槽位，FLOAT 不能使用 31，因为它会编码成结束标记。
- 漏掉默认值、重复定义、使用无关类的字段或槽位不足都会报错。网络格式与存档版本保持不变。

## 第五阶段 5.12　字段布局校验、物品栈与可选 UUID

在 Bolt 中声明以下字段，使用 `java.util.Optional` 和 `java.util.UUID`。

```java
private static final EntityDataAccessor<ItemStack> DISPLAY =
        SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.ITEM_STACK);
private static final EntityDataAccessor<Optional<UUID>> OWNER =
        SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.OPTIONAL_UUID);

@Override
protected void defineSynchedData(SynchedEntityData.Builder builder) {
    super.defineSynchedData(builder);
    builder.define(DISPLAY, null).define(OWNER, Optional.empty());
}
```

- `ITEM_STACK` 沿用 R196 的空栈表示，调用 `getEntityData().set(DISPLAY, null)` 清空。读写均复制物品栈。修改读取到的副本后须重新调用 set。物品编号通过已有连接映射转换。
- `OPTIONAL_UUID` 使用一个字符串槽位，空字符串代表 `Optional.empty()`。设置时传入 `Optional.of(uuid)`。该字段不负责查找实体。
- 冻结时，Highway 初始化通过新接口绑定的实体类，读取并封闭静态声明，无需构造实体。请在所属类中使用独立的 static final 字段声明每个 accessor，避免在静态初始化中追加游戏注册项。
- 登录摘要按实体资源名核对继承后的逻辑编号、静态字段名和序列化器名称。字段改名也需要两端同步更新。没有对应静态字段的 accessor 只能比较编号和类型。旧 entityInit 动态占用的物理槽位、初始值和 SpawnData 内部格式不参与比较。
- 沿用协议 4 和世界格式 6。声明同步字段的 Mod 需要两端都使用支持该布局校验的 Highway 版本。

## 第五阶段 5.13　方块状态和资源名同步

使用 `net.minecraft.world.level.block.state.BlockState` 表示 R196 的方块及 0 到 15 的元数据。以下示例在 Bolt 上同步携带的方块和外观资源名。

```java
private static final EntityDataAccessor<BlockState> CARRIED =
        SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.BLOCK_STATE);
private static final EntityDataAccessor<Identifier> SKIN =
        SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.IDENTIFIER);

@Override
protected void defineSynchedData(SynchedEntityData.Builder builder) {
    super.defineSynchedData(builder);
    builder.define(CARRIED, BlockState.AIR)
           .define(SKIN, Identifier.parse("example:skins/default"));
}

public void setCarried(Block block, int metadata) {
    getEntityData().set(CARRIED, BlockState.of(block, metadata));
}
```

- `BlockState.of` 接受已注册方块。用 `BlockState.AIR` 清空，空气的资源名为 `minecraft:air`。R196 没有空气实例，先用 `isAir()` 判断，再调用 `getBlock()`。可用 `identifier()` 和 `getMetadata()` 读取资源名和元数据。
- `BLOCK_STATE` 占一个 short 槽位。高 12 位保存本端方块编号，低 4 位保存元数据。客户端处理 Packet24 和 Packet40 时只对相应方块状态槽位换号，普通 SHORT 保持原值。
- `IDENTIFIER` 占一个字符串槽位，完整的 namespace:path 最长 64 个字符。只传资源名，无需对应注册表条目。它不检查客户端是否有该资源。
- 两种序列化器都参与布局校验。协议仍为 4，世界格式仍为 6。当前 BlockState 保留 R196 元数据语义，尚未提供高版本的属性系统。

## 第六阶段 6.0　属性映射与 BlockPos 基础

新增 `net.minecraft.world.level.block.state.properties` 下的 `Property`、`BooleanProperty`、`IntegerProperty` 和 `EnumProperty`，以及 `StateDefinition`。属性按 builder 添加顺序、再按各自的可能值顺序生成组合，组合索引映射到 R196 metadata。状态数超过 16、属性重名或值不属于定义时拒绝构造或变更。`BlockState` 增加 `getValue`、`setValue` 和 `cycle`，setter 返回新状态。`BlockBehaviour.Properties.stateProperties(...)` 在构造配置应用时建立定义；方块通过 `BlockStateAccess.defaultBlockState()` 取得默认状态，并用 `registerDefaultState(...)` 指定另一种默认组合。

```java
var powered = BooleanProperty.create("powered");
var age = IntegerProperty.create("age", 0, 3);
var definition = StateDefinition.builder(block).add(powered, age).create();
BlockState state = definition.state(0).setValue(powered, true).setValue(age, 2);
```

加入 `net.minecraft.core.BlockPos`，提供坐标读取、`offset`、`above`、`below`、基于 R196 `EnumDirection` 的 `relative`，以及 26/12/26 位 `asLong` / `of` 打包。`WorldBlockStateAccess` 为 `World` 提供 `getBlockState(BlockPos)` 和 `setBlock(BlockPos, BlockState, flags)`，在边界处将状态映射回现有方块 ID 与 metadata 存储。

当前模组方块从 `BlockBehaviour.Properties.stateProperties(...)` 声明属性。原版方块和未声明属性的旧方块仍保留既有 metadata 行为。世界读写通过 `WorldBlockStateAccess` 适配到 R196 区块存储，存档和网络格式继续使用 metadata，协议和世界版本不变。

## 第七阶段 7.0　效果注册表扩展

扩展 `Registries` 和 `BuiltInRegistries`，新增 `POTION`、`ENCHANTMENT` 两张表。已有的 `ENTITY_TYPE` 和 `BLOCK_ENTITY_TYPE` 保持阶段五实现，并与这两张表共同冻结、写入世界注册表快照和运行时诊断。原版及 MITE 内置 Potion、Enchantment 按 R196 数组中的规范槽位绑定，稳定键按显式字段名映射；旧附魔注册事件在 bootstrap 前写入的对象也会被收录。

新内容使用 `Highway.registerPotion(Identifier, IntFunction)` 和 `Highway.registerEnchantment(Identifier, IntFunction)`。Highway 选定空闲 MITE 槽位后才调用工厂。Potion 从 24 起递增分配，Enchantment 从数组尾部递减分配。工厂必须用给定槽位构造并占有对应数组项，否则启动失败。现有对象重载和直接 `Registry.register` 也保留，但对象必须已由 MITE 构造器放入其数值数组。

Potion ID 仍受 256 个槽位和 R196 药水物品编码约束，Enchantment ID 仍受 R196 附魔数组及短整型 NBT 编码约束。本阶段不改写药水伤害值或附魔 NBT 的数值格式。世界版本升到 7，注册表快照新增 Potion 和 Enchantment 两表；联机协议升到 5，并将两表的键与实际槽位写入摘要。双方编号不同会拒绝联机，避免按错误附魔或药水效果解释原有数值包。

## 第七阶段 7.1　旧注册入口统一适配

旧 `BlockRegistryEvent`、`ItemRegistryEvent`、`EntityRegisterEvent`、`TileEntityRegisterEvent` 和 `EnchantmentRegistryEvent` 保留二进制签名并标记弃用。事件写入最终进入 Highway 注册表校验与冻结流程。旧 namespace 参数和 `setNamespace` 不再影响身份；getter 对已注册对象从正式键返回 namespace，未绑定对象沿用 `Minecraft` 默认值。`IEntity.setNamespace` 同样是无操作。

旧实体事件传入的数字 ID 被忽略，运行时槽位由内部分配器选择；旧 ItemBlock 重载的 `itemId` 被忽略，物品形式仍绑定在所属方块的规范槽位。Block、Item、Potion、Enchantment 的模组侧旧数字构造器保留原描述符；Loader 能识别调用类所属模组时，Mixin 在写入 MITE 数组前改成空闲内部槽位。原版和 MITE 自有类的固定槽位构造保持不变。生成且无法识别来源的类需要显式映射，不能依赖旧数字自动变成现代键。`IdUtil`、`IdAllocator`、附魔注册事件、namespace 接口和旧内容注册事件均标记弃用。

兼容事件只有在取得稳定路径时才创建现代键。Item/Block 的纯贴图路径不作为注册键猜测，只有旧分配器已记录的命名映射或显式 `fish-highway/legacy-*.json` 映射可导入；没有稳定名称的注册会报错并要求映射。旧实体名的 path 可以转换，namespace 从配置映射或所属模组身份获得。纹理、翻译名、CreativeTab、刷怪蛋颜色等仍然按原义生效。

## 第八阶段 8.0　方块与物品形式独立分配

Highway 优先选择同号空槽。配对槽耗尽时，分配器回收此前因物品槽占用而跳过的空方块槽，物品形式单独从 4096 起分配。无物品形式的方块只预留方块槽。方块和物品数组的初始容量分别为 4096 和 32000。

用 `Highway.getBlockItem(block)` 查询物品形式，用 `ItemBlock.getBlock()` 反查。旧模组直接使用 `Item.itemsList[block.blockID]` 可能取到无关物品。注册表摘要包含所属方块键，联机两端分别映射方块和物品。使用独立槽位的服务器需要更新客户端，旧客户端仍会检查同号。

## 第八阶段 8.1–8.4　注册期间扩容和本地存档

Highway 批次在调用工厂前扩容。方块表、照明、火焰、挖掘统计和物品相关统计按索引类型同步增长。普通物品仍从 4096 起分配。扩展方块槽从 4096 起分配，其物品形式独立分配。物品槽使用 int，实际可用数量受堆、资源和其他游戏路径限制。旧数字构造器仍沿用原有范围。模组不能跨注册批次缓存旧数组引用。

物品栈从资源名直接解析为 int。区块节第一次写入大于 4095 的编号时转为 4096 项 int 数组，磁盘继续保存节内资源名调色板。使用 `getExtBlockID` 访问升级后的节，旧 LSB/MSB 数组不再表示完整内容。超过原容量的新统计从独立编号区间分配，按统计类别和资源名还原。

旧加载器不保证能打开扩容后的世界，试用前保留存档副本。

## 第八阶段 8.5　联机同步（已更新至协议 7）

**服务端和客户端需要一起升级。** 登录签名以 `fish-highway/7/` 开头。双方沿用相同的资源名及结构摘要。服务端传自己的编号，客户端在每条 TCP 连接上分别建立方块、物品、统计和实体映射。物品映射按注册项存储，收到的编号不会用来决定数组大小。内存连接继续使用本地编号。

| 路径 | 协议 7 的编码 |
| --- | --- |
| 登录表 | 方块槽和物品槽均为 32 位。物品形式按所属方块键校验。 |
| 物品栈、玩家手持、箭矢物品 | 物品字段使用 32 位。空栈为 -1，物品子类型和损耗编码沿用原格式。 |
| 131 号地图包 | 物品槽使用 32 位，地图存档编号仍为 short，数据长度仍为无符号 16 位。使用实际物品栈的地图类型。握手摘要包含地图类型标记，旧版协议 6 构建也需同步更新。 |
| 51、56 号区块包 | 原压缩数据后每个区块追加 16 位升级节掩码。每个升级节按 Y 升序发送调色板项数、32 位方块编号、按项数推导长度的局部索引。单值节省略索引。元数据和光照仍取自原包。 |
| 增量更新 | 53、54 号包使用 32 位方块编号。52 号包每条 7 字节，依次为坐标、方块和元数据。97 号包发送 5 或 8 字节记录，并可读取旧的 6 字节记录。 |
| 实体 | 同步方块状态使用 int，低 4 位为元数据。箭矢嵌入的方块用 32 位，元数据独立传输。 |
| 破坏特效 | 2001 的低 23 位为方块，位 23–26 为元数据，位 27–31 为标志。替换特效在 int 中保存两个方块的低 16 位，在 short 中保存两组高 7 位，另用一个字节保存两份元数据。 |

**兼容边界**　旧模组若自行读写 Packet 字节、缓存注册数组、读取区块底层窄数组或按旧布局打包特效，需要适配。131 号包保留旧构造器和 short 字段。超过 32767 的物品在旧字段中显示为 `Short.MIN_VALUE`，读取完整编号使用 `((MapItemSlot) packet).highway$mapItem()`。

## 第八阶段 8.6　定向验证

`HighwayNetworkProbe` 在独立服务端和客户端进程间交换包流，覆盖 70000 → 70001 方块映射、超过 32767 的物品双向换号、高编号地图物品、方块状态和破坏特效。区块测试使用模拟的世界服务，经过 51 和 56 号包的实际压缩、解压和 `Chunk.fillChunk`，检查方块、光照、元数据和复用区块时的旧数据清理。`HighwayEntityProbe` 覆盖箭矢包的 65535 和 70000 编号。上述探针没有运行完整游戏中的区块流送，也没有验证十万种物品的内存和贴图开销。

## 第八阶段 8.7–8.9　高编号与地形生成

协议 7 解除 65535 的限制。下落方块仍需要把编号和 8 位元数据放在一个正 int 内，破坏特效还需要 5 个标志位，因此全局运行时编号范围为 1–8388607，0 为空气。此数为编码上限，实际数量仍受内存和资源限制。测试通过预留空槽验证跨边界换号，没有构造七万种方块。

新模组可在注册表冻结前调用 `Highway.registerTerrainPass`。以下示例仅演示如何替换一个方块，`ore` 为已经注册的方块。

```java
Highway.registerTerrainPass(Identifier.parse("example:ore_patch"), (world, terrain) -> {
    if (world.isOverworld() && terrain.get(8, 32, 8).getBlock() == Block.stone) {
        terrain.set(8, 32, 8, BlockState.of(ore, 0));
    }
});
```

回调按资源名排序，在 R196 的 `Chunk(World, byte[], int, int)` 构造完成时运行，先于提供器的光照计算。读档和网络接收不会触发。横向坐标为区块内的 0–15，Y 为 0–255。回调直接操作区块节，不触发邻居更新，不创建方块实体，避免访问相邻区块。旧模组直接写 byte 数组仍会丢失高位，应迁移到此入口。R196 的 `WorldGenMinable` 已通过 `World.setBlock` 传递整数编号。

地图选色的计数空间按像素采样范围分配，频率相同时保留较小的编号。旧式数字构造器和旧配置沿用原有取值范围。方块与物品的预留检查分别查询自己的表。

## 第九阶段 9.0a–b　状态定义、运行时编号和区块读写

[方块状态、区块内存与存档兼容](stage-9.md) 规划了 9.0–9.5。首项是让同一种方块拥有超过 16 种状态，并在只改扩展属性时正确保存和同步。第九阶段的世界版本为 8，区块节格式为 2，联机协议为 8。

9.0a 已实现按步长计算组合索引、惰性整数区间和按资源名排序的运行时状态区间。普通属性通过 `stateProperties` 声明，仍最多 16 种组合。探针可用 `StateDefinition.Builder.addExtended` 验证扩展属性。完整索引使用 `getStateIndex()`，`getMetadata()` 只返回兼容部分。运行时状态号 0 表示空气，其他编号只在冻结后有效。

9.0b 已接入 World、Chunk 和 TerrainPass。每节首次写非默认扩展值时分配 4096 个 int，0 代表默认值。只改扩展值时标脏并沿用 World 的通知逻辑。同种方块只改 metadata 保留扩展值，替换方块时清除。探针在冻结前验证高编号方块的地形读写、改色、重复写入和替换，没有运行完整世界或渲染测试。

## 第九阶段 9.0c　完整状态调色板

**使用新测试世界。** 世界版本 8 拒绝版本 7，未提供原地转换。保留原档和对应的旧模组环境。区块节格式 2 按完整状态去重，空气只写 `Name`，未声明属性的方块写 `Name` 和字节 `Meta`，有属性的方块写 `Name` 和字符串字典 `Properties`。磁盘不再保存独立的 `Data` 数组。读档时先检查调色板、索引、光照和校验和，再以属性名和值还原当前定义下的状态。未知属性或值会拒绝加载。

`highwayExtendedSection` 在冻结前用 Anvil 写入并重读同一高编号方块的颜色 0 和 23，覆盖非零默认色、重复状态和属性篡改。普通方块换号和版本检查分别由区块与世界探针验证。此处只覆盖区块节，物品保留扩展属性见 9.4。

## 第九阶段 9.0d　完整状态联机同步

协议 8 要求客户端和服务端一起更新。已解除扩展方块的冻结限制。注册时用 `stateProperties` 声明兼容属性，用 `extendedStateProperties` 声明扩展属性。在冻结前设置默认状态。以下示例中 `properties` 为待传入方块构造器的 `BlockBehaviour.Properties`。

```java
var facing = IntegerProperty.create("facing", 0, 3);
var lit = BooleanProperty.create("lit");
var color = IntegerProperty.create("color", 0, 31);
properties.stateProperties(facing, lit).extendedStateProperties(color);
```

握手摘要包含属性分组、声明顺序、名称、值类型、取值顺序或整数范围以及默认状态。两端按资源名排序得到相同的运行时状态号。状态号只在当前布局下有效，不写入磁盘。普通方块 ID 和物品 ID 继续使用连接映射。

| 路径 | 协议 8 行为 |
| --- | --- |
| 51、56 | 高编号节或分配了扩展表的节追加完整状态调色板。填充前校验与主数据中 metadata 的一致性 |
| 53 | 写入完整状态号和兼容 metadata，读取时恢复客户端本地方块和完整状态 |
| 52、97 | 每格 2 字节局部位置和 4 字节状态号，整批解码后再逐格应用 |
| 实体同步 | `EntityDataSerializers.BLOCK_STATE` 使用一个 int 状态号，无需再次换号 |

**搬运限制。** 扩展属性存在多个取值时，R196 活塞、BlockFalling 下落和末影人自然拾取会跳过这类方块。破坏特效仍使用兼容 metadata。物品栈从 9.4 起可显式保留扩展属性。旧模组直接操作原始数组或自行搬运方块时也可能丢失扩展值。

`highwayNetworkRoundTrip` 用不同进程验证 70000 和 70001 两个本地槽位之间的完整状态同步。覆盖 51、56、53 号包流、实体状态、52 和 97 共用的记录编码，以及颜色取值范围不一致和协议 7 的拒绝。Mixin 探针检查两端注入。尚未运行完整游戏中的客户端更新、搬运和渲染流程。

## 第九阶段 9.1　区块节内存调色板

普通节保持原有存储。升级节的方块 ID 和扩展值分别使用 `SectionIntStorage`，兼容 metadata 继续使用 R196 的 4 位数组。这样旧接口单独改 metadata 时无需重新编码扩展值。只写入非默认扩展值时也可保留原有窄方块数组。世界版本 8、区块节格式 2 和协议 8 均保持不变。

每份存储在单一值时省略索引。新增值先复用引用计数为零的位置，确实需要扩容时将容量翻倍，重建 `SimpleBitStorage`。为限制写入时线性查找的成本，暂定每份调色板最多 256 项。出现第 257 个同时存在的值时转为直接数组，后续逐格修改不自动降级。重载时重新构建。Anvil 写盘取独立快照，网络采集直接取状态。

| 单份存储 | 数组有效载荷 |
| --- | ---: |
| 未分配 | 0 B |
| 单值 | 6 B |
| 容量 2 | 524 B |
| 容量 4 | 1,048 B |
| 容量 256 | 5,632 B |
| 直接数组 | 16,384 B |

`highwayExtendedSection` 的样本包含空气和一种高编号方块，扩展值包含默认值和两种非默认颜色。两份数组原共占 32,768 B，现为 1,572 B，保存重载前后相同。该数字只计新增数组的元素，不含对象头、引用、原版数组及序列化临时分配。注册堆增量与服务端每刻耗时见 9.5。

## 第九阶段 9.2　缺失模组只读预览

正常加载和保存仍会拒绝缺失注册项。诊断按注册表、命名空间列出缺失资源名。快照记录世界保存时的全部注册键，清单中的方块不一定实际放置过。

关闭世界并复制存档目录。启动客户端时添加以下 JVM 参数，将第一行换成副本的路径。只给第一行会生成世界注册表清单。第二行可选，依次指定维度、区块 X 和区块 Z。

```text
-Dfish.highway.preview=/path/to/world-copy
-Dfish.highway.previewChunk=0,2,3
```

注册表冻结后，日志会给出游戏工作目录下 `debug/highway-preview-*.html` 的路径。打开本地报告，选择高度并点击橙色占位格查看坐标、原始方块资源名、属性或 Meta 和关联方块实体类型。示例区块覆盖主世界 X 32–47、Z 48–63。负坐标用向下取整除以 16 换算。预览参数只触发报告，不改变游戏正常启动流程。专用服务器的正常启动仍会加载其配置的世界。

预览使用版本 8 的主文件 `level.dat`，直接以只读模式访问指定维度的区域文件，校验快照、区块位置、区块节掩码、光照、索引和调色板校验和。没有主文件或指定区块未生成时会报告错误，不回退备份或生成区块。报告只展示缺失方块或方块实体的位置，不生成游戏内替代方块。不会加载玩家背包、实体和计划刻，也不验证这些内容或方块实体内部数据是否能恢复。

模组可在冻结后调用 `WorldPreview.open(path)`，用 `missing()` 获取分组清单，或用 `chunk(dimension, chunkX, chunkZ)` 查询占位格。每个占位格的 `tile()` 返回关联 NBT 副本或 null。报告不导出 NBT 正文。重新装回原模组后，再次预览同一副本并正常加载检查。预览没有改写原始记录，缺失项清单为空也不代表整个存档已通过校验。

## 第九阶段 9.3　资源名与属性迁移

这是给模组和维护工具调用的离线 Java API。关闭源世界，在目标模组完成注册并冻结后调用。只支持 Highway 世界版本 8 和区块节格式 2。迁移不会向全局注册表安装别名，也不会在正常加载时自动执行。

```java
import java.nio.file.Path;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MigrationPlan;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldMigration;

// 在抛出或处理 IOException 的方法中运行
var plan = new MigrationPlan("example:lamp_v2")
        .rename(BuiltInRegistries.BLOCK, "example:lamp", "example:lantern")
        .rename(BuiltInRegistries.ITEM, "example:lamp", "example:lantern")
        .property("example:lamp", "color", "hue")
        .value("example:lamp", "color", "0", "23")
        .added("example:lamp", "lit", "true");
var source = Path.of("saves/old-world");
var preview = WorldMigration.inspect(source, plan);
var result = WorldMigration.copy(source, Path.of("saves/new-world"), plan);
```

- 版本标识用完整资源名。方块、物品、实体类型和方块实体类型分别声明。方块没有物品形式时省略对应物品规则。属性规则使用旧方块名和值所在的旧属性名，新增属性使用目标属性名。只接受一步映射，拒绝循环、链式改名、重复目标、未知目标和会合并不同调色板项的转换。
- `inspect` 只读试跑，`copy` 自带试跑。报告返回版本、区块数及变更记录数。计数按调色板项或引用字段计算，不按方块格数计算。目标必须是源目录外尚不存在的目录。写入临时目录后重读比较 NBT，确认通过再发布。失败时查看异常中的文件名、坐标或临时目录。新副本不继承会话锁和旧版 `level.dat_old`。迁移历史写入副本的 `fish-highway-migrations.txt`，同一版本不能重复应用。
- 处理世界快照、区块调色板、计划刻、村庄农田、实体与方块实体类型、常见物品栈以及玩家 NBT 内的采掘、制作、使用和损坏统计。原始区块节校验通过后才转换属性并更新校验和。新旧注册顺序可以不同。
- 若带 `nanotime` 校验的玩家主背包或盔甲需要物品改名，当前版本会拒绝迁移。不能验证的容器校验布局也会中止。不会推断旧数字 metadata 对应的属性，不处理模组私有 NBT、外部客户端统计或药水和附魔改名。未识别的普通文件按原样复制。应保留原档，并在新副本中检查实际游戏行为。

## 第九阶段 9.4　物品携带属性和兼容性诊断

注册方块并创建物品形式后，在冻结前调用一次 `Highway.preserveOnItem`。属性必须是定义时使用的扩展属性实例。双端应声明相同的保留集合，握手会校验该集合。未声明的方块沿用原来的行为。

```java
// lamp 已注册，COLOR 是传给 extendedStateProperties 的同一个属性
Highway.preserveOnItem(lamp, COLOR);
```

| 游戏路径 | 支持范围 |
| --- | --- |
| 默认掉落 | 创建带世界坐标的 BlockBreakInfo 时捕获原状态。通过 createEntityItem 掉落该方块自身的 ItemBlock 时，在物品副本上写入选中属性，其他掉落物不受影响 |
| 中键拾取 | 按物品、适用的子类型和 NBT 匹配快捷栏。创造模式找不到匹配物品时优先使用空位，满栏时替换当前格。生存模式只选择已有匹配项 |
| 手持放置 | R196 先计算放置 metadata。再从物品标签恢复选中的扩展属性。其他扩展属性取默认值。标签缺失时使用默认值，标签存在但方块名、属性或取值不符时拒绝放置 |
| 资源迁移 | 9.3 的物品栈迁移同步转换 `tag.FishHighwayState.Name` 和 `Properties`。只把目标方块声明随物品保留的新增属性写入物品。原始物品本身的改名仍需单独声明 |
| 外观 | 模组可在 `getBlockTexture` 内调用 `Highway.getBlockState(view, x, y, z)` 选择图标。World 和 ChunkCache 支持完整属性，缓存外返回空气，其他 IBlockAccess 实现只提供兼容 metadata 和默认扩展值 |
| 活塞、下落、末影人 | 继续执行 9.0d 的搬运限制。方块实体 NBT 不会自动复制到物品。自定义掉落、放置或搬运若绕过上述入口，需要由模组接入 |

自定义掉落可用 `BlockItemState.capture(stack, state)` 取得携带属性的栈，注意使用返回值。自定义放置可用 `BlockItemState.restore(block, stack, metadata)` 解析，在写入世界前处理无效标签抛出的 `IllegalArgumentException`。旧模组直接写数组、缓存已替换数组引用或自定义数字打包仍可能丢失数据。

```java
var info = BlockDiagnostics.describe(Identifier.parse("example:lamp"));
var defaultMeta = info.defaultState().getMetadata();
var properties = info.attributes();
var layout = BlockDiagnostics.section(chunk.getBlockStorageArray()[y >> 4]);
```

`describe` 返回物品形式、状态数量、默认状态、每个属性的可选值数量、默认值、兼容 metadata 标记、物品保留标记及搬运限制。未声明属性的旧方块按 16 种原始 metadata 报告，默认值为 0。`section` 只检查传入节，显示原生 8/12 位、单值、调色板容量或直接数组，以及 9.1 的额外数组有效载荷。

探针验证了物品 NBT、跨进程同步、越界值拒绝、物品属性迁移和区块诊断。Mixin 检查覆盖双端注入。游戏方法的实机验收见 9.5。

## 第九阶段 9.5　实机与容量基线

[实测与复现](stage-9.md#95-实测与复现) 记录了独立客户端、服务端及批量注册结果。容量验证最高一档实注册 10,000 种方块、对应的 10,000 种方块物品及 50,000 种独立物品。编号可动态扩容，仍有以下边界。

- 方块槽 0 留给空气，最大编号 8,388,607。物品数组长度上限为 `Integer.MAX_VALUE - 8`。原版和其他模组已占用的槽位也计入容量。
- 所有方块非空气状态组合累计不超过 `Integer.MAX_VALUE`，每种方块兼容 metadata 组合不超过 16。实际资源量还受堆、贴图和模组自身限制。
- 声明状态属性后，基础 Block 的 `isValidMetadata` 按兼容属性组合数校验，避免选取有效朝向时误报。子类自行重写该方法时需保持一致。未声明属性的旧方块保持原校验。

批量注册用同一个 batch 提交，待注册完成再取对象。下例的 Lamp 使用 9.0d 的属性定义，Ingot 使用普通物品构造器。

```java
var batch = Highway.batch();
var lamp = batch.block(Identifier.parse("example:lamp"), Lamp::new);
var ingot = batch.item(Identifier.parse("example:ingot"), Ingot::new);
batch.register();
Highway.preserveOnItem(lamp.get(), Lamp.COLOR);
```

## 第十阶段　注册项引用与标签

**阶段 10 使用协议 9，双端需要同时升级。** 该阶段沿用世界格式 8 和区块节格式 2。六张表在启动时加载 `data/<namespace>/tags/<registry>/<path>.json`，标签成员和顺序参与握手。客户端和服务端分别加载，修改后需要重启。

物品用 `Highway.is(stack, tag)`，方块用 `state.is(tag)`。首批内置 `mite:ingots/copper` 和 `mite:ores/copper`。跨模组追加、诊断与测试见[第十阶段说明](stage-10.md)。

## 早期设计记录

下文和独立样例使用早期占位名 ResourceId。正式实现使用 `net.minecraft.resources.Identifier`，由 `fish-highway` 提供。旧存档迁移已排除在计划外。实际注册表与字段绑定以上文和代码为准，下面的旧接口桥接、存储和模块拆分仍是早期提案。

基于 FishLoader `cf7d335`、本地 `build/generated/1.6.4-MITE-aw.jar` 的字节码和现有探针。本文是设计提案，样例可以独立运行，游戏尚未接入。

## 推荐边界

新模组只声明一次 `ResourceId("demo", "copper_ore")`。方块和方块物品可以同名，完整身份分别是 `(BLOCK, demo:copper_ore)` 和 `(ITEM, demo:copper_ore)`。这与 [NeoForge 注册表说明](https://docs.neoforged.net/docs/concepts/registries/) 和 [Fabric 的 ResourceKey 示例](https://docs.fabricmc.net/develop/items/first-item) 一致。MITE 保留 metadata，例如不同朝向共用一个方块键。

| 位置 | 负责的事 |
| --- | --- |
| 必选的 `fish-mite` | 不可变 ResourceId、分类型注册表、对象反查、槽位预留、游戏构造和存档适配。提供只读查询给其他 builtin。 |
| 可选的 `fish-legacy` | 旧接口、旧事件、namespace 兼容值、旧编号导入和别名。只能通过明确的绑定接口提交旧对象。 |
| 必选的 `fish-handshake` | 在 Knot 侧读取冻结后的公共注册表摘要，登录时校验。 |
| `fish-resource` | 资源包与文件查找。贴图路径、翻译键和注册键可独立变更。 |

新 API 不需要 `setNamespace`。ResourceId 的 namespace 仍然必需，作为键的一部分。建议显式要求非空小写 namespace 和 path，分别允许 `[a-z0-9_.-]+`、`[a-z0-9_./-]+`，拒绝空路径段及 `.`、`..` 段。不要直接拿 MITE 的 `ResourceLocation` 充当注册键，它的构造器可能触发资源验证。仅在加载文件时转换。

## 顶层兼容层怎么写

保留 `INamespaced`、`IBlock`、`IItem`、`IItemStack`、`IEntity` 的旧类名、方法描述符和原有 Mixin 接口。旧二进制仍能强转并调用。移除 Block 和 Item 每个实例上的 `WriteLockField<String>`，只在 fish-legacy 中为真正调用过 setter 的对象记录一次写入。按对象身份查询，避免相等对象、旧编号别名或不同注册表串值。

[可执行样例](NamespaceBridgeDemo.java) 用两张模拟表演示注册键与兼容值的关系。在仓库根目录运行 `java docs/registry/NamespaceBridgeDemo.java`。接入时将示例的 `keys::get` 换成各自注册表的只读反查，未绑定返回 null。查询不得触发游戏类初始化、注册或回调。按注册表生命周期创建和释放兼容表，不缓存 ItemStack 或实体实例。

| 对象状态 | getNamespace() | hasNamespaceSet() | setNamespace(s) |
| --- | --- | --- | --- |
| 未绑定的旧对象、尚未显式写入的原版对象 | `"Minecraft"` | false | 记录原始 s 并锁定 |
| 旧接口已显式写入，之后也可能绑定正式键 | 原始 s，保留大小写 | true | 即使同值也抛 IllegalStateException |
| 新 API 完成绑定的非原版对象 | 键中的 namespace | true | 抛 IllegalStateException |

第三行是新增策略。保留 `minecraft` 给原版。旧注册事件应先执行原有 setter，完成后才绑定正式键，避免提前锁定自己。新模组需要向旧事件暴露对象时只做读取，不再调用旧 setter。旧 setter 既不重命名已注册条目，也不能单独创建注册键。

建议让 [BlockMixin](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/mixin/util/BlockMixin.java) 和同目录 ItemMixin 各自委托给一个 bridge。下面是方块侧的示意代码。

```java
@Override public String getNamespace() {
    return LegacyBridge.BLOCKS.get((Block) (Object) this);
}
@Override public void setNamespace(String value) {
    LegacyBridge.BLOCKS.set((Block) (Object) this, value);
}
@Override public boolean hasNamespaceSet() {
    return LegacyBridge.BLOCKS.hasNamespaceSet((Block) (Object) this);
}
```

- `ItemRegistryEvent.ensureNamespace` 依赖锁状态。不能用“已注册”替代“旧 setter 已调用”。现有 [RegistrationSmoke.checkApi](../../tests/probes/java/smoke/RegistrationSmoke.java) 给石头和木棍写入 `probe`，还分别指定了贴图和翻译键。让旧调用读到 `probe`，原版注册键保持不变。
- `ItemStackMixin` 保留原有委托。空槽、越界返回 `"Minecraft"`，ItemBlock 栈查对应 Block，其余查 Item。不要给每个栈分配字段。保留旧接口未实现方法的原行为。
- 实体按类型查询。保留 `EntityUtil` 初始化前报错、重复初始化报错、同类重复注册检查、实例 setter 抛 UnsupportedOperationException 和 hasNamespaceSet 恒真的行为。后续接入实体注册表时，旧显式值优先，再查类型键，最后回退原版。实体存档中的旧名称另建别名。
- `register(namespace, item)` 没有 path，其他重载的 resourceLocation 会写贴图，可能重复或换皮。优先使用模组显式提供的旧名映射，其次用经旧环境验证的 allocator 名称映射。无证据时只保留旧数值绑定并标记未解析，禁止自动迁移。不要从翻译、贴图、类名或加载顺序猜 path。

## 注册顺序和编号

建议对外提供延迟注册，下面的 API 名称均为示意。工厂使用适配过的构造入口，模组不接触槽位。

```java
var ore = blocks.register(ResourceId.of("demo", "copper_ore"), CopperOre::new);
items.registerBlockItem(ore, ItemBlock::new);
```

1. 以显式、版本化的表绑定原版和 MITE 自有内容，保留原有数值与别名。启动探针先记录两端 `Block/Item.<clinit>`、`MAIN`、`CraftingManager.<init>` 的实际先后。声明阶段只收集键和工厂，禁止提前访问未完成的静态字段。
2. 旧模组可能在静态初始化时已写数组。构造器写槽前检查冲突，记录对象和最终槽位，不能等事件结束才检查。Item 原逻辑打印 CONFLICT 后仍会覆盖。旧事件按 [现有顺序](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/mixin/registry/ItemBlockRecipeRegistryMixin.java) 先 Item 再 Block。将共同的注册时机交给必选模块，legacy 通过回调参加，避免两个 Redirect 争用同一调用点。
3. 收集旧固定槽位后，按键排序给新条目预留空槽。先预留方块及其物品的共同槽位，再分配普通物品。构造后核对实际字段、数组对象身份和声明键。配方解析前冻结表；旧事件中提前取新句柄应明确报错。失败时终止该次启动，不能发布部分表。
4. 新 API 使用 `key → entry`、按对象身份的 `entry → key` 和 `slot → entry`。旧事件明确写入的额外数组别名单列。游戏热路径继续读 int 和数组。世界加载时转换存档值，不能为不同世界重排同一 JVM 的静态表。

| 本地字节码或源码 | 对实现的约束 |
| --- | --- |
| `Item.<init>` 写 `itemID = arg + 256`，`itemsList.length == 32000` | 普通物品工厂收到的构造参数为最终槽位减 256。先验证最终值和占用。 |
| `ItemBlock(Block)` 传 `blockID - 256` 给父类 | 最终 itemID 与 blockID 相同。原版普通物品也占用部分低槽，不能只检查 blocksList。 |
| `ExtendedBlockStorage` 低字节加高半字节，`BlockMixin` 将部分数组扩到 32000 | 现有区块只能表达 0–4095，0 为空气。4096 必须在构造前拒绝。不能按数组长度推断存储容量。 |
| `IdAllocator.getItemId` 和配置文件均为内部分配值加 256，`!ranges.cfg` 记录区间 | 若配置值为 4096，旧模组直接传入 Item 构造器会得到 4352，先减 256 会得到 4096。须比对旧运行时实例，不能统一加减。 |
| `IdUtil.getNextBlockID` 从 4095 递减，`getNextItemID` 从 4000 递增 | 与 IdAllocator 独立，顺序号不含身份。旧模组组合及加载顺序丢失后，单凭数字无法可靠恢复。 |

## 旧世界与联机

**第一版先保证安全打开相同映射的世界。** 用旧整合包和原配置导出实际对象清单，包含类型、稳定键、最终槽位、别名、来源、未解析项和版本。对照原存档备份验证后，在世界内原子保存独立快照。没有快照的旧世界需明确导入，不能拿本次启动表假定为历史表。映射不一致、未知键或冲突时，在写入前拒绝打开并列出差异。不要自动将缺失内容变成空气。未解析旧对象仅可在严格锁定原环境的兼容模式使用。

**第二版再允许换号。** 给每个世界固定磁盘编号，新增条目追加，删除的槽位保留。读写两边都通过稳定键转换。举例：旧世界 3001 对应 `demo:copper_ore`，本次运行槽位 3020。读入转成 3020，保存转回 3001。若直接写 3020 并更新全局表，未加载的区块会被错误解释。

- MITE Anvil 的 `BlockData` 是低 8 位，`Add` 是可选高 4 位，`Data` 是 metadata，**`Blocks` 是整型校验值**。在 `readChunkFromNBT` 原数据校验成功后、`removeInvalidBlocks()` 之前转换。后者会清零找不到的方块。写出在副本上转换，用最终磁盘字节计算校验，不修改活区块。校验失败必须阻止迁移，早期 FixAntiCheat 仅记录告警，3.1 已改为对方块校验失败抛出异常。
- `ItemStack` 的 `id` 是 short，可增写独立的字符串键，保留旧字段和原有伤害、子类型、NBT。须在任何依赖编号的读取前解析。磁盘转换必须携带世界上下文，不要给网络栈或物品复制套用磁盘表。另查 TileTicks、玩家和容器、掉落物、实体携带方块、模组私有 NBT。未覆盖的字段会阻塞换号功能。
- `LoginPayload` 已有 signatures 列表。可加版本和按类型、键、实际槽位、别名排序后的公共表摘要。当前 `LoginModCheck` 对缺原签名的连接直接放行，新模式需单独检查。Knot 侧生成摘要，parent 侧只处理值。需要双向确认，客户端也要能拒绝不支持新协议的服务器。首次实现要求表一致，进入世界前断开不匹配连接。仅比较模组版本不能发现配置差异。
- 追踪 Packet51/56 整块、53 单块、97 多块、52 备用路径、BlockFX、Packet 物品栈。当前 `MITEConstant.usePacket97MultiBlockChange()` 返回 true，97 有 5/6 字节两种记录。摘要一致时继续传整数。若要超过 4095，另做分节调色板、内存读写、网络编码、FX 位布局及 ItemBlock 槽位解耦，单换注册键不能扩容。

## 如何移除 fish-id-extend

这一项已在 [3.8](#id-extend-retirement) 完成。运行时编号和旧接口的迁移过程见 [3.7](#runtime-slots)。


## 第十一阶段 · JSON 编解码

注册前可声明 `Identifier.CODEC`、`ResourceKey.codec(key)`、`TagKey.codec(key)` 和带井号的 `TagKey.hashedCodec(key)`。持有具体表时，`registry.byNameCodec()` 与 `registry.holderByNameCodec()` 可配合 `JsonOps.INSTANCE` 直接使用。

仅持有表键时，使用 `RegistryFixedCodec.create(key)` 或 `RegistryCodecs.homogeneousList(key)`。在注册表冻结、标签绑定完成后传入上下文。

```java
var ops = RegistryOps.json(BuiltInRegistries.ITEM);
var codec = RegistryCodecs.homogeneousList(Registries.ITEM);
var json = new JsonPrimitive("#mite:ingots/copper");
HolderSet<Item> copper = codec.parse(ops, json).getOrThrow();
JsonElement saved = codec.encodeStart(ops, copper).getOrThrow();
```

标签按名称保存。显式数组保持顺序，单成员数组写回为单个名称。写入另一个注册表实例前，需要用该实例的上下文重新解析。错误通过 `DataResult` 返回，文件加载方应附加模组、路径和字段名，并拒绝部分结果。完整示例见[外部测试模组](../../tests/mods/highway/HighwayMod.java)和[阶段 11 说明](stage-11.md)。

## 阶段 12.0–12.1 · 数据组件类型与容器

注册期通过 `Registry.register` 注册类型。组件以类型实例为键，使用相同 Codec 的两个类型可以保存不同的值。组件值应不可变，容器复制时共享值对象。

```java
DataComponentType<Integer> level = Registry.register(
        BuiltInRegistries.DATA_COMPONENT_TYPE, "example:level",
        DataComponentType.<Integer>builder().persistent(Codec.intRange(1, 10)).build());
DataComponentMap defaults = DataComponentMap.builder().set(level, 1).build();
var components = new PatchedDataComponentMap(defaults);
components.set(level, 3);
DataComponentPatch saved = components.asPatch();
components.remove(level);       // 隐藏默认值
components.restorePatch(saved); // 恢复为 3
components.set(level, 1);       // 与默认值相同，差异清空
```

`DataComponentPatch.get(type)` 返回 null 表示继承，空 Optional 表示删除，有值表示覆盖。`applyPatch` 合并差异，`restorePatch` 替换全部差异。写入值不能为 null。Codec 的范围检查发生在编解码时，直接调用 set 不执行校验。

类型至少声明 persistent 或 networkSynchronized 之一。网络声明使用 `StreamCodec<StreamCodec.IO, T>`。两个编解码器独立声明，分别用于存档和网络。

## 阶段 12.2 · 物品和物品堆

在注册工厂中用 `Item.Properties.component` 声明默认值。每个 Item 在构造时得到一份不可变快照。旧构造器默认使用空集合。开发 JAR 和 Knot 均为 Item 添加 DataComponentHolder，为 ItemStack 添加 MutableDataComponentHolder。

```java
Item chip = Highway.registerItem(Highway.itemKey(Identifier.parse("example:chip")),
        () -> new Item(new Item.Properties().material(Material.stone)
                .stacksTo(32).component(level, 1)));
ItemStack stack = new ItemStack(chip, 4);
stack.set(level, 3);
ItemStack part = stack.splitStack(2);
part.remove(level);  // part 不再有 level，stack 仍为 3，chip 仍为 1
```

物品堆首次写入时创建差异容器。copy、splitStack 和 copyOver 独立复制差异，包括显式删除。getComponentsPatch 返回不可变快照，applyComponents 合并差异。R196 的物品堆相等判断和掉落物合并都检查组件差异。品质、子类型、耐久和旧 NBT 的处理保持原样。

## 阶段 12.3 · 物品组件持久化

**首次用新版保存前请备份世界。** 新版读取 FishHighway 世界格式 8 和 9，写入格式 9。只支持格式 8 的旧版会拒绝升级后的世界，避免回存时丢失组件。区块节格式仍为 2。组件同步从协议 10 开始支持。

物品根节点的可选 `components` 复合标签只写入带 persistent Codec 的差异。以下是表示结构的示例，实际存储为 R196 二进制 NBT。

```json
{
  "id": "example:chip",
  "Count": 2,
  "components": {
    "!example:level": {},
    "example:material": {"input": "#mite:ingots/copper", "count": 2}
  }
}
```

缺少组件键表示继承当前物品默认值。带 `!` 的键必须对应空复合标签，表示显式删除。仅声明网络编解码器的组件不写入。缺少整个 components 时清空旧差异，保留默认值。原有 tag、品质、子类型等字段继续由 R196 处理。

[组件读写](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/ComponentSerialization.java) 使用 `NbtOps` 直接处理 R196 标签，注入已冻结、已绑定标签的注册表。列表元素必须同类型，禁止写入结束标签。读取未知类型、临时组件、非法值或同一组件的设置和删除冲突时拒绝整份补丁。玩家背包和末影箱在替换槽位前先校验组件。世界快照仍按原有表检查，缺失组件类型在读取对应物品时报告。

## 阶段 12.4 · 物品组件网络同步

**客户端与服务端必须同时升级到协议 10。** 握手摘要包含同步组件的注册名称、组件标签和每种物品的同步默认值。注册顺序可以不同。双方必须为同名类型提供一致的网络编码，握手无法验证任意自定义编解码器实现是否等价。

```java
DataComponentType<Integer> level = Registry.register(
        BuiltInRegistries.DATA_COMPONENT_TYPE, "example:level",
        DataComponentType.<Integer>builder()
                .persistent(Codec.intRange(1, 10))
                .networkSynchronized(ByteBufCodecs.VAR_INT)
                .build());
```

只有显式声明 networkSynchronized 的差异会随物品包发送。仅声明 persistent 时只保存差异。两个编解码器独立校验，示例中 VAR_INT 只保证有符号 32 位整数格式，存档的 1–10 范围不会自动应用于网络。需要业务范围校验的模组应在网络解码时检查。自定义 StreamCodec 应当确定性编码，长度估算和正式写入都可能调用它。

- 复用 R196 的 Packet.readItemStack 和 writeItemStack。空槽仍只写入整数 -1，非空堆在原有字段之后追加 VarInt 字节长度和组件内容，无变化时长度为零。
- 每条差异包含完整注册名、严格的布尔标记和可选值。false 表示删除默认值，true 后接该类型的 StreamCodec 数据。按名称排序发送。
- 单个物品堆的组件内容最多 65535 字节、256 项，名称最多 512 个 UTF-16 代码单元。读取时先限制长度，再隔离到独立输入流。重复、未知、未声明网络同步的类型或无效编码均拒绝整份差异。
- ByteBufCodecs 提供 VAR_INT、BOOL、STRING_UTF8 和 stringUtf8(maxChars)，使用 StreamCodec.IO 适配 DataInput 与 DataOutput。该实现不依赖 Netty。

## 阶段 12.5 · 游戏内联机验证

在项目根目录运行以下命令。脚本在 `build/benchmark/highway-live` 下新建临时世界，只监听本机回环地址。测试需要图形环境，会依次启动三个客户端进程。

```sh
sh gradlew --offline :prepareHighwayLive
python3 tools/highway_live.py
```

[测试模组](../../tests/probes/java/smoke/HighwayLive.java) 为 `live:chip` 声明默认等级 1。首次启动时，服务端与客户端以相反顺序注册物品和组件。验证流程如下。

1. [服务端](../../tests/probes/java/smoke/live/LiveServer.java) 在玩家背包中放入 6 个带等级 3 和字符串“铜片”的物品，拆出 2 个并显式删除等级。两堆均保留字符串。
2. [客户端](../../tests/probes/java/smoke/live/LiveClient.java) 确认数量为 4 和 2、第一堆等级为 3、第二堆无等级。服务端仅修改第一堆等级至 7，客户端收到后退出。
3. 新客户端以同一玩家身份重连，验证等级 7 和显式删除。服务端正常保存关服，反序注册并重新打开同一世界。第三个客户端登录，双端再次验证玩家背包。
4. 原有灯方块测试继续检查标签、扩展颜色、创造栏、选取、掉落、放置和覆盖。物品槽与方块槽分离时，快捷栏、手持和掉落物渲染通过 ItemBlock 定位方块。
