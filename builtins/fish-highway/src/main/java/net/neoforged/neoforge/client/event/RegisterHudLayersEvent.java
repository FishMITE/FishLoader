package net.neoforged.neoforge.client.event;

import java.util.*;
import net.minecraft.GuiIngame;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

/** R196 renders the base overlay as one layer. Anchors must already exist. */
public final class RegisterHudLayersEvent extends Event implements IModBusEvent {
    public static final String VANILLA = "minecraft:hud";
    @FunctionalInterface
    public interface HudLayer { void render(GuiIngame gui, float partialTick); }
    public record Entry(String name, HudLayer layer) {}

    private final List<Entry> entries;
    private RegisterHudLayersEvent(List<Entry> entries) { this.entries = entries; }

    public static List<Entry> collect(HudLayer vanilla) {
        var entries = new ArrayList<Entry>();
        entries.add(new Entry(VANILLA, vanilla));
        ModEvents.broadcast(() -> new RegisterHudLayersEvent(entries));
        return List.copyOf(entries);
    }

    public void registerBelowAll(String id, HudLayer layer) { insert(0, id, layer); }
    public void registerAboveAll(String id, HudLayer layer) { insert(entries.size(), id, layer); }
    public void registerBelow(String other, String id, HudLayer layer) { insert(index(other), id, layer); }
    public void registerAbove(String other, String id, HudLayer layer) { insert(index(other) + 1, id, layer); }

    private int index(String id) {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).name().equals(id)) return i;
        throw new IllegalArgumentException("Unknown HUD anchor " + id);
    }

    private void insert(int index, String id, HudLayer layer) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || entries.stream().anyMatch(e -> e.name().equals(id)))
            throw new IllegalArgumentException("Invalid or duplicate HUD layer " + id);
        entries.add(index, new Entry(id, Objects.requireNonNull(layer)));
    }
}
