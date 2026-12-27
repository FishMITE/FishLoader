package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({TcpConnection.class, MemoryConnection.class})
public abstract class PayloadConnectionMixin implements PayloadSession.Access,
        org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender {
    public boolean highway$sendBuiltin(String channel, byte[] bytes) {
        return org.moddedmite.fishloader.builtin.highway.game.network.BuiltinPayload.send(highway$session, channel, bytes);
    }
    @Unique private final PayloadSession highway$session = new PayloadSession((INetworkManager)(Object)this);
    public PayloadSession highway$payloads() { return highway$session; }

    @Inject(method = "processReadPackets", at = @At("HEAD"))
    private void highway$tick(CallbackInfo ci) { highway$session.tick(); }

    @Inject(method = {"networkShutdown", "serverShutdown", "closeConnections"}, at = @At("HEAD"))
    private void highway$closed(CallbackInfo ci) { highway$session.close(); }
}
