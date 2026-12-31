package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.GenLayer;
import net.minecraft.GenLayerBiome;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GenLayerBiome.class)
public abstract class GenLayerBiomeMixin extends GenLayer {
    protected GenLayerBiomeMixin(long seed) { super(seed); }

    @Inject(method = "getInts", at = @At("RETURN"))
    private void highway$replace(int x, int z, int width, int height, int scale, CallbackInfoReturnable<int[]> result) {
        OverworldBiomes.apply(worldGenSeed, x, z, width, height, result.getReturnValue());
    }
}
