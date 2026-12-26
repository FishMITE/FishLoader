package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.*;
import net.minecraft.GuiIngame;

public abstract class RenderHudLayerEvent extends Event {
    private final GuiIngame gui;
    private final float partialTick;
    private final String name;
    private RenderHudLayerEvent(GuiIngame gui, float partialTick, String name) {
        this.gui = gui;
        this.partialTick = partialTick;
        this.name = name;
    }
    public GuiIngame getGui() { return gui; }
    public float getPartialTick() { return partialTick; }
    public String getName() { return name; }

    public static final class Pre extends RenderHudLayerEvent implements ICancellableEvent {
        public Pre(GuiIngame gui, float partialTick, String name) { super(gui, partialTick, name); }
    }

    public static final class Post extends RenderHudLayerEvent {
        public Post(GuiIngame gui, float partialTick, String name) { super(gui, partialTick, name); }
    }
}
