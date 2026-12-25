package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.ILogAgent;
import net.minecraft.NetHandler;
import net.minecraft.Packet;
import net.minecraft.TcpConnection;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.net.Socket;

@Mixin(TcpConnection.class)
public abstract class TcpRegistryMixin {
    @Unique private final RegistryConnection highway$connection = new RegistryConnection();

    @Redirect(method = "readPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Packet;readPacket(Lnet/minecraft/ILogAgent;Ljava/io/DataInput;ZLjava/net/Socket;)Lnet/minecraft/Packet;"))
    private Packet highway$read(ILogAgent log, DataInput input, boolean server, Socket socket) throws IOException {
        return server ? Packet.readPacket(log, input, true, socket) : highway$connection.read(log, input, socket);
    }

    @Redirect(method = "sendPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Packet;writePacket(Lnet/minecraft/Packet;Ljava/io/DataOutput;)V"), require = 2, allow = 2)
    private void highway$write(Packet packet, DataOutput output) throws IOException {
        highway$connection.write(packet, output);
    }

    @Redirect(method = {"readPacket", "processReadPackets"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Packet;processPacket(Lnet/minecraft/NetHandler;)V"), require = 2, allow = 2)
    private void highway$process(Packet packet, NetHandler handler) {
        highway$connection.process(packet, handler);
    }
}
