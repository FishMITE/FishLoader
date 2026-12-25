package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.IntegratedServer;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    @Inject(method = "loadAllWorlds", at = @At("HEAD"))
    private void highway$checkRegistryKeys(CallbackInfo ci) {
        WorldRegistryValidator.requireReady();
    }
}
