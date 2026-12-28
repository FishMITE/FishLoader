package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import java.util.Random;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BiomeDecorator.class)
public abstract class BiomeOreMixin {
    @Shadow protected BiomeGenBase biome;
    @Inject(method = "decorate(Lnet/minecraft/World;Ljava/util/Random;II)V", at = @At("RETURN"))
    private void highway$ores(World world, Random random, int x, int z, CallbackInfo ci) {
        BiomeRules.decorate(biome, world, x, z);
    }
}
