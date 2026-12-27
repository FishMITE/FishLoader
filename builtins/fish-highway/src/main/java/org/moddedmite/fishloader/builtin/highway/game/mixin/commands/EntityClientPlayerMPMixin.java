package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.EntityClientPlayerMP;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityClientPlayerMP.class)
public abstract class EntityClientPlayerMPMixin {
    @Inject(method = "sendChatMessage(Ljava/lang/String;Z)V", at = @At("HEAD"), cancellable = true)
    private void fish$runClientCommand(String message, boolean permissionOverride, CallbackInfo ci) {
        if (message != null && message.startsWith("/") && ClientCommandHandler.runCommand(message.substring(1))) {
            ci.cancel();
        }
    }
}
