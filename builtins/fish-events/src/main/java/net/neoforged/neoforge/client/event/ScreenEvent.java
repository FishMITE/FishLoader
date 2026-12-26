package net.neoforged.neoforge.client.event;

import net.minecraft.GuiScreen;
import net.neoforged.bus.api.*;

public abstract class ScreenEvent extends Event {
    private final GuiScreen screen;
    private ScreenEvent(GuiScreen screen) { this.screen = screen; }
    public GuiScreen getScreen() { return screen; }

    public static final class Opening extends ScreenEvent implements ICancellableEvent {
        private GuiScreen next;
        public Opening(GuiScreen current, GuiScreen next) { super(current); this.next = next; }
        public GuiScreen getNewScreen() { return next; }
        public void setNewScreen(GuiScreen next) { this.next = next; }
    }
    public static final class Closing extends ScreenEvent {
        public Closing(GuiScreen current) { super(current); }
    }
}
