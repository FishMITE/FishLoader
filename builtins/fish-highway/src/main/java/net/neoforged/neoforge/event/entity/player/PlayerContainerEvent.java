package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;

public abstract class PlayerContainerEvent extends PlayerEvent {
    @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
    private final Container container;
    protected PlayerContainerEvent(ServerPlayer player, Container menu) {
        super(player);
        container = menu;
    }
    public Container getContainer() { return container; }
    public static final class Open extends PlayerContainerEvent {
        public Open(ServerPlayer player, Container menu) { super(player, menu); }
    }
    public static final class Close extends PlayerContainerEvent {
        public Close(ServerPlayer player, Container menu) { super(player, menu); }
    }
}
