package org.moddedmite.fishloader.builtin.highway.game.reload;

import net.minecraft.ServerPlayer;
import net.minecraft.TcpConnection;
import net.minecraft.server.MinecraftServer;

public final class DataMapSender {
    private DataMapSender() {}

    public static void send(ServerPlayer player) {
        enqueue(player);
        event(player.mcServer, player);
    }

    private static void event(MinecraftServer server, ServerPlayer player) {
        try {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.OnDatapackSyncEvent(
                    server.getConfigurationManager(), player));
        } catch (RuntimeException error) {
            System.getLogger("fish-highway").log(System.Logger.Level.ERROR, "Datapack sync event failed", error);
        }
    }

    private static void enqueue(ServerPlayer player) {
        if (player.playerNetServerHandler == null) return;
        var network = player.playerNetServerHandler.netManager;
        if (network instanceof TcpConnection) {
            if (!ReloadSync.start(network)) player.playerNetServerHandler.kickPlayerFromServer("Missing Fish reload channel");
        } else if (network instanceof net.minecraft.MemoryConnection) {
            network.addToSendQueue(new net.minecraft.Packet250CustomPayload(ReloadSync.LOCAL_TAGS, new byte[0]));
        }
    }

    static void broadcast() {
        var server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            for (var player : java.util.List.copyOf(server.getConfigurationManager().playerEntityList)) enqueue((ServerPlayer) player);
            event(server,null);
        }
    }
}
