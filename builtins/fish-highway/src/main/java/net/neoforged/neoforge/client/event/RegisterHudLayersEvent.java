package net.neoforged.neoforge.client.event;

import java.util.*;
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
    public record Entry(String name, HudLayer layer) {}

    // Each vanilla draw site has its own ordered list. Insertions relative to a mod layer stay at that site.
    private final Map<String, List<Entry>> groups;
    private RegisterHudLayersEvent(Map<String, List<Entry>> groups) { this.groups = groups; }

    public static List<Entry> collect(HudLayer vanilla) {
        return collectLayers(vanilla).get(VANILLA);
    }

    public static Map<String, List<Entry>> collectLayers(HudLayer vanilla) {
        var groups = new LinkedHashMap<String, List<Entry>>();
        groups.put(VANILLA, new ArrayList<>(List.of(new Entry(VANILLA, vanilla))));
        for (var id : VanillaHudLayers.ALL)
            groups.put(id, new ArrayList<>(List.of(new Entry(id, (gui, tick) -> {}))));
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
