# fish-highway 资源标识符与注册表

`fish-highway` 是客户端和服务端必选的内置模块，依赖 `fish-mite`。公共 API 使用 [1.21.11 Mojmap 的 Identifier 命名](https://mappings.dev/1.21.11/net/minecraft/resources/Identifier.html)，由父加载器共享。没有引入 Codec、网络流或 Brigadier 依赖。游戏侧转换工具由 Knot 加载。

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
- 旧分配器以 `modId` 和分配名称提供候选键。只有事件 namespace 匹配、名称合法、槽位对应实际对象且无歧义时才采用。旧物品可能将分配结果直接传入构造器，也可能先减 256。两种候选槽位同时有对象时不自动绑定。仅有贴图名、翻译键、数字 ID 或 namespace 的对象仍按原编号运行，`getKey` 返回 null。
- Highway 避让已加载旧模组配置中的编号和已申请的槽位。旧模组在 Highway 分配之后才首次加载的固定编号无法提前预知，冲突时受保护的槽位会拒绝覆盖。旧事件的显式数组别名不会成为第二个注册键。
- [LegacyNamespaceBridge](../../builtins/fish-legacy/src/main/java/org/moddedmite/fishloader/builtin/legacy/game/LegacyNamespaceBridge.java) 只记录显式写入的对象。原版和 MITE 内置对象默认返回 `"Minecraft"`，可写一次，保留大小写。同值重写也抛异常。新对象从注册键读取 namespace 并锁定。ItemBlock 栈查 Block，其余栈查 Item，实体保持原行为。

[混合启动探针](../../tests/probes/java/smoke/HighwayLegacyProbe.java) 与独立新模组一起运行，覆盖客户端、服务端、提前加载与常规入口、旧事件回放和配方查询。可运行 `sh gradlew launchTest --tests '*LaunchTest.highwayWithLegacy'`。

## 第二阶段 2.6　自动冻结与诊断

在公共初始化入口完成注册即可。加载器负责 `BuiltInRegistries.bootStrap()` 和 `BuiltInRegistries.freeze()`，模组可用 `BuiltInRegistries.isFrozen()` 查询状态。首次直接访问 `BLOCK` 或 `ITEM` 也会触发两张表的初始化。共享表禁止提前单独冻结，模组自己的 `MappedRegistry` 仍可独立冻结。

[RegistryBootstrap](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 在客户端 `Minecraft.<init>` 和服务端 `MinecraftServer.main` 各自调用 `StatList.nopInit()` 之后结束注册。其他位置提前加载 StatList 不会触发冻结。此时 Loader 必须已完成公共和对应端的入口。启用 fish-legacy 时还会检查旧物品、方块事件是否已经成功提交。旧模组的同步回放须在冻结点之前完成。

- 冻结前逐项核对正式名称、运行时 ID、对象身份和 MITE 数组，检查 Highway 方块与同名 ItemBlock 的配对。构造失败、已注册槽位被覆盖或校验失败会阻止本次启动继续注册。请修复冲突并重新启动。
- 缺少正式名称的旧对象保留数字槽位并记录警告。数组别名单独列出，不分配新的正式名称。
- 冻结后仍可查询。Highway 工厂、内置表写入、旧注册事件和写入数组的数字构造器都会拒绝新增内容。直接修改公开数组仍可绕过这些检查。

在 JVM 参数中添加 `-Dfish.debug.dumpRegistries=true` 可在成功冻结后导出四份按键排序的 JSON 文件。默认关闭，写入失败只记录警告。

| 游戏目录下的文件 | 内容 |
|---|---|
| `debug/registries/block.json` | 方块 Identifier 对应的 runtimeId 和类名 |
| `debug/registries/item.json` | 物品 Identifier 对应的 runtimeId 和类名 |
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

**请重新创建测试世界。** 3.2 之前的世界缺少快照，3.2 的版本 1 仍用数字保存计划刻和农田作物，3.3 的版本 2 仍用数字保存部分实体引用，3.4 的版本 3 仍按数字保存统计和成就。当前只接受版本 4，并阻止 R196 自动转换旧地图。

[SaveHandlerMixin](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/SaveHandlerMixin.java) 在单人模式首次保存和服务端带玩家信息的保存过程中，都会将快照写入 `level.dat` 的 `Data.FishHighway`。每次保存写入全新的 NBT 对象，沿用 MITE 的文件轮换流程。

| 字段 | 含义 |
| --- | --- |
| `Data.version` | Anvil 存储版本 19133，单人模式首次保存也写入 |
| `Data.fml_version` | 保留旧模组使用的 FML 版本，独立于 Highway |
| `Data.FishHighway.DataVersion` | 整数 4，标识当前世界格式 |
| `Data.FishHighway.Registries["minecraft:block"]` | 全部已注册方块的正式名称，按字符串排序，不含虚拟空气 |
| `Data.FishHighway.Registries["minecraft:item"]` | 全部已注册物品的正式名称，包括 ItemBlock |
| `Data.FishHighway.RegistryChecksum` | 两组有序名称的 CRC32C，用于检查列表损坏 |

[RegistrySnapshot](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/RegistrySnapshot.java) 只记录完整的 `namespace:path`。数字编号、别名、旧 namespace 大小写和调试导出都不参与比较。方块和物品分别校验，同名条目不能跨表补位。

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

**客户端和服务端必须同时升级。** 网络协议版本为 1，世界格式保持 4。两端可以按不同顺序注册同一批内容。服务端使用自己的数字编号，客户端为每条 TCP 连接建立独立的换算表。例如服务端 4095 和客户端 1024 同为 `probe:high` 时，接收区块后客户端会在本地存入 1024。

1. 冻结注册表时，[RegistryLayout](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 按名称排序，计算方块、物品、统计和成就的 SHA-256 摘要。物品形式、基础耐久和统计值类型也参与比较。运行时编号不参与摘要。
2. Packet2 保留原有模组检查，在 signatures 中增加 `fish-highway/1/<摘要>`。服务端要求原始 FishModLoader 标记和唯一匹配的 Highway 标记。缺失、重复、协议或内容不一致都会拒绝登录。纯客户端模组可以保留，但双方须具有相同的注册项。
3. Packet1 在原始登录数据之前写入协议标记、摘要和各表按相同顺序排列的编号。方块与物品各占两个字节，统计各占四个字节。客户端按本地表长度读取，检查重复、越界和 ItemBlock 配对，随后解析登录包内的世界成就。
4. [RegistryConnection](../../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryConnection.java) 在读包、发包和处理队列时绑定当前连接。映射相同时沿用原编号。独立连接不共享映射，不改变全局注册表或存档。单人内存连接没有网络编解码。

| 路径 | 换算位置 |
| --- | --- |
| ItemStack、手持物、右键、地图 | 创建物品栈前换算，发回服务端时反向转换，保留空槽 |
| Packet51、56 | 在 `Chunk.fillChunk` 合并低字节和高四位后，执行 `removeInvalidBlocks` 前换算 |
| Packet52、53、54、97 | 单块更新、方块事件和多块更新。52 使用 R196 的 12+4 位布局，97 支持每条 5 或 6 字节 |
| 生成包、实体元数据和特效 | 下落方块、箭、末影人、矿车、破坏特效及部分 R196 信号 |
| 登录成就、Packet91、93、200 | 根据统计名称换算。Packet91 在选择数值宽度前完成转换 |

模组自定义包、插件消息、私有 NBT 和自行打包的整数没有通用字段定义，仍需由发送方和接收方约定。建议在这类数据中传完整注册名。协议不改变实体类型、药水、包号等其他编号。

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
