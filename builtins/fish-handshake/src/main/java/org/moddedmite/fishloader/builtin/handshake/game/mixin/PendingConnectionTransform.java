package org.moddedmite.fishloader.builtin.handshake.game.mixin;

import net.minecraft.NetLoginHandler;
import net.minecraft.Packet;
import net.minecraft.Packet2ClientProtocol;
import net.xiaoyu233.fml.network.FMLClientProtocol;
import net.xiaoyu233.fml.network.LoginModCheck;
import net.xiaoyu233.fml.util.Constants;
import org.moddedmite.fishloader.builtin.handshake.HandshakeSettings;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetLoginHandler.class)
public abstract class PendingConnectionTransform {
    @Shadow public abstract void raiseErrorAndDisconnect(String reason);

    @Inject(method = "handleClientProtocol", at = @At("HEAD"), cancellable = true)
    private void checkClientMods(Packet2ClientProtocol packet, CallbackInfo ci) {
        var protocol = (FMLClientProtocol) packet;
        var reason = LoginModCheck.check(protocol, HandshakeSettings.allowClientMods());
        if (reason.isPresent()) {
            raiseErrorAndDisconnect(reason.get());
            ci.cancel();
        } else if (!RegistryHandshake.of(Packet.class).missingMaps(protocol.getSignatures()).isEmpty()) {
            String missing = RegistryHandshake.of(Packet.class).missingMaps(protocol.getSignatures()).getFirst();
            raiseErrorAndDisconnect((missing.startsWith("fish-registry/") ? "Missing required world registry " :
                    missing.startsWith("fish-attachment/") ?
                    "Missing required attachment " : "Missing required data map ") + missing);
            ci.cancel();
        } else if (!protocol.getSignatures().contains(Constants.LOGIN_SIGNATURE)
                || !RegistryHandshake.of(Packet.class).accepts(protocol.getSignatures())) {
            raiseErrorAndDisconnect("Fish Highway 协议或方块、物品、统计注册表不一致");
            ci.cancel();
        }
    }
}
