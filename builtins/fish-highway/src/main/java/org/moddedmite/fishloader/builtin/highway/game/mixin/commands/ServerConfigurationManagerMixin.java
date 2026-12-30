package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.INetworkManager;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ServerCommandNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class ServerConfigurationManagerMixin {
    @Shadow
    public abstract ServerPlayer getPlayerForUsername(String username);

    @Inject(method = "initializeConnectionToPlayer", at = @At("RETURN"))
    private void fish$sendCommandsOnLogin(INetworkManager networkManager, ServerPlayer player, CallbackInfo ci) {
        ServerCommandNetwork.sendCommands(player);
    }

    @Inject(method = {"addOp", "removeOp"}, at = @At("RETURN"))
    private void fish$syncCommandsOnOpChange(String username, CallbackInfo ci) {
        ServerPlayer player = this.getPlayerForUsername(username);
        if (player != null) {
            ServerCommandNetwork.sendCommands(player);
        }
    }
}
