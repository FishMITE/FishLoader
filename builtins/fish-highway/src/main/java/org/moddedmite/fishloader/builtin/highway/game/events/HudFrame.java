package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.resources.Identifier;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.GuiIngame;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent.Entry;
import net.neoforged.neoforge.client.event.RenderHudLayerEvent;

import static net.neoforged.neoforge.client.gui.VanillaGuiLayers.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** The game controls visibility and layout. Skip only the draw calls of canceled inline sections. */
public final class HudFrame {
    private final GuiIngame gui;
    private final float tick;
    private final Map<Identifier, List<Entry>> groups;
    private final Consumer<Entry> renderCustom;
    private Identifier active;
    private boolean visible = true;
    private boolean accepted;
    private boolean hotbarVisible, hotbarAccepted;

    public HudFrame(GuiIngame gui, float tick, Map<Identifier, List<Entry>> groups, Consumer<Entry> renderCustom) {
        this.gui = gui;
        this.tick = tick;
        this.groups = groups;
        this.renderCustom = renderCustom;
    }

    public void draw(Identifier id, Runnable original) {
        Entry entry = begin(id);
        if (entry != null) entry.renderAnchor(original, renderCustom);
        end(id, entry != null);
    }

    private Entry begin(Identifier id) {
        for (var entry : groups.get(id)) {
            if (entry.name().equals(id))
                return EVENT_BUS.post(new RenderHudLayerEvent.Pre(gui, tick, id)).isCanceled() ? null : entry;
            custom(entry);
        }
        throw new IllegalStateException("Missing HUD anchor " + id);
    }

    private void end(Identifier id, boolean drawn) {
        if (drawn) EVENT_BUS.post(new RenderHudLayerEvent.Post(gui, tick, id));
        boolean above = false;
        for (var entry : groups.get(id)) {
            if (above) custom(entry);
            if (entry.name().equals(id)) above = true;
        }
    }

    private void custom(Entry entry) {
        if (EVENT_BUS.post(new RenderHudLayerEvent.Pre(gui, tick, entry.name())).isCanceled()) return;
        renderCustom.accept(entry);
        EVENT_BUS.post(new RenderHudLayerEvent.Post(gui, tick, entry.name()));
    }

    public boolean visible() { return visible; }

    public void start(Identifier id) {
        active = id;
        Entry entry = begin(id);
        accepted = entry != null;
        // Inline sections interleave state, profiler calls and geometry. Invoking
        // their original enables subsequent native draws, never replays the section.
        visible = false;
        if (accepted) entry.renderAnchor(() -> visible = true, renderCustom);
    }

    // The two hotbar textures precede the crosshair, but the nine item draws follow the status bars.
    public void crosshair() {
        hotbarVisible = visible;
        hotbarAccepted = accepted;
        start(CROSSHAIR);
    }

    public void section(String name) {
        if (name.equals("chat")) return; // wrapped outside the translated chat matrix
        finish();
        switch (name) {
            case "bossHealth" -> start(BOSS_OVERLAY);
            case "armor" -> start(ARMOR_LEVEL);
            case "health" -> start(PLAYER_HEALTH);
            case "food" -> start(FOOD_LEVEL);
            case "mountHealth" -> start(VEHICLE_HEALTH);
            case "air" -> start(AIR_LEVEL);
            case "actionBar" -> {
                active = HOTBAR;
                visible = hotbarVisible;
                accepted = hotbarAccepted;
            }
            case "jumpBar", "expBar" -> {
                draw(CONTEXTUAL_INFO_BAR_BACKGROUND, () -> {});
                start(CONTEXTUAL_INFO_BAR);
            }
            case "expLevel" -> start(EXPERIENCE_LEVEL);
            case "playerList" -> start(TAB_LIST);
        }
    }

    public void endSection() {
        if (!CHAT.equals(active)) finish();
    }

    public void finish() {
        if (active == null) return;
        end(active, accepted);
        active = null;
        visible = true;
    }
}
