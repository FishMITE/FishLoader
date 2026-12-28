package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import java.io.IOException;
import net.minecraft.ISaveHandler;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "stopServer", at = @At("RETURN"))
    private void highway$closeListeners(CallbackInfo ci) {
        HighwayResourceReload.close(this);
        var worlds = ((MinecraftServer) (Object) this).worldServers;
        if (worlds != null) for (var world : worlds)
            if (world != null) CapabilityListenerHolder.of(world).close();
    }

    @ModifyVariable(method = "loadAllWorlds", at = @At("STORE"), ordinal = 0, order = 900)
    private ISaveHandler highway$openData(ISaveHandler storage) throws IOException {
        HighwayResourceReload.open(this, ((HighwayResourceReload.SaveDirectory) storage).highway$dataDirectory());
        return storage;
    }

    @Inject(method = "loadAllWorlds", at = @At("HEAD"))
    private void highway$checkRegistryKeys(CallbackInfo ci) {
        WorldRegistryValidator.requireReady();
    }
}
