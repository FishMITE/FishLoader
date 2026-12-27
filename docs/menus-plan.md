# 阶段 41 · MenuType、MenuProvider、容器与 GUI 注册及同步

**状态　41A–O 已接入。** 目标是让外部模组注册一个切割机菜单，玩家右键后能放入原料、启动加工、查看进度、取走产物。专服与单机共用开窗流程。两个玩家查看同一台机器时共享库存与进度，各自保有自己的窗口、背包和鼠标持物。

## 模组怎么用

对照本地 NeoForge 26.4.x 的 `MenuType`、`IMenuTypeExtension`、`MenuProvider`、`ServerPlayer.openMenu`、`MenuScreens` 和 `DependentDeferredRegister.MenuScreen`。该分支用客户端注册表 `MENU_SCREEN` 绑定界面。首版采用同名依赖注册，旧教程里的 `RegisterMenuScreensEvent` 暂不另设入口。

可运行示例见 [CutterMenu](../tests/mods/worldgen/CutterMenu.java) 和 [CutterClient](../tests/mods/worldgen/CutterClient.java)。测试模组中潜行右键熔炉，打开附加的切割机。两个槽位和待取产物独立于原版熔炉库存，附件随方块实体保存。测试世界需装入[阶段 39](recipes-plan.md) 的切割配方和报价数据。放入铜锭后点击 Start，默认每批 2 枚，耗时 80 tick。配置文件为 `config/worldgen_example-synced.json`。示例未处理拆除熔炉时附件库存的掉落，测试结束前请取空。

公共 API 用法如下。公共入口声明菜单，客户端入口单独引用 GUI。沿用 [WorldgenMod](../tests/mods/worldgen/WorldgenMod.java) 的模组 ID 与资源命名空间。

```java
// 公共类 WorkshopMenus
static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, "workshop");
static final DeferredHolder<MenuType<?>, MenuType<CutterMenu>> CUTTER =
        MENUS.register("cutter", () -> IMenuTypeExtension.create(CutterMenu::new));

// 在 onInitialize 中
MENUS.register(ModEvents.get("worldgen_example"));
```

```java
// 单独的 ClientModInitializer.onInitializeClient
var screens = DependentDeferredRegister.createMenuScreens("workshop");
screens.registerScreen(WorkshopMenus.CUTTER, CutterScreen::new);
screens.register(ModEvents.get("worldgen_example"));
```

```java
// 在服务端方块交互中调用。machine 是从当前世界取出的切割机实例
OptionalInt window = player.openMenu(new MenuProvider() {
    public String getDisplayName() { return "切割机"; }

    public AbstractContainerMenu createMenu(int id, InventoryPlayer inv, EntityPlayer viewer) {
        return machine.canUse(viewer) ? new CutterMenu(id, inv, machine) : null;
    }

    public void writeClientSideData(ServerPlayer viewer, AbstractContainerMenu menu,
                                    RegistryFriendlyByteBuf out) throws IOException {
        out.writeVarInt(machine.xCoord);
        out.writeVarInt(machine.yCoord);
        out.writeVarInt(machine.zCoord);
    }
});
```

`CutterMenu(id, inv, machine)` 绑定真实库存。`CutterMenu(id, inv, buf)` 读取坐标，创建同样大小的空库存和整数数组。两者调用同一个布局方法。客户端不要求方块实体已经加载。没有额外参数的背包可用 `new MenuType<>(BagMenu::new)` 和 `new SimpleMenuProvider(factory, title)`。

## 对象与边界

| 对象 | 实例归属 | Fish 的实现选择 |
| --- | --- | --- |
| `MenuType<M>` | 两端启动时注册一次 | 资源 ID 标识菜单种类，工厂只用于构造客户端菜单，公共类不能引用 GUI |
| `MenuProvider` | 服务端按交互提供 | 决定玩家能否打开、绑定哪份库存、标题及一次性参数 |
| `AbstractContainerMenu` | 每个观看者两端各一个 | 继承 R196 `net.minecraft.Container`，保留 `Slot`、`InventoryPlayer`、空栈 `null` 与原生点击事务 |
| `IInventory` 或 `ItemStacksResourceHandler` | 机器或背包持有 | 负责真实库存与持久化。复用 [ResourceHandlerSlot](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/transfer/item/ResourceHandlerSlot.java) 和 [Transfer](transfer.md) |
| `AbstractContainerScreen<M>` | 物理客户端每次打开时创建 | 继承 `GuiContainer`，渲染菜单数据，提交按钮意图 |

实现放在必需的 `fish-highway`，沿用 `fish-events` 的总线与界面事件。[fish-menu](../builtins/fish-menu/builtin.json) 是可选的客户端主菜单模组，关闭它不影响容器。保留 R196 的类名、字符串标题和绘制方法，暂不迁移现代文本组件、FeatureFlags 和整套渲染 API。原版箱子、工作台、熔炉和已有模组自发的开窗包沿用旧路径。

## 41A–C · 公共注册与容器

- **41A　类型表。** 增加 `Registries.MENU`、`BuiltInRegistries.MENU` 和 `MenuType<M extends AbstractContainerMenu>`。按阶段 39 的类型表接入 [RegistryBootstrap](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java)、`RegisterEvent`、`DeferredRegister`、冻结和诊断。类型分普通二参工厂与 `IMenuTypeExtension.create(ExtendedMenuSupplier)` 三参工厂。后者接收有界 `RegistryFriendlyByteBuf`，允许 Fish 缓冲区的 `IOException`。不占用 `Packet100OpenWindow` 的数字类型。
- **41B　服务端入口。** 增加 `MenuConstructor`、`MenuProvider`、`SimpleMenuProvider` 和 `IMenuProviderExtension.writeClientSideData`。通过 [HighwayConstructors](../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java) 的扩展接口路径让 `ServerPlayer.openMenu(provider)` 在编译与运行时都可用，返回 `OptionalInt`。拒绝打开时为空，成功值是本次窗口号。首版替换旧窗口时显式关闭，暂不支持跳过鼠标重置。补齐公共导出与映射。
- **41C　菜单基类。** `super(type, id, inventory)` 调用 R196 的 `super(inventory.player)`，设置 `windowId`，提供 `getType`、`containerId`、`addSlot`、`addStandardInventorySlots`。把 `canInteractWith`、`transferStackInSlot`、`onContainerClosed` 分别桥接到 `stillValid`、`quickMoveStack`、`removed`，基类负责一次原生清理。保留 final 的 `slotClick`、拖拽和 MITE 锁槽逻辑。移动辅助方法采用左闭右开区间，遵守槽位接收规则、堆叠上限及取出回调。

**验收**　公共模组可以注册普通菜单和带坐标的菜单，专服能构造菜单并查到类型。两个观看者的菜单实例不同，机器库存相同。

## 41D–F · 客户端注册与 GUI

- **41D　客户端表。** 建立 `ClientRegistries.MENU_SCREEN`、`BuiltInClientRegistries.MENU_SCREEN` 和 `DependentDeferredRegister.createMenuScreens(namespace)`。用 `holder.key()` 提取同名 ID，声明期不调用 `get()`。仅在物理客户端将该表加入延迟注册预检，公共表发布后单独派发客户端表的 `RegisterEvent` 并冻结，早于 `FMLClientSetupEvent`。不加入公共 lookup、数据包、标签或登录摘要。专服启动路径不解析界面类。
- **41E　类型安全绑定。** 提供 `registerScreen(holder, constructor)`、`MenuScreens.getConstructor(type)` 和 `ScreenConstructor<M,S>`。检查命名空间、重复或晚注册、无对应菜单的界面。冻结时报告缺少绑定的菜单 ID 与声明来源，开窗前确保每个公共菜单都能找到界面。每次创建新界面，禁止复用旧实例。
- **41F　可绘制的界面。** 提供 `MenuAccess<M>` 和 `AbstractContainerScreen<M>`，构造器接收菜单、玩家背包和标题。保留 `GuiContainer` 的定位、槽位绘制、悬停、键鼠、缩放与关闭逻辑，提供背景、标签和按钮示例。通过 `Minecraft.displayGuiScreen` 进入已有 [ScreenEvent.Opening/Closing](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/ClientEvents.java)，不重复派发。

**验收**　由独立客户端入口注册切割机界面。客户端能按 `workshop:cutter` 找到正确构造器。专服无需 GUI 注册，禁用 `fish-menu` 仍可运行。

## 41G–I · 服务端开窗与客户端安装

- **41G　开窗前检查。** 仅在服务端游戏线程和 PLAY 连接上执行。调用 R196 的 `incrementWindowID` 复用 1–100 循环编号，0 保留给玩家背包。检查 provider 返回的玩家、类型、窗口号、槽位数、数据项数和 `stillValid`。构造阶段不扣物、不登记观看者。普通工厂拒绝非空参数。校验和编码成功后才替换旧容器，失败释放候选资源，避免对未安装菜单调用会丢弃鼠标持物的原生关闭逻辑。
- **41H　开窗消息。** 有自定义菜单时，将排序后的公共菜单 ID 与工厂类型纳入 [RegistryLayout](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 校验，并协商必需的 PLAY 通道。用 `fish:menu_open` 下发窗口号、连接内递增的打开序号、类型 ID、标题、两种计数和一次性参数。序号区分窗口号回绕后的 Fish 消息。标题上限 512 UTF-8 字节，参数上限 8 KiB，整帧遵守 [Payload](payload.md) 上限。两端均校验长度与完整消费，单机内存连接也走编解码。
- **41I　安装顺序。** 服务端先发开窗帧，再安装 `player.openContainer` 并调用 `addCraftingToCrafters(player)`。客户端在游戏线程同步构造菜单，验证类型、玩家、窗口、槽位及数据项计数，随后创建 GUI。R196 的 `GuiContainer.initGui` 会设置 `openContainer`，显示后核实实际界面仍绑定同一个菜单。事件取消或替换为无关界面时回送匹配窗口的关闭通知，保留替换界面。协议不一致则报告菜单 ID 与失败字段并终止错误连接。

**发包顺序需专门处理。** [PayloadSession.submit](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/PayloadSession.java) 在已有分片积压时会暂存小包。R196 添加监听器立即发 `104` 全量库存和 `103` 鼠标持物，客户端会忽略不属于当前窗口的库存。为开窗使用内部限定的单帧发送入口，经过相同的通道、方向、编码和流量检查后直接进入原生连接发送队列，排在首批槽位包前。开窗参数必须自足，不能依赖尚在排队的模组消息。其他 Payload 保持原顺序。

**验收**　积压大包时打开有物品的机器，首次显示就有正确库存。取消一次开窗后能立即重开，迟到的关闭通知不能关掉新窗口。

## 41J–L · 库存、整数与按钮

| 内容 | 传输方式 | 生效范围 |
| --- | --- | --- |
| 坐标、标题、布局参数 | `fish:menu_open` | 每次开窗一次 |
| 槽位、鼠标持物、点击和事务确认 | R196 `104 / 103 / 102 / 106` | 当前玩家的原生容器 |
| 进度、时长、能量、工作状态 | `fish:menu_data` | 按观看者发送完整初值和变更项 |
| 启动、停止、模式选择 | `fish:menu_button` | 客户端只发送窗口号、打开序号和按钮 ID |

- **41J　槽位。** 复用 `ICrafting`、`detectAndSendChanges`、`sendContainerAndContentsToPlayer` 及现有物品映射。服务端处理自定义菜单点击前校验当前窗口、有效性及槽位范围，保留原生拖拽和窗外点击的特殊值。拒绝时沿用原生事务纠正或关闭失效窗口。输出槽拒绝手放、拖入和 Shift 放入。服务端和客户端使用同一布局，包括机器槽、主背包和快捷栏。初版建议最多 256 个槽位。
- **41K　整数同步。** 实现 `DataSlot.standalone/forContainer/shared`、`ContainerData`、`SimpleContainerData`、`addDataSlot/addDataSlots`。R196 的 `Packet105UpdateProgressbar` 读写有符号 short，自定义菜单改用完整 32 位整数。每个菜单独立记录上次已发值，首次全发含零值，以后按索引批量发变化项，最多 256 项。客户端先验证窗口、序号、索引和重复项，再整批应用。原版进度包保持原样。
- **41L　按钮。** 界面提供 `sendMenuButton(id)`，服务端派发到当前菜单的 `clickMenuButton(player, id)`。校验发送者、窗口、序号、距离、权限、机器状态和允许的按钮。忽略旧窗口操作。加工前查询当前配方和真实库存，检查余量，事务提交后再同步。按钮不得上传目标坐标、物品、数量或加工结果。原生附魔包不能绕过按钮校验。

**验收**　两个玩家同时开窗，A 放入原料、B 启动加工，双方看到相同库存和进度。用额外的计数项验证 `0 → 70000 → -1` 完整往返，不必延长加工时间。A 关闭后 B 仍能取出产物。重复点击启动不会重复扣料。

## 41M–O · 生命周期与示例

- **41M　关闭与事件。** 新增服务端 `PlayerContainerEvent.Open/Close`，先覆盖自定义菜单。安装并登记监听器后发 Open。手动关闭、切换容器、超距、机器移除、死亡、跨维度和断线统一解除监听、清理菜单及同步缓存，Close 每次只发一次。R196 两端的 `handleCloseWindow` 都未比对窗口号，为涉及自定义菜单的关闭包补充匹配检查。保留原生鼠标持物处理，机器库存留在机器，临时槽由菜单按业务返还。原生包只携带窗口号，不能获得 Fish 序号的保护。
- **41N　切割机示例。** 在测试模组串联 [阶段 39 配方](recipes-plan.md)、[阶段 40 配置](config-plan.md) 和 [库存附件](attachments.md)。用输入槽、只取输出槽、进度条与启动按钮演示。机器在服务端按世界 tick 加工一次，不能按观看者 tick 加速。开工时按最新配方与配置确定本批成本和时长，记录已扣输入与待产出结果，输出满时等待。下一批重新查询。客户端只画服务端发来的实际数值，无需接收整份机器配方表。
- **41O　交付。** 补齐模组公共 API 导出、事件清单、客户端入口示例和迁移说明。已有 `Container` 可先提取共用槽位布局，再迁入 `AbstractContainerMenu`，原 `GuiContainer` 可实现 `MenuAccess` 或迁到新基类。迁完删除该菜单自己的开窗包与重复同步。纯本地设置页继续使用 `GuiScreen`，无需注册菜单。原版和旧模组入口不标弃用。

## 验证与实现差异

- `checkReloadLogin` 复用 [DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 和 [HudLive](../tests/probes/java/smoke/HudLive.java)，两个客户端各开一个测试菜单，读取额外参数、首槽物品和 70000，点击后接收 -1 并关闭。上面各节的验收目标还包括人工场景，例如共享机器、取消界面、断线与单机。
- `PlayerContainerEvent` 由 Highway 提供，直接继承总线 Event。订阅具体 Open 或 Close，用 getEntity 和 getContainer 取得玩家和容器。
- 打开序号由进程内原子计数器分配。原生 101 关闭包在两端校验当前窗口号，包括原版窗口。提供者创建的候选菜单应保持无副作用，只有已安装菜单才执行 removed。
- 已有菜单迁移时，先把槽位构造提取到两端共用的方法。把 canInteractWith 改为 stillValid，把 transferStackInSlot 改为 quickMoveStack。把额外清理放到 removed，无需再次调用原生关闭逻辑。旧 GUI 保留背景绘制，改为接收工厂传入的菜单实例并实现 MenuAccess。
