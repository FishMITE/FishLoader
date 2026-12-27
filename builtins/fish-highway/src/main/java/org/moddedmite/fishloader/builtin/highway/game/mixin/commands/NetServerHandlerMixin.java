package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.NetServerHandler;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.ServerPlayer;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ServerCommandNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class NetServerHandlerMixin {
    @Shadow
    public ServerPlayer playerEntity;

    @ModifyConstant(method = "handleChat", constant = @Constant(intValue = 100))
    private int fish$expandServerChatLimit(int original) {
        return 256;
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void fish$handleCommandPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        if (ServerCommandNetwork.handleCustomPayload(this.playerEntity, packet)) {
            ci.cancel();
        }
    }
}
