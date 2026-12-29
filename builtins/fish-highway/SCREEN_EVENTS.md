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

以下事件都提供可取消的 `Pre` 和只读的 `Post`。取消当前 Pre 会跳过对应处理和 Post。

| 事件 | 数据与行为 |
| --- | --- |
| `MouseButtonPressed`、`MouseButtonReleased` | `getMouseX()`、`getMouseY()`、`getButton()`。左键优先命中最晚添加的按钮。取消按下后，后续拖动和释放仍会发事件，但不会传给下层控件。 |
| `MouseDragged` | 额外提供 `getDragTime()`，单位为毫秒。 |
| `MouseScrolled` | `getScrollDelta()` 为当前滚轮事件的原始增量，通常每格为 ±120。 |
| `KeyPressed`、`KeyReleased` | `getKeyCode()` 使用游戏的 LWJGL 键码。 |
| `CharacterTyped` | `getCharacter()` 为可打印字符。只有字符的输入不会额外发出键码 0 的按键事件。 |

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

## 提示框

继续使用 `ItemTooltipEvent` 改物品说明文本。以下 `RenderTooltipEvent` 子事件通过 `NeoForge.EVENT_BUS` 处理 `GuiContainer` 绘制的非空提示框，包含物品和纯文字提示。自绘菜单的独立提示框不经过此方法。

| 事件 | 使用方式 |
| --- | --- |
| `Pre` | 用 `setX`、`setY` 移动定位点，游戏随后计算偏移和边缘避让。取消后跳过渲染、Color 和 Post。 |
| `Color` | 用 `setBackground`、`setBorderStart`、`setBorderEnd` 修改 ARGB 颜色。 |
| `Post` | 绘制完成后可追加图标。与 Color 一样，`getX/Y` 表示最终文字起点，`getWidth/Height` 不含边框和内边距。 |

`getLines()` 提供只读文本快照。纯文字提示的 `getItemStack()` 返回 null，非槽位提示的 `getSlot()` 也可能为空。

```java
NeoForge.EVENT_BUS.addListener(RenderTooltipEvent.Color.class, event -> {
    if (event.getItemStack() == null) return;
    event.setBackground(0xEA101722);
    event.setBorderStart(0xFF63C5FF);
    event.setBorderEnd(0xFF204070);
});
```

## HUD 图层

`net.neoforged.neoforge.client.gui.VanillaHudLayers` 定义了以下 18 个图层。挂在某个图层旁的回调只在游戏进入该绘制分支时运行，例如骑马时跳跃条可能取代经验条。部分分支即使没有像素可画也会触发事件。

| 内容 | 常量 |
| --- | --- |
| 暗角、南瓜头、视野变暗、符文门 | `VIGNETTE`、`PUMPKIN_BLUR`、`VISION_DIM`、`RUNEGATE_EFFECT` |
| 快捷栏、准星、Boss 血条 | `HOTBAR`、`CROSSHAIR`、`BOSS_OVERLAY` |
| 护甲、血量、食物、坐骑血量、氧气 | `ARMOR_LEVEL`、`PLAYER_HEALTH`、`FOOD_LEVEL`、`VEHICLE_HEALTH`、`AIR_LEVEL` |
| 跳跃蓄力、经验条、等级数字 | `JUMP_METER`、`EXPERIENCE_BAR`、`EXPERIENCE_LEVEL` |
| 侧边计分板、聊天、玩家列表 | `SCOREBOARD_SIDEBAR`、`CHAT`、`PLAYER_LIST` |

在客户端初始化时向模组总线注册 `RegisterHudLayersEvent`，向游戏总线注册 `RenderHudLayerEvent`。以下示例用文字替换玩家血条。图层 ID 必须全局唯一，`registerAbove` 和 `registerBelow` 可以引用已经注册的模组图层。

```java
modBus.addListener(RegisterHudLayersEvent.class, event ->
    event.registerAbove(VanillaHudLayers.PLAYER_HEALTH, "example:health", (gui, tick) -> {
        Minecraft mc = Minecraft.getMinecraft();
        mc.fontRenderer.drawStringWithShadow("HP " + mc.thePlayer.getHealth(), 8, 8, 0xFF6666);
    }));
NeoForge.EVENT_BUS.addListener(RenderHudLayerEvent.Pre.class, event -> {
    if (VanillaHudLayers.PLAYER_HEALTH.equals(event.getName())) event.setCanceled(true);
});
```

- 取消单层 Pre 会跳过该层绘制和 Post，仍会执行它上下的自定义图层。取消不会自动移动其他栏位。
- `HOTBAR` 的 Pre 在快捷栏背景前触发，Post 在物品绘制后触发。期间准星、Boss 栏和状态栏各自独立，取消快捷栏不会隐藏它们。
- 保留 `RegisterHudLayersEvent.VANILLA`（`minecraft:hud`）作为原版整体入口。取消该层会同时跳过内部图层及其附加内容，`registerAboveAll` 和 `registerBelowAll` 注册的外部图层仍然执行。
- 取消 `RenderHudEvent.Pre` 会跳过整个 HUD 和所有附加图层。
