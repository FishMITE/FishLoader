package smoke;

import net.fabricmc.api.ClientModInitializer;
import net.neoforged.neoforge.client.event.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class HudLive implements ClientModInitializer {
    private int phase, ticks, screens;
    private boolean verified;

    public void onInitializeClient() {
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
