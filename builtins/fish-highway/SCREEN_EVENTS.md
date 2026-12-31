# FishHighway 界面事件

仅在客户端向 `NeoForge.EVENT_BUS` 注册 `net.neoforged.neoforge.client.event.ScreenEvent` 的具体子事件。下面的示例给主菜单加一个按钮，点击后打开模组提供的界面。

```java
import java.util.function.Function;
import net.minecraft.GuiButton;
import net.minecraft.GuiMainMenu;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientMenus {
    public static void register(Function<GuiScreen, GuiScreen> createMenu) {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, event -> {
            if (!(event.getScreen() instanceof GuiMainMenu menu)) return;
            var button = new GuiButton(1001, menu.width - 90, 10, 80, 20, "模组设置");
            event.addButton(button, () ->
                Minecraft.getMinecraft().displayGuiScreen(createMenu.apply(menu)));
        });
    }
}
```

## 生命周期

- `Opening` 在切换前触发。用 `getScreen()` 获取当前界面，`getNewScreen()` 获取目标界面，两者都可能为空。可以取消切换或调用 `setNewScreen(...)` 替换目标。切换获准且存在当前界面时触发 `Closing`。
- `Init.Pre` 在 `setWorldAndResolution` 更新尺寸后、清空原有按钮前触发。取消会保留原生按钮并跳过 `initGui()`，仍会触发 `Init.Post`。部分界面依赖 `initGui()` 初始化其他字段，通常在 Post 修改按钮更安全。
- `getButtons()` 返回原生和事件新增按钮的只读快照。可以修改按钮对象，也可以遍历快照调用 `removeButton(button)`。自绘菜单可能每帧重新计算原生控件的位置。
- `addButton(button, callback)` 按实例处理点击，同 ID 按钮可共存。`addButton(button)` 调用界面的 `actionPerformed`，需注意原版的 ID 分支。重新打开或调整尺寸时会清理上一次新增的按钮和回调。
- `Render.Pre` 在当前界面绘制前触发。正常顺序为界面绘制、绘制新增按钮、`Render.Post`。取消 Pre 会跳过这三步。坐标使用缩放后的界面像素，`getPartialTick()` 提供帧插值。

## 输入

以下输入都提供可取消的 `Pre`。取消当前 Pre 会跳过对应处理和 Post。Post 在界面处理之后触发，无法撤销已经发生的点击或文本修改。

| 事件 | 数据与行为 |
| --- | --- |
| `MouseButtonPressed`、`MouseButtonReleased` | `getMouseX()`、`getMouseY()`、`getButton()`。左键优先命中最晚添加的按钮。取消按下后，后续拖动和释放仍会发事件，但不会传给下层控件。 |
| `MouseDragged` | 额外提供 `getDragTime()`，单位为毫秒。 |
| `MouseScrolled` | `getScrollDelta()` 为当前滚轮事件的原始增量，通常每格为 ±120。 |
| `KeyPressed`、`KeyReleased` | `getKeyCode()` 使用游戏的 LWJGL 键码。取消 Post 可将按键标记为已处理。 |
| `Preedit` | 输入法组合期间，`getPreeditEvent()` 返回文本、选择起点和长度，清空时返回 null。实现 `PreeditEvent.Handler` 的界面可在 `preeditUpdated` 中返回 true 消费更新，此时跳过 Post。 |
| `CharacterTyped` | `getCharacter()` 为可打印字符。只有字符的输入不会额外发出键码 0 的按键事件。 |

R196 的鼠标回调没有返回值。`wasClickHandled()` 依据新增按钮、原生选中按钮、悬停槽位和界面切换判断，`wasReleaseHandled()` 依据捕获的按钮、槽位或已拦截的手势判断。自绘控件可在对应的 Post 调用 `setResult`，取值为该 Post 的 `Result.DEFAULT`、`FORCE_HANDLED` 或 `FORCE_UNHANDLED`。用 `getClickResult()` 和 `getReleaseResult()` 读取最终值。

启用 `allowUserInput` 的界面会将未消费的按下事件转给游戏按键绑定。R196 的生存背包和创造物品栏（全部标签页）自行处理快捷键，不再向游戏转发按下事件，避免移动、潜行或关闭后立即重开。释放仍会清除按住状态，避免按键卡住。输入法组合文本只经过 Preedit，提交后才进入字符输入。

R196 在同一次调用里处理按键和字符。两者同时存在时，先触发 KeyPressed.Pre，再触发 CharacterTyped.Pre，处理后按相反顺序触发 Post。任一 Pre 取消都会阻止这次联合输入。

鼠标按下、释放和拖动沿用 `GuiScreen.handleMouseInput()` 对坐标、触屏和 Mac 操作的处理。完全绕过该方法的自定义界面需自行处理这些输入。滚轮和键盘在游戏分发到界面时拦截。

## 容器和界面绘制

`ScreenEvent.Render.Background` 适合在面板与物品之间绘制装饰。`ScreenEvent.Render.Foreground` 适合绘制槽位高亮、容量等信息。容器绘制顺序如下。

1. `Pre` → 容器背景 → `Background`
2. 原生按钮、槽位、前景文字和拖动物品 → `Foreground`
3. 容器提示框 → 事件添加的按钮 → `Post`

两个阶段都使用屏幕左上角作为原点。通过 `net.neoforged.neoforge.client.extensions.IGuiContainerExtension` 获取 `getGuiLeft()`、`getGuiTop()`、`getGuiWidth()`、`getGuiHeight()` 和 `getContainer()`。`getHoveredSlot()` 在前景阶段可用，鼠标未指向槽位时返回 null。

```java
NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Foreground.class, event -> {
    if (!(event.getScreen() instanceof IGuiContainerExtension gui)) return;
    if (gui.getHoveredSlot() == null) return;
    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
        "槽位 " + gui.getHoveredSlot().slotNumber,
        gui.getGuiLeft(), gui.getGuiTop() - 10, 0xFFFFFF);
});
```

普通界面通过通用背景方法或内置菜单背景触发 Background，每帧最多一次。直接进入原版按钮绘制时也会补发。完全自绘且绕过这些路径的界面没有通用背景时机。普通界面的 Foreground 在界面绘制完成、事件按钮绘制之前触发。

## 客户端扩展

在客户端模组总线上监听 `RegisterClientExtensionsEvent`。同一对象只能注册一次。四种方法都接受对象或对应的 `Holder`，可以一次传入多个。通过扩展接口的 `of(...)` 查询，未注册时获得默认实现。

| 注册方法 | 查询方法 | R196 调用点 |
| --- | --- | --- |
| `registerItem` | `isItemRegistered` | `IClientItemExtensions` 控制掉落物上下浮动、提示字体和背景纹理 |
| `registerBlock` | `isBlockRegistered` | `IClientBlockExtensions` 接管方块击打、破坏粒子，返回 true 跳过原版粒子 |
| `registerMobEffect` | `isMobEffectRegistered` | `IClientMobEffectExtensions.isVisibleInInventory` 决定背包内效果的可见性和间距计算 |
| `registerFluid` | `isFluidRegistered` | `IClientFluidExtensions` 提供流体纹理、颜色、雾色和覆盖层控制 |

`ScreenEvent.RenderInventoryMobEffects` 在游戏总线上分发。R196 把状态栏放在背包左侧。`getAvailableSpace()` 给出可用宽度，`setCompact(true)` 隐藏文字并缩窄背景，`setHorizontalOffset(x)` 修改左边缘坐标。提示框命中区域随之移动，取消事件同时隐藏状态栏和对应提示。

模组总线的 `RegisterColorHandlersEvent.ColorResolvers` 用于注册群系颜色计算器。将同一 `ColorResolver` 传给 `BlockTintSources.register` 就能根据当前坐标的群系着色。`EntityRenderersEvent.CreateSkullModels` 在图层定义注册后触发，可为 R196 的 5 至 127 号头颅注册 `ModelSkeletonHead` 工厂或图层 ID，并指定可选的纹理路径。0 至 4 由游戏保留。

## 提示框

继续使用 `ItemTooltipEvent` 改物品说明文本。以下 `RenderTooltipEvent` 子事件通过 `NeoForge.EVENT_BUS` 处理 `GuiContainer` 绘制的非空提示框，包含物品和纯文字提示。自绘菜单的独立提示框不经过此方法。

| 事件 | 使用方式 |
| --- | --- |
| `GatherComponents` | 修改 `getTooltipElements()` 中的带格式字符串。`setMaxWidth` 指定换行宽度，非正数不限宽。取消或清空列表会跳过整个提示框。 |
| `Pre` | 用 `setX`、`setY` 移动定位点，`setFont` 同时改变测量、换行和绘制字体。可取消。 |
| `Texture` | `getOriginalTexture()` 读取物品扩展指定的纹理。`setTexture(Identifier.parse("example:textures/gui/tooltip.png"))` 让整张图片覆盖背景和边框，传 null 使用原生渐变。 |
| `Color` | 用 `setBackground`、`setBorderStart`、`setBorderEnd` 修改 ARGB 颜色。 |
| `Post` | 绘制完成后可追加图标。与 Color 一样，`getX/Y` 表示最终文字起点，`getWidth/Height` 不含边框和内边距。 |

`getComponents()` 在 Pre 提供只读文本快照，Texture、Color 和 Post 提供换行后的文本。`getFont()` 返回当前字体。纯文字提示的 `getItemStack()` 返回 null，非槽位提示的 `getSlot()` 也可能为空。

```java
NeoForge.EVENT_BUS.addListener(RenderTooltipEvent.Color.class, event -> {
    if (event.getItemStack() == null) return;
    event.setBackground(0xEA101722);
    event.setBorderStart(0xFF63C5FF);
    event.setBorderEnd(0xFF204070);
});
```

## HUD 图层

`net.neoforged.neoforge.client.gui.VanillaGuiLayers` 提供 24 个 `Identifier` 常量。下表列出 R196 已接入的绘制位置。没有对应绘制分支的图层仅提供注册名，不触发绘制回调。骑马时跳跃条与经验条共用上下文信息栏。

| 内容 | 常量 |
| --- | --- |
| 暗角、南瓜头、视野变暗、符文门 | `CAMERA_OVERLAYS`，之后为 `AFTER_CAMERA_DECORATIONS` |
| 快捷栏、准星、Boss 血条 | `HOTBAR`、`CROSSHAIR`、`BOSS_OVERLAY` |
| 护甲、血量、食物、坐骑血量、氧气 | `ARMOR_LEVEL`、`PLAYER_HEALTH`、`FOOD_LEVEL`、`VEHICLE_HEALTH`、`AIR_LEVEL` |
| 跳跃蓄力、经验条、等级数字 | `CONTEXTUAL_INFO_BAR_BACKGROUND`、`CONTEXTUAL_INFO_BAR`、`EXPERIENCE_LEVEL` |
| 侧边计分板、聊天、玩家列表 | `SCOREBOARD_SIDEBAR`、`CHAT`、`TAB_LIST` |

在客户端初始化时向模组总线注册 `RegisterHudLayersEvent`，向游戏总线注册 `RenderHudLayerEvent`。以下示例用文字替换玩家血条。图层 ID 必须全局唯一，`registerAbove` 和 `registerBelow` 可以引用已经注册的模组图层。

```java
modBus.addListener(RegisterHudLayersEvent.class, event ->
    event.replaceLayer(VanillaGuiLayers.PLAYER_HEALTH, (gui, tick) -> {
        Minecraft mc = Minecraft.getMinecraft();
        mc.fontRenderer.drawStringWithShadow("HP " + mc.thePlayer.getHealth(), 8, 8, 0xFF6666);
    }));
```

- `replaceLayer` 保留图层 ID 和相邻图层。`wrapLayer(id, original -> (gui, tick) -> { ... })` 按注册顺序嵌套包装，同一 ID 后注册的包装器在外层。
- 整体 HUD、独立方法绘制的图层和模组图层可以直接调用 `original.render(gui, tick)`。血条、快捷栏等内联图层会在进入绘制分支时执行包装器，调用 original 表示放行随后发生的原版绘制，多次调用也只画一次。需要在原版像素之后绘制时用 `registerAbove` 或该层的 Post。
- 取消单层 Pre 会跳过该层绘制和 Post，仍会执行它上下的自定义图层。取消不会自动移动其他栏位。
- `HOTBAR` 的 Pre 在快捷栏背景前触发，Post 在物品绘制后触发。期间准星、Boss 栏和状态栏各自独立，取消快捷栏不会隐藏它们。
- 保留 `RegisterHudLayersEvent.VANILLA`（`minecraft:hud`）作为原版整体入口。取消该层会同时跳过内部图层及其附加内容，`registerAboveAll` 和 `registerBelowAll` 注册的外部图层仍然执行。
- 取消 `RenderHudEvent.Pre` 会跳过整个 HUD 和所有附加图层。
