package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "stopServer", at = @At("RETURN"))
    private void highway$closeListeners(CallbackInfo ci) {
        var worlds = ((MinecraftServer) (Object) this).worldServers;
        if (worlds != null) for (var world : worlds)
            if (world != null) CapabilityListenerHolder.of(world).close();
    }

    @Inject(method = "loadAllWorlds", at = @At("HEAD"))
    private void highway$checkRegistryKeys(CallbackInfo ci) {
        WorldRegistryValidator.requireReady();
    }
}
