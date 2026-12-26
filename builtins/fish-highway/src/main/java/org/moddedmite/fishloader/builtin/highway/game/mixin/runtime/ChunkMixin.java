package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Chunk;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.WideSection;
import net.minecraft.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Chunk.class)
public abstract class ChunkMixin {
    @Inject(method = "setBlockIDWithMetadata", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Chunk;getBlockMetadata(III)I"))
    private void highway$begin(int x, int y, int z, int id, int meta, int old,
                               CallbackInfoReturnable<Boolean> result, @Share("state") LocalRef<BlockState> pending) {
        var chunk = (Chunk) (Object) this;
        var state = StateWrite.take(chunk, x, y, z);
        if (state == null || state.isAir()) return;
        if (state.getBlock().blockID != id || state.getMetadata() != meta)
            throw new IllegalStateException("Unexpected nested state write");
        if (old == id && chunk.getBlockMetadata(x, y, z) == meta) {
            var section = (WideSection) (Object) chunk.getBlockStorageArray()[y >> 4];
            boolean changed = !section.highway$state(x, y & 15, z).equals(state);
            if (changed) {
                section.highway$store(x, y & 15, z, state);
                chunk.setChunkModified();
            }
            result.setReturnValue(changed);
        } else pending.set(state);
    }

    @Inject(method = "setBlockIDWithMetadata", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/ExtendedBlockStorage;setExtBlockMetadata(IIII)V"))
    private void highway$commit(int x, int y, int z, int id, int meta, int old,
                                CallbackInfoReturnable<Boolean> result, @Share("state") LocalRef<BlockState> pending,
                                @Local ExtendedBlockStorage section) {
        if (pending.get() != null)
            ((WideSection) (Object) section).highway$store(x, y & 15, z, pending.get());
    }

    // All four terrain providers finish their byte-backed base terrain here. Anvil loads use (World, int, int).
    @Inject(method = "<init>(Lnet/minecraft/World;[BII)V", at = @At("RETURN"))
    private void highway$terrain(CallbackInfo ci) {
        Highway.generateTerrain((Chunk) (Object) this);
    }

    // Keep R196's empty-chunk and missing-section handling. Use the section's full-width read.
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
