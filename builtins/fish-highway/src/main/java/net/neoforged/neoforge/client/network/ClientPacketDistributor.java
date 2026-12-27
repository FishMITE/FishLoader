package net.neoforged.neoforge.client.network;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;

public final class ClientPacketDistributor {
    private ClientPacketDistributor() {}

    public static void sendToServer(CustomPacketPayload payload, CustomPacketPayload... more) {
        var handler = net.minecraft.Minecraft.getMinecraft().getNetHandler();
        if (handler == null) throw new IllegalStateException("No active connection");
        var session = PayloadSession.of(handler.getNetManager());
        session.send(PacketFlow.SERVERBOUND, payload);
        for (var next : more) session.send(PacketFlow.SERVERBOUND, next);
    }
}
