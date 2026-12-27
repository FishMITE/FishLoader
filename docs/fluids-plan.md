# 阶段 44 · 完整流体系统、自定义流体、流动与交互

**状态　44A–O 首版已接入 master 工作区。** 下文保留设计目标，实际接口与验证范围见文末。 目标是让外部模组注册一种流体后，能用桶盛取、倒入储罐、参与配方，也能放进世界，沿地形流动、发生反应并影响实体。服务端负责结算，客户端看到相同的液面和交互结果，重开存档后未完成的流动可以继续。

贯穿示例用 `example:etchant`（蚀刻液）。玩家用铁桶把一桶蚀刻液放到台阶上。液体向下流，在平台摊开，接触岩浆时蚀刻液一侧凝为圆石。站进液体会受到[阶段 43](combat-plan.md) 的腐蚀伤害，维护模式工具的抗性仍然有效。取走唯一源头后，剩余液流逐步消退。继续保留 `example:oil` 作为只有储运能力的旧模组示例。

## 设计依据与兼容边界

| 现有机制 | 阶段 44 要补的内容 |
| --- | --- |
| [Fluid 与 Fluids](../builtins/fish-highway/src/main/java/net/minecraft/world/level/material/Fluid.java)、`Registries.FLUID`、标签、登录校验 | 在同一注册对象上增加属性、世界状态、方块与桶的关联 |
| [Transfer](transfer.md) 的 `FluidResource`、`FluidStack`、储罐、组件和事务 | 补世界取放、显式桶配对、流体原料。保留一桶 1000 mB |
| R196 的 `BlockFlowing`、`BlockStationary`、`ItemBucket` | 读取水和岩浆状态，保留原生流动和生存规则，为跨流体交互提供入口 |
| 现有方块状态、计划刻、区块和网络 | 自定义流体每种使用一个无物品形态的方块，液位占原生 4 位元数据 |

对照本地 NeoForge 26.4.x 的 `Fluid.Properties`、`ExtendedFluidProperties`、`FlowingFluid`、`BaseFlowingFluid`、`LiquidBlock` 和 `FluidInteractionRegistry`。**一种流体一个注册键。** 源头、横流和下落是同一对象的不同状态，不增加独立的 `FLUID_TYPE` 表或 `flowing_*` 注册项。保留 R196 的 `World`、`IBlockAccess`、`ItemStack` 和 `Entity` 签名，Fish 专用入口在文档中标明。

## 44A–C · 注册、属性与状态

**44A　兼容原有身份。** 保留 `public Fluid()`、`Fluid::new`、四个内置键及原有字段类型。旧流体和 `neoforge:milk` 默认只参与储运和配方，不能凭注册身份生成方块。`minecraft:empty` 是唯一空身份。水、岩浆各自的动静方块都指向已有 `Fluids.WATER`、`Fluids.LAVA`，保留引用比较和旧储罐编码。未知旧液体方块允许通过显式适配器接入，禁止按材料名或相邻 ID 猜测。

**44B　定义可流动的流体。** 增加 `Fluid.Properties.of()`、`FlowingFluid` 与 `BaseFlowingFluid(properties, blockSupplier)`。将可配置的物理行为与客户端资源分开。属性在构造时复制并校验，关联对象允许延迟解析。首批参数如下。

| 用途 | 默认值与约束 |
| --- | --- |
| 流动 | `tickDelay=5`，大于 0。每格衰减 `dropOff=1`，范围 1–7。寻坡距离 `slopeFindDistance=4`，范围 0–8，0 表示仅检查直接邻格 |
| 补源与放置 | 默认不自然补源。可配置能否形成源、是否在指定维度蒸发、可替换条件 |
| 实体 | 暴露推力、阻力、坠落距离系数、灭火、窒息和物品运动参数。校验有限值，默认无伤害和特殊免疫 |
| 表现 | 翻译键、亮度 0–15、装入和倒出音效。贴图、雾与覆盖层在客户端注册 |

复用 [RegistryBootstrap](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 的 `FLUID → BLOCK → ITEM` 顺序。流体工厂只保存方块供应器，方块工厂可读取已注册流体。静态表冻结后、生成 `RegistryLayout` 和初始化能力前，解析绑定和桶映射，检查双向一致、重复占用、缺失键及无效槽位。失败报告注册键与声明位置。公共类型纳入 [HighwayExports](../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java)，开发包与运行时保持一致。

**44C　统一世界查询。** 新增不可变 `FluidState`，提供 `getType()`、`isEmpty()`、`isSource()`、`isFalling()`、`getAmount()`、`getHeight(...)`、`getFlow(...)`、`is(fluid/tag)` 和 `createLegacyBlock()`。接到 [BlockState](../builtins/fish-highway/src/main/java/net/minecraft/world/level/block/state/BlockState.java) 与 `ILevelExtension.getFluidState(BlockPos)`。渲染用 `IBlockAccess` 只读入口。普通方块与空气返回空状态。

| 方块元数据 | 世界语义 | 液位与高度 |
| --- | --- | --- |
| 0 | 源状态，原生动、静方块都可能出现 | 液位 8，独立液面高 8/9 格 |
| 1–7 | 横向流动 | 液位为 8 减元数据，高度为液位除以 9 |
| 8–15 | 下落，保留低三位以便旧状态往返 | 液位按 8 处理，不能取桶。上方连续同种液体时高度为 1 格 |

上方连续同种液体时，源头和横流也按满格计算。可流动类型的 `defaultFluidState()` 和 `getSource()` 返回源，`getFlowing(1..7)` 返回横流，`getFlowing(8)` 返回下落状态。缓存有限状态，保留原生动静差异供读写适配。查询不能把静水改成动水。新放置的原生液体由原生路径选方块。

**液位只表达流动形态，不能换算成 mB。** `isSource()` 也不保证允许提取。R196 会临时放下元数据为 0 的液体再安排衰减。自动化取液必须排除这些临时源，无法确认时拒绝提取。原生玩家用桶仍走自己的取液规则。

## 44D–F · 世界方块、流动与调度

**44D　自定义 LiquidBlock。** 用 `DeferredRegister.createBlocks` 的无物品注册路径，声明 `LEVEL = 0..15`。沿用 R196 `BlockFluid` 的液体碰撞和冲刷上下文，通过 [ConstructionContext](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/ConstructionContext.java) 取分配的槽位，补齐默认名称、状态定义和初始化。关闭随机流动，使用计划刻。原生 `BlockFlowing` 与 `BlockStationary` 都是 final 且依赖 ID 加减 1，不给自定义流体预留成对槽位。

使用专用的中性 `MaterialLiquid`，避免每种流体都占用固定长度的 `Material.materials` 数组。所有自定义液体的同类判断、边界、取桶和替换均按注册对象判断。R196 `BlockFluid.tickRate` 对非水、非岩浆返回 0，部分渲染方法也是 final。混入只对新 `LiquidBlock` 分支生效，初始化阶段避免提前解析流体。保持无实体碰撞、只在选取液体且命中源时可被桶选中、不掉落自身。

**44E　执行一次流动更新。** 服务端在 `onBlockAdded` 和邻居变化时检查接触反应并安排 `World.scheduleBlockUpdate`。更新时重读当前位置，原方块已经离开则丢弃旧任务。每次只更新当前格和直接邻格。

1. 保留已有源。非源先看上方同种供液，再从四个水平邻居计算最强供液及衰减。无供液时逐步减弱至空气。下落柱落地后可以继续横流。
2. 满足两个水平源和下方支撑条件时，按流体策略及 `CreateFluidSourceEvent` 判断能否补源。默认关闭。下落液体和普通横流不能计作供源。
3. 优先向下。下方受阻时，在可进入的四个方向内有限搜索最近落差，所有最短方向一起扩散。无落差时向所有合法方向摊开。只允许同种液流增强弱流，禁止覆盖已有源。
4. 用当前格及相邻液面的高度差计算流向，供渲染和实体推力共用。只在状态变化时写方块和通知邻居，稳定区域停止排程。搜寻用本次调用的局部数据，避免邻居回调重入污染共享数组。

**44F　边界与恢复。** 搜索先查高度、已加载区块和阻挡条件，不能通过取方块或寻坡触发区块加载。未知边界不能当空气，也不能据此判定断流。区块加载时重新唤醒交界处需要重算的液体，限制在相邻边界和有内容的区段。用现有 [ScheduledTickSerialization](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/ScheduledTickSerialization.java) 按方块键保存未完成的计划刻。核对卸载、重开和槽位变化后的恢复。水与岩浆继续执行 R196 的自由下落、维度流速、补源与点火逻辑。

**验收**　单源在平台上按衰减距离停止，遇到沟槽优先流向落差，移走源头后横流与竖直液柱都能清空。区块边缘不会强载邻区，重开后继续流动。

## 44G–I · 桶、容器与自动化

**44G　按材质配对。** 将 [BucketResourceHandler](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/transfer/fluid/BucketResourceHandler.java) 的固定 `Family` 扩展为双向查询。保留铁、铜、银、金、古代金属、秘银、艾德曼七组水、岩浆、牛奶映射。新增模组总线 `RegisterFluidBucketsEvent.register(emptyItem, fluid, filledItem)`。每个空桶和流体组合只能对应一个满桶，满桶必须能唯一还原原桶。模组可以只支持铁桶。

提供可用 `Item.Properties` 构造的 `FluidBucketItem`。自定义满桶与原生空桶共享同一份映射和物品能力。石料桶仍排除。普通桶整桶交换，保留容器自身 NBT、神器标记和组件。流体带额外组件时，无法无损保存的普通桶或世界方块拒绝接收。支持组件的储罐照常处理。

**44H　统一玩家与机器取放。** 在 [FluidUtil](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/transfer/fluid/FluidUtil.java) 增加 `tryPickupFluid`、`tryPlaceFluid`，供玩家、发射器和机器使用。保留原 `interactWithFluidHandler` 的容器优先装入语义和嵌套事务。世界取放一次只处理一格、一个容器和 1000 mB。

| 场景 | 处理规则 |
| --- | --- |
| 原生桶与原生液体 | 沿用 `ItemBucket`。保留 Ctrl、创造模式、熔桶、农田、灭火、下界和地幔蒸发。生存放永久源仍经过原生 100 经验条件与扣费 |
| 原生空桶命中自定义液体 | 重新按桶的含液射线确定命中或邻格。已配对且为可取源时才交换。未配对明确拒绝，避免落入原生 `getPeerForContents` 的未知材料分支 |
| 自定义桶放置 | 普通倾倒产生不可回收的临时流体（元数据 15，首次更新后进入下落衰减）。复用 R196 的 Ctrl 和经验判定，生存模式成功放源扣 100 经验，创造模式放源且保留手持物。只支持源头的含液方块拒绝临时倾倒。流体可声明维度蒸发，成功蒸发时消耗内容物并播放效果 |
| 机器与发射器 | 仅操作指定相邻格。原生水和岩浆遵守原生无玩家取放限制，不能免费制造永久源。发射器倾倒临时液体；储罐的显式 `tryPlaceFluid` 仍放置整桶源头 |

沿用 `PlayerInteractEvent` 取消、[ToolInteraction](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/ToolInteraction.java) 的右键分派和原有方块激活顺序。只有被明确接管的流体行为才阻止原生回退。客户端只预测是否接管，服务端复核距离、权限、手持栈、目标格与来源。拒绝时校正方块和背包。储罐通过 `Capabilities.Fluid.BLOCK` 按面查询，方块可主动调用交互方法，避免全局抢走机器 GUI 的右键。

**44I　取放的一致性与含液方块。** 用 `ItemAccess.oneByOne()` 做单件替换，先检查目标和权限，再在事务内预留容器或储罐容量。事件结束后重读来源、目标和物品，执行一次世界写入，写入成功才提交资源变化并发出反馈。背包没有替换空间、容量只有 999 mB、事件取消或落块失败时撤回预留。禁止回调对同一位置重复取液。

普通 `World.setBlock` 会同步触发邻居、掉落等副作用，Transfer 的回滚无法撤销这些操作。首版世界写入入口自行持有根事务，已有外层事务时明确拒绝写世界，另提供纯查询供模拟。储罐之间的移动仍可嵌套。写入已成功后发生的邻居反应视作后续世界变化，不能因液体立即凝固再退还桶。

提供 `BucketPickup`、`LiquidBlockContainer` 与 `IBlockExtension.getFluidState(state)`。允许方块显式声明可容纳的流体、可进入的面和取放后的状态。示例使用扩展布尔属性在干、湿之间切换，只接受指定源，取液恢复原方块。承载液体、向外供液和允许机器抽取分别声明。储罐内部有液体时，外部方块仍可保持干燥。

## 44J–L · 反应、实体与客户端

**44J　流体相遇。** 模组在 `FMLCommonSetupEvent` 中通过 `FluidInteractionRegistry.addInteraction` 注册有方向的规则，公共初始化结束后冻结。区分“邻接时改变当前格”和“向下流入时改变目标格”。规则可匹配流体、标签、源状态、邻块和方向，返回拟写入的方块状态。按固定方向和注册顺序选首个匹配，单次只提交一个结果。标签每次读取当前已发布视图。

- 自定义液体放入、邻居变化、流入另一种流体以及桶直接倾倒都要经过相同判定。原生液体先流向自定义液体时，在 `BlockFlowing` 和桶的替换判定处补反向检查。无匹配时默认相互阻挡。禁止绕过规则直接冲掉另一种源。
- 水和岩浆相遇仍由 `World.tryConvertLavaToCobblestoneOrObsidian`、`tryConvertWaterToCobblestone` 等原生分支选择产物。选定结果后、写入前接入 [BlockEvent](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/event/level/BlockEvent.java) 的 `FluidPlaceBlockEvent`，允许读取来源位置、目标原状态和拟放状态，取消或替换产物。原生和自定义路径每次只派发一次。取消反应后不能回退成普通覆盖。
- 对普通可冲刷方块，先检查阻流、可替换性、方块实体和保护条件，再使用 R196 的 `BlockBreakInfo.setFlooded` 处理掉落。试探路径不破坏方块。液位变化与生成反应产物分开处理，避免每次液位更新都发产物事件。

**44K　实体与环境。** 给 [IEntityExtension](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/common/extensions/IEntityExtension.java) 增加按流体或标签查询接触、浸没深度及眼部所在流体的入口。对实体包围盒覆盖的已加载格按液面求交，按流体聚合最大深度和流向。接触和头部浸没分开判断，站在浅液中不会触发窒息。

自定义液体的 `buoyancy` 默认 0，`fallDistanceMultiplier` 默认 1。浮力和坠落缓冲由流体按需启用。多种液体重叠时运动采用浸入最深的一种，平局按键排序。灭火、消耗空气、接触回调和伤害由服务端结算。每实体每种流体每刻最多一次接触回调。水和岩浆由原生方法施加效果，禁止重复加速、扣气或扣血。需要伤害的模组自行指定频率及 `DamageSources.forWorld(world)` 来源。外部示例每 20 刻一次，不在加载器硬编码腐蚀公式。

**44L　客户端表现。** 通过客户端初始化事件调用 `IClientFluidExtensions.register`，提供静止、流动纹理、染色、透明度、眼部覆盖和雾色。桥接 R196 的图集及 `RenderBlocks.renderBlockFluids`。原生 `BlockFluid.getFlowDirection` 仅处理水和岩浆，自定义分支必须在调用它之前接管。按同种邻格计算四角高度、遮挡和流向旋转，源面静止，横流与瀑布使用流动图。含液方块按开放面绘制，避免内部重面。

资源重载时重绑图标，缺纹理使用缺失图并报告键。测试模组提供静止图、流动图、桶贴图与翻译。专服加载注册表、桶、反应和实体逻辑时不得解析客户端渲染类。同步沿用方块更新、背包、菜单和实体包，不逐格发送速度、颜色或粒子包。

## 44M–O · 数据、示例与验收

**44M　标签、配方、存档与联机。** 沿用 `data/<namespace>/tags/fluid/<path>.json`、`TagLoader` 和 [完整重载](reload-plan.md)。提供 `FluidTags.WATER/LAVA` 默认成员以及示例标签 `example:etchants`。新增 `FluidIngredient`、`SizedFluidIngredient`，支持注册键、标签、组件条件与正整数 mB 数量。接入[阶段 39 的机器配方](recipes-plan.md)，匹配只读，成功生产时输入、流体与输出在同一事务结算。标签重载失败保留旧结果。分类标签不会自动开启游泳、永久补源或熔桶。

在 [RegistryLayout](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 已有流体 ID 与基线标签校验上补充方块键、状态编码版本、声明的物理参数和桶配对。按资源键排序，不写本机槽号、回调类名或纹理路径。世界中已有液体走方块与元数据，储罐沿用 `FluidStack` 编码。保持现有存档注册表快照可读，不往固定六表中直接追加一表。缺失方块与缺失储罐流体分别报告对应的键，避免静默变成空气或空罐。

**44N　外部模组示例。** 下列为注册示例，放在 [HighwayMod](../tests/mods/highway/HighwayMod.java) 中验证延迟绑定。这里的桶注册事件与流动参数构建方法为 Fish 适配。

```java
static final DeferredRegister<Fluid> FLUIDS =
        DeferredRegister.create(Registries.FLUID, "example");
static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("example");
static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("example");

static final DeferredHolder<Fluid, BaseFlowingFluid> ETCHANT =
        FLUIDS.register("etchant", () -> new BaseFlowingFluid(
                Fluid.Properties.of().tickDelay(8).dropOff(2).slopeFindDistance(3),
                ExampleFluids::etchantBlock));
static final DeferredBlock<LiquidBlock> ETCHANT_BLOCK =
        BLOCKS.register("etchant", () -> new LiquidBlock(ETCHANT.get()));
static final DeferredItem<FluidBucketItem> ETCHANT_BUCKET =
        ITEMS.registerItem("iron_etchant_bucket", props -> new FluidBucketItem(ETCHANT, props));

static LiquidBlock etchantBlock() { return ETCHANT_BLOCK.get(); }

static void register(IEventBus modBus) {
    FLUIDS.register(modBus);
    BLOCKS.register(modBus);
    ITEMS.register(modBus);
    modBus.addListener(RegisterFluidBucketsEvent.class, event ->
            event.register(Item.bucketIronEmpty, ETCHANT.get(), ETCHANT_BUCKET.get()));
}
```

将上述声明放在 `ExampleFluids` 内。示例另注册“蚀刻液接触岩浆后自身变圆石”的规则、腐蚀接触回调和一份消耗 250 mB 蚀刻液的机器配方。测试场景让横流接触岩浆，保留上游源头。取回源头后注入储罐，恰好能完成四次加工。铜桶没有配对，不能盛取。保留 [EventProbe](../tests/mods/highway/EventProbe.java) 中旧油液及七组桶的断言。

**44O　轻量验收与迁移。** 复用现有探针，按风险集中验证。

| 入口 | 关键结果 |
| --- | --- |
| 外部模组编译与 `registryServerData` | 旧 `new Fluid()` 可用，16 种元数据往返，铁桶配对、铜桶拒绝，999 mB 失败不丢物，配方扣量准确 |
| `checkEventApi` 与 `MixinTest.appliesBuiltinMixins` | 新事件清单、双端注入和专服类隔离正常 |
| [DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 现有临时专服 | 一个带落差的槽道覆盖下落、摊开、断源消退、反应取消、边界和重开后计划刻恢复 |
| `checkReloadLogin` 与一次游戏内短测 | 客户端读到相同液位和标签，换包后匹配更新。查看液面、取放、发射器、腐蚀抗性和原生水岩浆行为 |

已更新 [transfer.md](transfer.md) 中“注册只提供储运身份”和“自定义流体不会被内置桶接受”的适用范围。旧模组只做储运无需迁移。已有自定义世界方块优先添加状态适配器，保留原键与元数据。改用新 `LiquidBlock` 时先核对旧编码，再停用原来的流动计时器。

阶段 44 覆盖常规液体、显式含液方块和容器交互。气体向上扩散、同一格多层液体、有限体积守恒模拟、全量改造原生方块含水性以及船只和生物寻路重写留给后续阶段。

## 首版交付与验证范围

- [LiquidBlock](../builtins/fish-highway/src/main/java/net/minecraft/world/level/block/LiquidBlock.java) 使用单方块的 16 种元数据。放置和邻居变化安排计划刻，反应在更新时执行。`FluidInteractionRegistry.addInteraction` 改当前格，`addDownwardInteraction` 改下方液体格。反应取消时保留原格。原生凝固事件沿用 R196 的音效时序，不能撤回已播放效果。
- [FluidUtil](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/transfer/fluid/FluidUtil.java) 的世界取放只接受自定义 `FlowingFluid`。水和岩浆保留原生桶和发射器路径，机器不会通过新入口抽取临时水源。自定义发射器在原槽不能容纳替换物时保持原样。世界操作失败关闭事务，储罐之间仍支持外层事务。
- [FluidContact](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/fluids/FluidContact.java) 按实体每次基础更新聚合实际液体方块。封闭的示例蚀刻槽内部有液体时可查询和抽取，槽体不向外供液、不绘制内部液面，也不会让碰到外壁的生物受伤。首版采用固定浮力和坠落缓冲，阻力和推力可配置。
- [客户端扩展](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/client/extensions/common/IClientFluidExtensions.java) 支持静止图、流动图、染色、雾色和原生扭曲覆盖开关。透明度来自纹理。示例含方块和桶贴图、中英文名称。普通储运模组无需客户端注册。
- [EventProbe](../tests/mods/highway/EventProbe.java) 通过 `registryServerData` 校验铁桶往返、铜桶拒绝和四次 250 mB 加工。[HighwayMod](../tests/mods/highway/HighwayMod.java) 在公共初始化时检查元数据和蚀刻槽往返。`checkEventApi` 与 `MixinTest.appliesBuiltinMixins` 通过。`checkReloadLogin` 通过，覆盖已有登录与重载流程，未设置液面截图断言。
- [DimensionLive.fluids](../tests/probes/java/smoke/DimensionLive.java) 在临时专服开档和重开时各执行一次。验证 999 mB 拒绝、整桶放置、液柱不可提取、回收与断流、四向摊开和接触转化。探针手动推进方块更新，使用黑曜石作接触条件，避免原生岩浆扩散影响其余探针。
- 尚未在图形客户端手动验证雾色、液面、玩家取放、发射器和腐蚀抗性联动。跨区块唤醒、存档时尚未执行的计划刻、自然补源和事件取消未单独实测。
