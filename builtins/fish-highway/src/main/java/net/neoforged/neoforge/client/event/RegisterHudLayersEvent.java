package net.neoforged.neoforge.client.event;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.minecraft.GuiIngame;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import org.moddedmite.fishloader.api.event.ModEvents;

/** Register on the mod bus. Anchors must already exist. Child anchors follow vanilla visibility. */
public final class RegisterHudLayersEvent extends Event implements IModBusEvent {
    public static final String VANILLA = "minecraft:hud";
    @FunctionalInterface
    public interface HudLayer { void render(GuiIngame gui, float partialTick); }
    // Wrappers are built once on the mod bus. Bind the actual vanilla call only
    // while rendering its anchor, including nested renders of the same HUD.
    private static final class NativeLayer implements HudLayer {
        private Runnable draw;
        @Override public void render(GuiIngame gui, float tick) {
            if (draw == null) throw new IllegalStateException("HUD layer outside its draw site");
            draw.run();
        }
    }

    public static final class Entry {
        private final String name;
        private final NativeLayer original;
        private HudLayer layer;

        private Entry(String name, HudLayer layer) {
            this.name = name;
            this.layer = layer;
            original = layer instanceof NativeLayer nativeLayer ? nativeLayer : null;
        }

        public String name() { return name; }
        public HudLayer layer() { return layer; }

        public void renderAnchor(Runnable draw, Consumer<Entry> renderCustom) {
            if (layer == original) {
                draw.run();
                return;
            }
            Runnable previous = original.draw;
            original.draw = draw;
            try {
                renderCustom.accept(this);
            } finally {
                original.draw = previous;
            }
        }
    }

    // Each vanilla draw site has its own ordered list. Insertions relative to a mod layer stay at that site.
    private final Map<String, List<Entry>> groups;
    private RegisterHudLayersEvent(Map<String, List<Entry>> groups) { this.groups = groups; }

    public static Map<String, List<Entry>> collectLayers() {
        var groups = new LinkedHashMap<String, List<Entry>>();
        groups.put(VANILLA, new ArrayList<>(List.of(new Entry(VANILLA, new NativeLayer()))));
        for (var id : VanillaHudLayers.ALL)
            groups.put(id, new ArrayList<>(List.of(new Entry(id, new NativeLayer()))));
        ModEvents.broadcast(() -> new RegisterHudLayersEvent(groups));
        groups.replaceAll((id, entries) -> List.copyOf(entries));
        return Map.copyOf(groups);
    }

    public void registerBelowAll(String id, HudLayer layer) { insert(groups.get(VANILLA), 0, id, layer); }
    public void registerAboveAll(String id, HudLayer layer) {
        var root = groups.get(VANILLA);
        insert(root, root.size(), id, layer);
    }
    public void registerBelow(String other, String id, HudLayer layer) { relative(other, 0, id, layer); }
    public void registerAbove(String other, String id, HudLayer layer) { relative(other, 1, id, layer); }

    public void replaceLayer(String id, HudLayer replacement) {
        wrapLayer(id, previous -> replacement);
    }

    public void wrapLayer(String id, UnaryOperator<HudLayer> wrapper) {
        for (var entries : groups.values()) {
            for (var entry : entries) {
                if (entry.name.equals(id)) {
                    entry.layer = Objects.requireNonNull(wrapper.apply(entry.layer));
                    return;
                }
            }
        }
        throw new IllegalArgumentException("Unknown HUD layer " + id);
    }

    private void relative(String other, int offset, String id, HudLayer layer) {
        for (var entries : groups.values()) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).name().equals(other)) {
                    insert(entries, i + offset, id, layer);
                    return;
                }
            }
        }
        throw new IllegalArgumentException("Unknown HUD anchor " + other);
    }

    private void insert(List<Entry> entries, int index, String id, HudLayer layer) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || groups.values().stream().flatMap(List::stream).anyMatch(e -> e.name().equals(id)))
            throw new IllegalArgumentException("Invalid or duplicate HUD layer " + id);
        entries.add(index, new Entry(id, Objects.requireNonNull(layer)));
    }
}
