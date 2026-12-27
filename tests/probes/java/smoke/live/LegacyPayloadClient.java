package smoke.live;

import net.minecraft.Packet2ClientProtocol;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Simulate a pre-Payload client without changing the registry or mod checks. */
@Mixin(Packet2ClientProtocol.class)
public class LegacyPayloadClient {
    @Inject(method = "writePacketData", at = @At("HEAD"))
    private void legacyLogin(CallbackInfo ci) {
        if (Boolean.getBoolean("probe.legacyPayload")) {
            ((RegistryHandshake.PayloadPeer) (Object) this).getSignatures().remove(RegistryHandshake.PAYLOAD);
        }
    }
}
