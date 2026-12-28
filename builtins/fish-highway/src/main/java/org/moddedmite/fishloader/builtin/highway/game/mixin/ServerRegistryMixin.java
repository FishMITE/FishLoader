package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class ServerRegistryMixin {
    @Inject(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/StatList;nopInit()V",
            shift = At.Shift.AFTER), require = 1)
    private static void highway$finishRegistries(CallbackInfo ci) {
        RegistryBootstrap.finish();
    }
}
