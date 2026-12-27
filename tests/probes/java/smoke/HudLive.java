package smoke;

import net.fabricmc.api.ClientModInitializer;
import net.neoforged.neoforge.client.event.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class HudLive implements ClientModInitializer {
    private int phase, ticks, screens;
    private boolean verified;

    public static boolean received, large;
    private static java.util.concurrent.CompletableFuture<?> suggestions;

    public static boolean checkCommands(net.minecraft.NetClientHandler connection) {
        if (suggestions == null) {
            var state = ((org.moddedmite.fishloader.builtin.highway.game.commands.network.ClientCommandState.Holder)
                    connection).fish$commandState();
            if (state.suggestionBox().dispatcher().getRoot().getChildren().isEmpty()) return false;
            var sender = (org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender) connection.getNetManager();
            suggestions = state.requestSuggestions("/he", packet -> {
                if (!sender.highway$sendBuiltin(packet.channel, packet.data))
                    throw new AssertionError("Suggestion payload not negotiated");
            });
        }
        if (!suggestions.isDone()) return false;
        suggestions.join();
        return true;
    }
    private static final java.util.Set<String> notices = new java.util.HashSet<>();

    public static void checkRoutes(boolean observer) {
        var expected = observer ? java.util.Set.of("all", "near", "tracking", "self", "chunk")
                : java.util.Set.of("all", "self", "chunk", "dimension");
        if (!notices.equals(expected)) throw new AssertionError("Payload routes " + notices + " expected " + expected);
        System.out.println("Payload routes verified " + notices);
    }

    static final class ProbeScreen extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<DimensionLive.ProbeMenu> {
        boolean sent;
        ProbeScreen(DimensionLive.ProbeMenu menu, net.minecraft.InventoryPlayer inv, String title) { super(menu, inv, title); }
        protected void drawGuiContainerBackgroundLayer(float partial, int x, int y) {}
        public void updateScreen() {
            super.updateScreen();
            if (!sent && menu.value.get() == 70000 && menu.getSlot(0).getHasStack()) {
                if (menu.getSlot(0).getStack().getItem() != DimensionLive.TOKEN.get()) throw new AssertionError("Menu stack");
                sendMenuButton(17);
                sent = true;
            }
            if (sent && menu.value.get() == -1) {
                System.out.println("Menu round trip verified");
                mc.thePlayer.closeScreen();
            }
        }
    }

    public void onInitializeClient() {
        var menus = net.neoforged.neoforge.client.registries.DependentDeferredRegister.createMenuScreens("dimension_live");
        menus.registerScreen(DimensionLive.MENU, ProbeScreen::new);
        menus.register(ModEvents.get("dimension_live"));
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent.class, event ->
                event.register(DimensionLive.Notice.TYPE, net.neoforged.neoforge.network.registration.HandlerThread.NETWORK,
                        (msg, ctx) -> {
                            var worker = Thread.currentThread();
                            ctx.enqueueWork(() -> {
                                if (Thread.currentThread() == worker) throw new AssertionError("No thread handoff");
                                if (msg.text().equals("雪".repeat(32000))) large = true;
                                else if (!notices.add(msg.text())) throw new AssertionError("Duplicate notice");
                            }).join();
                        }));
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent.class, event ->
                event.register(DimensionLive.Echo.TYPE, (msg, ctx) -> {
                    if (!ctx.flow().isClientbound() || received || msg.value() != ctx.player().entityId)
                        throw new AssertionError("Wrong payload recipient");
                    received = true;
                    System.out.println("Payload round trip verified");
                }));
        EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> ticks++);
        EVENT_BUS.addListener(ScreenEvent.Opening.class, e -> screens++);
        ModEvents.get("dimension_live").addListener(RegisterHudLayersEvent.class, e -> {
            e.registerBelow(RegisterHudLayersEvent.VANILLA, "probe:before", (gui,t) -> step(0));
            e.registerAbove(RegisterHudLayersEvent.VANILLA, "probe:after", (gui,t) -> step(2));
            e.registerAboveAll("probe:cancel", (gui,t) -> { throw new AssertionError("HUD veto"); });
        });
        EVENT_BUS.addListener(RenderHudLayerEvent.Pre.class, e -> {
            if (e.getName().equals("probe:cancel")) e.setCanceled(true);
        });
        EVENT_BUS.addListener(RenderHudLayerEvent.Post.class, e -> {
            if (e.getName().equals(RegisterHudLayersEvent.VANILLA)) step(1);
            if (e.getName().equals("probe:cancel")) throw new AssertionError("Canceled post");
        });
        EVENT_BUS.addListener(RenderHudEvent.Post.class, e -> {
            step(3);
            phase = 0;
            if (!verified && ticks > 0 && screens > 0) {
                verified = true;
                System.out.println("HUD events verified");
            }
        });
    }

    private void step(int expected) {
        if (phase++ != expected) throw new AssertionError("HUD order " + expected);
    }
}
