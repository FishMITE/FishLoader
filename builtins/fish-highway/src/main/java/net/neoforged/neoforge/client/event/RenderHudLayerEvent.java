package net.neoforged.neoforge.client.event;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.*;
import net.minecraft.GuiIngame;

public abstract class RenderHudLayerEvent extends Event {
    private final GuiIngame gui;
    private final float partialTick;
    private final Identifier name;
    private RenderHudLayerEvent(GuiIngame gui, float partialTick, Identifier name) {
        this.gui = gui;
        this.partialTick = partialTick;
        this.name = name;
    }
    public GuiIngame getGui() { return gui; }
    public float getPartialTick() { return partialTick; }
    public Identifier getName() { return name; }

    public static final class Pre extends RenderHudLayerEvent implements ICancellableEvent {
        public Pre(GuiIngame gui, float partialTick, Identifier name) { super(gui, partialTick, name); }
    }

    public static final class Post extends RenderHudLayerEvent {
        public Post(GuiIngame gui, float partialTick, Identifier name) { super(gui, partialTick, name); }
    }
}
