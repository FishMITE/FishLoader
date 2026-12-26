package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.*;
import net.minecraft.GuiIngame;

public abstract class RenderHudEvent extends Event {
    private final GuiIngame gui;
    private final float partialTick;
    private RenderHudEvent(GuiIngame gui, float partialTick) {
        this.gui = gui;
        this.partialTick = partialTick;
    }
    public GuiIngame getGui() { return gui; }
    public float getPartialTick() { return partialTick; }

    public static final class Pre extends RenderHudEvent implements ICancellableEvent {
        public Pre(GuiIngame gui, float partialTick) { super(gui, partialTick); }
    }

    public static final class Post extends RenderHudEvent {
        public Post(GuiIngame gui, float partialTick) { super(gui, partialTick); }
    }
}
