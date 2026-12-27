package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.INetworkManager;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ServerCommandNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class ServerConfigurationManagerMixin {
    @Inject(method = "initializeConnectionToPlayer", at = @At("RETURN"))
    private void fish$sendCommandsOnLogin(INetworkManager networkManager, ServerPlayer player, CallbackInfo ci) {
        ServerCommandNetwork.sendCommands(player);
    }
}
