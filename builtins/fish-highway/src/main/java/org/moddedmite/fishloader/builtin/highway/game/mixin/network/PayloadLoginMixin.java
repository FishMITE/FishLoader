package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import java.io.IOException;
import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetLoginHandler.class)
public abstract class PayloadLoginMixin extends NetHandler {
    @Unique private boolean highway$supported;
    @Shadow public abstract void raiseErrorAndDisconnect(String reason);

    @Inject(method = "handleClientProtocol", at = @At("RETURN"))
    private void highway$protocol(Packet2ClientProtocol packet, CallbackInfo ci) {
        highway$supported = ((RegistryHandshake.PayloadPeer) packet).getSignatures().contains(RegistryHandshake.PAYLOAD);
    }

    @Inject(method = "initializePlayerConnection", at = @At("HEAD"), cancellable = true)
    private void highway$negotiate(CallbackInfo ci) {
        try {
            if (!PayloadSession.of(getNetManager()).begin(highway$supported)) ci.cancel();
            else if (getNetManager() instanceof TcpConnection && !ReloadSync.supported(getNetManager())
                    && (!HighwayResourceReload.registrySignatures().isEmpty() || HighwayResourceReload.requiresTagSync() || HighwayResourceReload.requiresDefinitionSync()))
                throw new IOException("Save requires Fish server data synchronization");
        } catch (IOException | RuntimeException ex) {
            highway$reject(ex);
            ci.cancel();
        }
    }

    @Override public void handleCustomPayload(Packet250CustomPayload packet) {
        if (!PayloadSession.CHANNEL.equals(packet.channel)) {
            super.handleCustomPayload(packet);
            return;
        }
        try {
            PayloadSession.of(getNetManager()).loginFrame(packet.data, this::raiseErrorAndDisconnect, this);
        } catch (IOException | RuntimeException ex) {
            highway$reject(ex);
        }
    }

    @Unique private void highway$reject(Exception ex) {
        PayloadSession.of(getNetManager()).close();
        raiseErrorAndDisconnect("Fish payload: " + ex.getMessage());
    }
}
