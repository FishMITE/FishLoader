package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import net.minecraft.INetworkManager;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.reload.DataMapSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class ServerDataMapsMixin {
    @Inject(method = "initializeConnectionToPlayer", at = @At("RETURN"))
    private void highway$sendMaps(INetworkManager connection, ServerPlayer player, CallbackInfo ci) {
        DataMapSender.send(player);
        AttachmentNetwork.join(player, true);
    }

    @Inject(method = "transferPlayerToDimension", at = @At("RETURN"))
    private void highway$dimension(ServerPlayer player, int id, CallbackInfo ci) {
        AttachmentNetwork.join(player, false);
    }

    @Inject(method = "respawnPlayer", at = @At("RETURN"))
    private void highway$respawn(ServerPlayer old, int id, boolean keep,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<ServerPlayer> ci) {
        if (ci.getReturnValue() != null) AttachmentNetwork.join(ci.getReturnValue(), false);
    }
}
