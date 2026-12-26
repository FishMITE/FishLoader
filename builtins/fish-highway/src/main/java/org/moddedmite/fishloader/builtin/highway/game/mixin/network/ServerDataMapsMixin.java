package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.INetworkManager;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.DataMapSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class ServerDataMapsMixin {
    @Inject(method = "initializeConnectionToPlayer", at = @At("RETURN"))
    private void highway$sendMaps(INetworkManager connection, ServerPlayer player, CallbackInfo ci) {
        DataMapSender.send(player);
    }
}
