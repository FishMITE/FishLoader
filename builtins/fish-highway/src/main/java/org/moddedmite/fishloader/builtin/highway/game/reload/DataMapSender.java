package org.moddedmite.fishloader.builtin.highway.game.reload;

import net.minecraft.Packet250CustomPayload;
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
        if (!(player.playerNetServerHandler.netManager instanceof TcpConnection)) return;
        if (ReloadSync.start(player.playerNetServerHandler.netManager)) return;
        var sender = (org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender) player.playerNetServerHandler.netManager;
        DataMapSync.frames(HighwayResourceReload.snapshot(), bytes -> {
            if (!sender.highway$sendBuiltin(DataMapSync.CHANNEL, bytes))
                player.playerNetServerHandler.sendPacketToPlayer(new Packet250CustomPayload(DataMapSync.CHANNEL, bytes));
        });
    }

    static void broadcast() {
        var server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            for (var player : java.util.List.copyOf(server.getConfigurationManager().playerEntityList)) enqueue((ServerPlayer) player);
            event(server,null);
        }
    }
}
