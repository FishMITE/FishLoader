package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import java.util.List;
import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkProviderGenerate.class)
public abstract class BiomeSpawnsMixin {
    @WrapOperation(method = "getPossibleCreatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/BiomeGenBase;getSpawnableList(Lnet/minecraft/EnumCreatureType;)Ljava/util/List;"))
    private List<?> highway$spawns(BiomeGenBase biome, EnumCreatureType type, Operation<List<?>> original) {
        return BiomeRules.nativeSpawns(biome, type, original.call(biome, type));
    }

    @WrapOperation(method = "getPossibleCreatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/MapGenScatteredFeature;getScatteredFeatureSpawnList()Ljava/util/List;"))
    private List<?> highway$hut(MapGenScatteredFeature feature, Operation<List<?>> original, @Local BiomeGenBase biome) {
        return StructureRules.hut(biome, original.call(feature));
    }
}
