package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.Chunk;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Chunk.class)
public abstract class LightMixin {
    // Leave gap updates pending until the full neighborhood is resident.
    @Inject(method="updateSkylight",at=@At("HEAD"),cancellable=true)
    private void dimensions$defer(boolean force, CallbackInfoReturnable<Boolean> ci) {
        var chunk = (Chunk)(Object)this;
        var data=ExtendedChunk.of(chunk);
        if (data!=null) {
            if (chunk.isGapLightingUpdated) {
                data.relight();
                chunk.isGapLightingUpdated=false;
            }
            ci.setReturnValue(true);
            return;
        }
        if (!force && chunk.isGapLightingUpdated && chunk.worldObj.provider instanceof Dimensions.Provider
                && !chunk.worldObj.canUpdateLightByType(chunk.xPosition<<4,chunk.zPosition<<4))
            ci.setReturnValue(false);
    }
}
