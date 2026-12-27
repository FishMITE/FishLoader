package net.neoforged.neoforge.event.tick;

import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.*;

public abstract class ServerTickEvent extends Event {
    private final MinecraftServer server;

    protected ServerTickEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() { return server; }

    public static final class Pre extends ServerTickEvent {
        public Pre(MinecraftServer value) { super(value); }
    }

    public static final class Post extends ServerTickEvent {
        public Post(MinecraftServer value) { super(value); }
    }
}
