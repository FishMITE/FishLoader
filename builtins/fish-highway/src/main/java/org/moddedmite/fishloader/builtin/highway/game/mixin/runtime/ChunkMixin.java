package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Chunk;
import net.minecraft.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Chunk.class)
public abstract class ChunkMixin {
    // Keep R196's empty-chunk and missing-section handling. Use the section's combined 12-bit read.
    @Inject(method = "getBlockID", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockLSBArray:[B", ordinal = 0))
    private void highway$readBlock(int x, int y, int z, CallbackInfoReturnable<Integer> result,
                                   @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(x & 15, y & 15, z & 15));
    }

    @Inject(method = "getBlockIDOptimized", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockLSBArray:[B"))
    private void highway$readPackedBlock(int xz, int y, CallbackInfoReturnable<Integer> result,
                                         @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(xz & 15, y & 15, (xz >>> 4) & 15));
    }
}
