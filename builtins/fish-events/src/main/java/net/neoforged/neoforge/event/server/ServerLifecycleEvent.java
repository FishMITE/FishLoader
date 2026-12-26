package net.neoforged.neoforge.event.server;

import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.*;

public abstract class ServerLifecycleEvent extends Event {
    private final MinecraftServer server;

    protected ServerLifecycleEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() { return server; }
}
