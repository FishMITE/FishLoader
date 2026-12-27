package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.Packet250CustomPayload;
import net.minecraft.ServerPlayer;
import net.minecraft.TcpConnection;
import net.minecraft.server.MinecraftServer;

public final class DataMapSender {
    private DataMapSender() {}

    public static void send(ServerPlayer player) {
        if (!(player.playerNetServerHandler.netManager instanceof TcpConnection)) return;
        var sender = (org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender) player.playerNetServerHandler.netManager;
        DataMapSync.frames(DataMapPacks.snapshot(), bytes -> {
            if (!sender.highway$sendBuiltin(DataMapSync.CHANNEL, bytes))
                player.playerNetServerHandler.sendPacketToPlayer(new Packet250CustomPayload(DataMapSync.CHANNEL, bytes));
        });
    }

    static void broadcast() {
        var server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null)
            for (var player : server.getConfigurationManager().playerEntityList) send((ServerPlayer) player);
    }
}
