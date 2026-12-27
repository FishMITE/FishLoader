package net.neoforged.neoforge.network.handling;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public interface IPayloadContext {
    net.minecraft.NetHandler listener();
    net.minecraft.EntityPlayer player();
    PacketFlow flow();
    ConnectionProtocol protocol();
    void finishCurrentTask(net.minecraft.server.network.ConfigurationTask.Type type);
    void reply(CustomPacketPayload payload);
    void disconnect(String reason);
    CompletableFuture<Void> enqueueWork(Runnable task);
    <T> CompletableFuture<T> enqueueWork(Supplier<T> task);
}
