package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import net.minecraft.*;
import net.minecraft.network.protocol.PacketFlow;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class ServerPayloadMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void highway$local(CallbackInfo ci) {
        var network = ((NetServerHandler)(Object)this).netManager;
        if (network instanceof MemoryConnection) PayloadSession.of(network).activate();
    }

    @Inject(method = {"handleWindowClick", "handleBlockDestroy", "handleRightClick", "handleCreativeSetSlot"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void highway$waitForData(CallbackInfo ci) {
        if (ReloadSync.waiting(((NetServerHandler)(Object)this).netManager)) ci.cancel();
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void highway$receive(Packet250CustomPayload packet, CallbackInfo ci) {
        if (ReloadSync.ACK.equals(packet.channel)) {
            ReloadSync.acknowledge(((NetServerHandler)(Object)this).netManager, packet.data);
            ci.cancel();
            return;
        }
        if (!PayloadSession.CHANNEL.equals(packet.channel)) return;
        ci.cancel();
        var handler = (NetServerHandler)(Object)this;
        PayloadSession.of(handler.netManager).receive(packet.data, PacketFlow.SERVERBOUND,
                handler.playerEntity, handler::kickPlayerFromServer, handler);
    }
}
