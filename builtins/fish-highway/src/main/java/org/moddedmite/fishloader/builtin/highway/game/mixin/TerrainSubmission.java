package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Tessellator;
import org.moddedmite.fishloader.builtin.highway.game.client.model.TerrainFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Tessellator.class,net.minecraft.TessellatorMITE.class})
abstract class TerrainSubmission {
    @Inject(method="draw",at=@At("HEAD"))
    private void highway$capture(CallbackInfoReturnable<Integer> ci) {
        var batch=(Tessellator)(Object)this;
        // Preserve native byte accounting, reset and mid-buffer restart.
        if (TerrainFaces.capture(batch)) batch.vertexCount=0;
    }
}
