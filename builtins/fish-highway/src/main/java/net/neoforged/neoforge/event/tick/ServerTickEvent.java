package net.neoforged.neoforge.event.tick;

import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.*;

public abstract class ServerTickEvent extends Event {
    private final MinecraftServer server;
    private final BooleanSupplier hasTime;

    protected ServerTickEvent(BooleanSupplier hasTime, MinecraftServer server) {
        this.hasTime = hasTime;
        this.server = server;
    }

    public boolean hasTime() { return hasTime.getAsBoolean(); }
    public MinecraftServer getServer() { return server; }

    public static final class Pre extends ServerTickEvent {
        public Pre(BooleanSupplier hasTime, MinecraftServer server) { super(hasTime, server); }
    }

    public static final class Post extends ServerTickEvent {
        public Post(BooleanSupplier hasTime, MinecraftServer server) { super(hasTime, server); }
    }
}
