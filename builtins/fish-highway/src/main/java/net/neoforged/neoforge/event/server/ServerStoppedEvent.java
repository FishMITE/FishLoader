package net.neoforged.neoforge.event.server;

import net.minecraft.server.MinecraftServer;

public final class ServerStoppedEvent extends ServerLifecycleEvent {
    public ServerStoppedEvent(MinecraftServer server) { super(server); }
}
