# Transfer API 通用资源传输

`fish-highway` 从 NeoForge 26.4 移植了 `net.neoforged.neoforge.transfer` 下的通用处理器、资源接口和事务。当前支持自定义资源和物品。已接入 MITE 容器和自动化。支持 FE 能量、流体储罐和多材质桶。

## 精确搬运

```java
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

static <T extends Resource> boolean moveEight(ResourceHandler<T> from,
                                              ResourceHandler<T> to, T kind) {
    try (var tx = Transaction.openRoot()) {
        int moved = ResourceHandlerUtil.move(from, to, kind::equals, 8, tx);
        if (moved != 8) return false;
        tx.commit();
        return true;
    }
}
```

允许部分接收时可以在没有活动事务的线程上给工具方法传入 null，由工具提交实际搬运量。move 可搬运多种匹配资源，moveFirst 只搬运第一种成功传输的资源，返回 ResourceStack 或 null。带 Stacking 的版本优先填充已有内容的槽位。

## 处理器契约

- 资源身份必须不可变，数量单独保存。空槽的数量为零。处理器以 long 报告容量与存量，单次操作量使用 int。
- 实现 insert 和 extract 时先校验参数，每次写入前调用 SnapshotJournal.updateSnapshots(tx)。快照需要独立保存可变状态。不同视图访问同一份状态时共享日志。
- 使用 Transaction.open(parent) 嵌套操作，只能操作当前线程最内层事务。未提交就关闭会回滚，子事务提交后仍可由父事务撤销。
- 将通知、存档标脏等副作用放入 onRootCommit 或 RootCommitJournal。提交回调失败时数据已经提交。事务不会自动恢复未记录的外部修改。
- CombinedResourceHandler 在构造时固定各段长度。容量布局变化后重建组合视图。RangedResourceHandler.of 使用左闭右开区间。

运行 `sh gradlew :builtins:fish-highway:test checkBuiltinBoundaries` 验证。可参考测试中的 Tank 实现。

移植源为 NeoForge 26.4.x 的 transfer 包，保留 LGPL-2.1-only 声明，许可文本随加载器放在 META-INF/LICENSE-NeoForge-transfer.txt。

## 物品库存

`net.neoforged.neoforge.transfer.item.ItemResource.of(stack)` 复制物品身份，保留子类型、耐久、品质、神器标记、NBT 与组件。数量独立保存。R196 使用 null 表示空槽，`ItemResource.EMPTY.toStack()` 也返回 null。

```java
var inventory = new ItemStacksResourceHandler(27);
var resource = ItemResource.of(stack);
try (var tx = Transaction.openRoot()) {
    int inserted = inventory.insert(resource, stack.stackSize, tx);
    if (inserted == stack.stackSize) tx.commit();
}
```

这段代码不会从原栈扣除物品。实际搬运请使用 ResourceHandlerUtil.move。可重写 isValid、getCapacity 和 onContentsChanged。每个修改过的槽位在根事务提交后回调一次。set 直接写入，只用于事务外初始化。serialize 和 deserialize 使用 ValueOutput 和 ValueInput，重载时要求槽位数一致。只保存已注册的持久化组件。

## 物品内部库存

在模组注册阶段将以下组件类型注册到 Registries.DATA_COMPONENT_TYPE。BAG_ITEM 为模组的背包物品实例。

```java
static final DataComponentType<ItemContainerContents> CONTENTS =
        DataComponentType.<ItemContainerContents>builder()
                .persistent(ItemContainerContents.CODEC).build();

static void registerCapabilities(RegisterCapabilitiesEvent event) {
    event.registerItem(Capabilities.Item.ITEM,
            (stack, access) -> new ItemAccessItemHandler(access, CONTENTS, 9), BAG_ITEM);
}
```

ItemContainerContents 位于 net.minecraft.world.item.component，最多支持 256 个槽位。通过 ItemAccess.forHandlerIndex(inventory, index).getCapability(Capabilities.Item.ITEM) 查询，返回 null 表示当前物品未提供库存。内部物品变动会通过 exchange 写回外层槽位。堆叠容器默认平均分配操作量，使用 oneByOne() 可以只处理一个容器。

- forHandlerIndex 允许替换产物放入其他槽，forHandlerIndexStrict 限制在原槽。放不下时 exchange 回滚。
- forStack 仅允许同物品的数量和属性变动。已在库存中的物品应使用槽位访问，避免绕开库存日志。
- forPlayerSlot 接受主背包索引。forPlayerInteraction 使用 R196 当前手持槽，创造模式保留原物品。forPlayerCursor 要求传入当前打开的 Container。
- Capabilities.Item.BLOCK 使用 Direction，默认允许代理。ENTITY 无方向，ENTITY_AUTOMATION 使用 Direction，二者单独注册。ITEM 的上下文为 ItemAccess。提供者按 [能力系统](capabilities.md) 的规则注册。

运行 `sh gradlew eventLaunchTest` 验证测试模组的库存序列化、组件、能力查询及事务回滚。

## MITE 容器和自动化

方块库存使用目标方块被访问的一面。例如从上方漏斗向下输入物品时查询目标的 UP 面。

```java
var target = world.getCapability(Capabilities.Item.BLOCK, pos, Direction.UP);
int moved = ResourceHandlerUtil.move(source, target, item -> true, 1, null);
```

- 箱子、陷阱箱和各材质箱子通过原有开箱判定解析双箱。两半共享槽位事务。保险箱保留 MITE 原有的自动提取限制。
- 熔炉及其材质变种、酿造台使用 ISidedInventory 的槽位与存取限制。null 方向表示内部访问。模组自动化应传入具体方向。
- 漏斗、发射器和投掷器开放库存。漏斗和投掷器优先查询能力。命中后即使拒绝搬运也不会再尝试旧接口。没有能力时沿用 MITE 原有逻辑。发射器保留物品专用发射行为。
- 运输矿车、漏斗矿车同时开放 ENTITY 与 ENTITY_AUTOMATION。玩家只开放 ENTITY，包含主背包和装备栏。
- 模组自定义容器可在 RegisterCapabilitiesEvent 中返回 VanillaContainerWrapper.of(inventory) 或 new WorldlyContainerWrapper(sided, side)。内置提供者排在模组提供者之后。返回 null 会继续查找，需要明确拒绝时返回 EmptyResourceHandler.instance()。
- 包装器在根事务提交时写回原版容器，事务内请通过处理器读写。不要在同一事务中直接修改底层 IInventory。

临时服务端测试使用 `sh gradlew checkDimensionStorage -x checkDatagenRelease`，覆盖新存档和重开。

## 能量和流体

能源类位于 `net.neoforged.neoforge.transfer.energy`，储罐与桶位于 `net.neoforged.neoforge.transfer.fluid`。方块和实体通过 Capabilities.Energy 或 Capabilities.Fluid 的 BLOCK、ENTITY 配合 Direction 查询，物品使用 ITEM 和 ItemAccess。存储实例由模组持有，查询时复用同一个实例。

```java
var battery = new SimpleEnergyHandler(100000, 1000, 500);
var tanks = new FluidStacksResourceHandler(2, 4000);
var water = FluidResource.of(Fluids.WATER);
try (var tx = Transaction.openRoot()) {
    if (EnergyHandlerUtil.move(generator, battery, 500, tx) == 500
            && ResourceHandlerUtil.move(source, tanks, water::equals, 1000, tx) == 1000) {
        tx.commit();
    }
}
```

SimpleEnergyHandler 的后两个参数限制每次输入和输出。储罐构造参数为槽数和单槽容量。两类存储都支持 serialize 和 deserialize，模组负责接入存档。ItemAccessEnergyHandler 使用整数数据组件，ItemAccessFluidHandler 使用 SimpleFluidContent 组件。需要保存时给组件注册持久化 Codec。

流体类型在 `net.minecraft.world.level.material`。在 RegisterEvent 中注册自定义流体，也可使用 DeferredRegister.create(Registries.FLUID, namespace)。

```java
event.register(Registries.FLUID, Identifier.parse("example:oil"), Fluid::new);
```

内置 minecraft:empty、minecraft:water、minecraft:lava 和 neoforge:milk。流体身份包括注册对象与数据组件，数量由 FluidStack 或处理器保存。联机双方的流体注册及标签需要一致。旧的 `new Fluid()` 仍只提供储运身份。需要世界流动时，按[阶段 44 示例](fluids-plan.md) 注册 `BaseFlowingFluid` 和一个无物品形态的 `LiquidBlock`。

一桶为 FluidInstance.BUCKET_VOLUME（1000）。铁、铜、银、金、古代金属、秘银、艾德曼桶支持水、岩浆和牛奶。石桶内容物与带额外流体组件的液体不会被普通桶接受。自定义流体通过模组总线 `RegisterFluidBucketsEvent.register(empty, fluid, filled)` 逐个指定支持的材质，未配对的桶拒绝接收。模组可以通过 RegisterCapabilitiesEvent 注册自己的处理器。

```java
var access = ItemAccess.forHandlerIndex(inventory, slot);
boolean exchanged = FluidUtil.interactWithFluidHandler(access, tanks, null);
```

每次操作一个容器，优先装入，再尝试排空。换桶需要支持替换物品的槽位，裸 ItemStack 不支持改变物品类型。模组可在服务端交互事件中调用带玩家、世界、位置、方向及事务参数的重载。它不会自动接管右键行为。

## 世界流体

`world.getFluidState(pos)` 和 `blockState.getFluidState()` 读取源头、横流和下落形态。水、岩浆保留原生取放和经验规则。机器使用以下方法操作自定义流体。世界操作在服务端自行打开根事务，拒绝已有事务，单次只处理一桶。可取的自定义源头和实现 `BucketPickup` 的含液方块可以被抽取。下落和横流不能装桶。

```java
boolean placed = FluidUtil.tryPlaceFluid(tanks, world, pos, ETCHANT.get());
boolean recovered = FluidUtil.tryPickupFluid(tanks, world, pos);
```

机器配方可用 `SizedFluidIngredient.CODEC` 读取 `{"ingredient":{"tag":"example:etchants"},"amount":250}`。精确资源匹配时把 `tag` 改为 `id`，可附加组件。用 `cost.test(stack)` 预览，生产时在同一个事务中执行 `cost.extract(tanks, index, tx)` 和产物插入，全部成功后提交。见 [ExampleFluids.process](../tests/mods/highway/HighwayMod.java)。

## 存档和菜单槽位

ItemStacksResourceHandler、SimpleEnergyHandler、FluidStacksResourceHandler 都实现了 `net.neoforged.neoforge.common.util.ValueIOSerializable`。使用 AttachmentType.serializable 可以让附件加载时先创建新的处理器，再读入各自的内容。每个工厂必须返回独立实例，保持槽位数和储罐数与存档兼容。

```java
static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "example");

static final Supplier<AttachmentType<ItemStacksResourceHandler>> STOCK =
        TYPES.register("stock", () -> AttachmentType.serializable(holder ->
                new ItemStacksResourceHandler(9) {
                    @Override
                    protected void onContentsChanged(int index, ItemStack previous) {
                        holder.syncData(STOCK);
                    }
                }).build());
```

在模组初始化时调用 TYPES.register(modBus)。从持有者调用 getData(STOCK) 取得库存。可变附件内部发生修改时，在提交回调中通知持有者。syncData 会标记区块或方块实体需要保存，只有配置了附件同步处理器才会发送附件数据。存档序列化本身不会向其他玩家公开库存。详见 [Attachments](attachments.md)。

在 MITE Container 子类中绑定处理器槽位。客户端和服务端应使用相同的布局及槽位顺序。

```java
addSlotToContainer(new ResourceHandlerSlot(inventory, 0, 8, 18));
addSlotToContainer(new ResourceHandlerSlot(inventory, inventory::set, 1, 26, 18));
```

构造器参数依次为处理器、可选的直接写入函数、处理器索引、横坐标和纵坐标。自定义处理器需要提供 IndexModifier。直接写入用于菜单同步，请勿把它暴露为自动化入口。使用原版 getStack、putStack、decrStackSize 和 onSlotChanged 操作槽位。菜单原地修改栈后应调用 onSlotChanged，底层槽位已经变化时旧副本会被丢弃。先加入 Container 再调用 setLocked。

## 缓存与诊断

固定漏斗分别缓存输入和输出方块能力。位置、方向或世界变化时重建缓存，方块能力失效时重新查询。矿车和其他移动实体每次重新查找。模组提供者改变可用性时应调用 world.invalidateCapabilities(pos)。重复进入同一方块、能力、位置和上下文的提供者查询会报错，转发链最多允许 64 层。

管理员可以执行以下命令。

```text
/fish transfer inspect block 8 190 8
/fish transfer inspect player LampProbe
/fish transfer inspect entity 42
/fish transfer inspect hand
/fish transfer dump
```

inspect 会查询实际能力，仅读取数量和容量。方块查询限已加载位置，按六个方向列出。每个处理器最多显示前 12 个槽位。手持物品使用副本。模组应让提供者和查询方法无副作用。如需只看注册信息，可用 /fish capabilities inspect。

dump 默认生成 debug/transfer/providers.json 和 conflicts.json，可用 -Dfish.transfer.reportDir 调整。后者记录同一目标上的后续提供者，正常回退也会出现。按提供者顺序检查哪些模组先返回非空结果。

## 发布验收

`sh gradlew checkTransferRelease` 覆盖事务、菜单槽位、模组启动、临时服务端重开和本机双客户端。运行 `sh tests/worldgen-loom/release.sh --offline` 还会用 intermediary 和 Yarn 两套映射验证外部工程编译、数据生成、重映射及启动。离线运行需要已缓存的依赖和相邻的 fish-loom 工程。
