package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;

public abstract class PlayerContainerEvent extends net.neoforged.bus.api.Event {
    private final EntityPlayer viewer;
    public EntityPlayer getEntity() { return viewer; }
    private final Container container;
    protected PlayerContainerEvent(EntityPlayer player, Container menu) {
        viewer = player;
        container = menu;
    }
    public Container getContainer() { return container; }
    public static final class Open extends PlayerContainerEvent {
        public Open(EntityPlayer player, Container menu) { super(player, menu); }
    }
    public static final class Close extends PlayerContainerEvent {
        public Close(EntityPlayer player, Container menu) { super(player, menu); }
    }
}
