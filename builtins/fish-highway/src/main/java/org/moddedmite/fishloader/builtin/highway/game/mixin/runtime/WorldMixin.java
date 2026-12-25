package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "getBlockId", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockMSBArray:Lnet/minecraft/NibbleArray;", ordinal = 0))
    private void highway$readBlock(int x, int y, int z, CallbackInfoReturnable<Integer> result,
                                   @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(x & 15, y & 15, z & 15));
    }
}
