package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import java.util.List;
import org.spongepowered.asm.mixin.Shadow;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkProviderGenerate.class)
public abstract class BiomeSpawnsMixin {
    @Shadow private World worldObj;

    @WrapOperation(method = "getPossibleCreatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/BiomeGenBase;getSpawnableList(Lnet/minecraft/EnumCreatureType;)Ljava/util/List;"))
    private List<?> highway$spawns(BiomeGenBase biome, EnumCreatureType type, Operation<List<?>> original,
                                      EnumCreatureType requested, int x, int y, int z) {
        if (!(worldObj instanceof WorldServer)) return original.call(biome, type);
        return BiomeRules.nativeSpawns(worldObj, type, x, y, z);
    }

    @WrapOperation(method = "getPossibleCreatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/MapGenScatteredFeature;getScatteredFeatureSpawnList()Ljava/util/List;"))
    private List<?> highway$hut(MapGenScatteredFeature feature, Operation<List<?>> original, EnumCreatureType type, int x, int y, int z) {
        var entries = original.call(feature);
        if (!(worldObj instanceof WorldServer)) return entries;
        return StructureRules.hut(entries, () -> BiomeRules.nativeSpawns(worldObj, type, x, y, z));
    }
}
