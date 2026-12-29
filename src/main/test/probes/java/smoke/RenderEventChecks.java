package smoke;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.IGuiContainerExtension;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.events.HudFrame;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.moddedmite.fishloader.builtin.highway.game.events.TooltipContext;

import static net.neoforged.neoforge.client.gui.VanillaHudLayers.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

final class RenderEventChecks extends GuiContainer {
    private final List<String> trace = new ArrayList<>();
    private final List<String> gradients = new ArrayList<>();

    private RenderEventChecks() {
        super(new Container(null) {
            @Override public boolean canInteractWith(EntityPlayer player) { return true; }
        });
    }
    private static final class Font extends FontRenderer {
        private Font() { super(null, null, null, false); }
        @Override public int getStringWidth(String text) { return text.length() * 6; }
        @Override public int drawStringWithShadow(String text, int x, int y, int color) { return 0; }
    }

    @Override public void drawDefaultBackground() {}
    @Override protected void drawGuiContainerBackgroundLayer(float tick, int x, int y) { trace.add("panel"); }
    @Override protected void drawGuiContainerForegroundLayer(int x, int y) { trace.add("labels"); }
    @Override protected void drawGradientRect(int x, int y, int right, int bottom, int from, int to) {
        gradients.add(from + "/" + to);
    }

    private static <T> T shell(Class<T> type) throws Exception {
        return type.cast(sun.reflect.ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type, Object.class.getDeclaredConstructor()).newInstance());
    }

    private void expect(String... expected) {
        if (!trace.equals(List.of(expected))) throw new AssertionError("Expected " + List.of(expected) + ", got " + trace);
        trace.clear();
    }

    static void verify(Minecraft mc) throws Exception {
        var menu = new RenderEventChecks();
        mc.thePlayer = shell(EntityClientPlayerMP.class);
        mc.thePlayer.inventory = new InventoryPlayer(mc.thePlayer);
        mc.fontRenderer = shell(Font.class);
        menu.setWorldAndResolution(mc, 320, 240);
        menu.container(mc);
        menu.tooltip();
        menu.hud(new GuiIngame(mc));
        System.out.println("Container, tooltip and HUD events verified");
    }

    private void container(Minecraft client) {
        var ext = (IGuiContainerExtension)(GuiContainer)this;
        if (ext.getGuiLeft() != 72 || ext.getGuiTop() != 37 || ext.getGuiWidth() != 176 || ext.getGuiHeight() != 166
                || ext.getContainer() != inventorySlots || ext.getHoveredSlot() != null) throw new AssertionError("Container access");
        EVENT_BUS.addListener(ScreenEvent.Render.Background.class, e -> trace.add("background " + e.getMouseX()));
        EVENT_BUS.addListener(ScreenEvent.Render.Foreground.class, e -> trace.add("foreground " + e.getMouseY()));
        EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> trace.add("post"));
        var hooks = ((ScreenHooks.Access)(GuiScreen)this).highway$screenHooks();
        hooks.render(client, 99, 57, .5F, () -> drawScreen(99, 57, .5F));
        expect("panel", "background 99", "labels", "foreground 57", "post");
    }

    private void tooltip() throws Exception {
        var item = shell(ItemStack.class);
        var slot = shell(Slot.class);
        EVENT_BUS.addListener(RenderTooltipEvent.Pre.class, e -> {
            trace.add("anchor " + e.getX());
            if (e.getItemStack() == null) {
                e.setCanceled(true);
                return;
            }
            if (e.getItemStack() != item || e.getSlot() != slot || !e.hasTitle()) throw new AssertionError("Item context");
            e.setX(40);
            e.setY(60);
        });
        EVENT_BUS.addListener(RenderTooltipEvent.Color.class, e -> {
            trace.add("color " + e.getX() + " " + e.getY());
            if (e.getBackground() != 0xEA100010) throw new AssertionError("Unexpected R196 background");
            e.setBackground(10);
            e.setBorderStart(20);
            e.setBorderEnd(30);
        });
        EVENT_BUS.addListener(RenderTooltipEvent.Post.class, e -> trace.add("post " + e.getWidth() + " " + e.getHeight()));
        ((TooltipContext)(GuiContainer)this).highway$withItem(item, slot, () -> func_102021_a(List.of("item", "line"), 8, 9, true));
        expect("anchor 8", "color 52 48", "post 24 20");
        if (!gradients.equals(List.of("10/10", "10/10", "10/10", "10/10", "10/10",
                "20/30", "20/30", "20/20", "30/30"))) throw new AssertionError("Tooltip gradients " + gradients);
        func_102021_a(List.of("hint"), 7, 2, false);
        expect("anchor 7");
        if (gradients.size() != 9) throw new AssertionError("Canceled tooltip drew a background");
    }

    private void hud(GuiIngame gui) {
        String root = RegisterHudLayersEvent.VANILLA;
        ModEvents.get("fishloader_lifecycle_probe").addListener(RegisterHudLayersEvent.class, e -> {
            e.registerBelow(PLAYER_HEALTH, "test:below", (g, t) -> trace.add("below"));
            e.registerAbove(PLAYER_HEALTH, "test:above", (g, t) -> trace.add("above " + t));
            e.registerAbove("test:above", "test:last", (g, t) -> { throw new AssertionError("Canceled layer"); });
            try {
                e.registerAboveAll(PLAYER_HEALTH, (g, t) -> {});
                throw new AssertionError("Duplicate accepted");
            } catch (IllegalArgumentException expected) {}
        });
        var groups = RegisterHudLayersEvent.collectLayers((g, t) -> {});
        if (groups.size() != VanillaHudLayers.ALL.size() + 1) throw new AssertionError("Missing anchor");
        EVENT_BUS.addListener(RenderHudLayerEvent.Pre.class, e -> {
            trace.add("+" + e.getName());
            if (e.getName().equals(root) || e.getName().equals(PLAYER_HEALTH) || e.getName().equals(HOTBAR)
                    || e.getName().equals("test:last")) e.setCanceled(true);
        });
        EVENT_BUS.addListener(RenderHudLayerEvent.Post.class, e -> trace.add("-" + e.getName()));
        EVENT_BUS.addListener(RenderHudEvent.Post.class, e -> trace.add("done"));
        gui.renderGameOverlay(.5F, false, 0, 0);
        expect("+" + root, "done");

        var frame = new HudFrame(gui, .5F, groups, entry -> entry.layer().render(gui, .5F));
        frame.start(HOTBAR);
        if (frame.visible()) throw new AssertionError("Hotbar background");
        frame.crosshair();
        if (!frame.visible()) throw new AssertionError("Crosshair");
        frame.section("bossHealth");
        frame.endSection();
        frame.section("armor");
        frame.section("health");
        if (frame.visible()) throw new AssertionError("Health");
        frame.section("food");
        if (!frame.visible()) throw new AssertionError("Food");
        frame.section("air");
        frame.endSection();
        frame.section("actionBar");
        if (frame.visible()) throw new AssertionError("Hotbar items");
        frame.endSection();
        if (!frame.visible()) throw new AssertionError("Leaked HUD state");
        expect("+" + HOTBAR, "+" + CROSSHAIR, "-" + CROSSHAIR, "+" + BOSS_OVERLAY, "-" + BOSS_OVERLAY,
                "+" + ARMOR_LEVEL, "-" + ARMOR_LEVEL, "+test:below", "below", "-test:below",
                "+" + PLAYER_HEALTH, "+test:above", "above 0.5", "-test:above", "+test:last",
                "+" + FOOD_LEVEL, "-" + FOOD_LEVEL, "+" + AIR_LEVEL, "-" + AIR_LEVEL);
        for (var name : List.of(EXPERIENCE_BAR, EXPERIENCE_LEVEL, VEHICLE_HEALTH, JUMP_METER, PLAYER_LIST)) {
            frame.section(switch (name) {
                case EXPERIENCE_BAR -> "expBar";
                case EXPERIENCE_LEVEL -> "expLevel";
                case VEHICLE_HEALTH -> "mountHealth";
                case JUMP_METER -> "jumpBar";
                default -> "playerList";
            });
            frame.finish();
            expect("+" + name, "-" + name);
        }
        frame.start(CHAT);
        frame.section("chat");
        frame.endSection();
        expect("+" + CHAT);
        frame.finish();
        expect("-" + CHAT);
        for (var name : List.of(VIGNETTE, PUMPKIN_BLUR, VISION_DIM, RUNEGATE_EFFECT, SCOREBOARD_SIDEBAR)) {
            frame.draw(name, () -> trace.add("draw"));
            expect("+" + name, "draw", "-" + name);
        }
    }
}
