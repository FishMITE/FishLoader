package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.util.HashMap;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpawnerAnimals.class)
public abstract class SpawningMixin {
    @Shadow private HashMap<ChunkCoordIntPair,Boolean> eligibleChunksForSpawning;

    @Redirect(method="trySpawningHostileMobs", require=3, at=@At(value="INVOKE",
            target="Lnet/minecraft/WorldServer;countMobs(ZZ)I"))
    private int highway$hostiles(WorldServer world, boolean underground, boolean surface) {
        return EntityBindings.countHostiles(world.loadedEntityList, underground, surface);
    }

    @Redirect(method="trySpawningPeacefulMobs", at=@At(value="INVOKE",
            target="Lnet/minecraft/WorldServer;countEntities(Ljava/lang/Class;)I"))
    private int highway$peaceful(WorldServer world, Class<?> group) {
        return EntityBindings.countPeaceful(world.loadedEntityList, group);
    }

    // R196 otherwise generates a second, much larger watch square on a spawning tick.
    @Inject(method="setEligibleChunksForSpawning",at=@At("RETURN"))
    private void dimensions$resident(WorldServer world, boolean hostile, CallbackInfo ci) {
        if (world.provider instanceof Dimensions.Provider)
            eligibleChunksForSpawning.keySet().removeIf(p -> !world.canUpdateLightByType(p.chunkXPos<<4,p.chunkZPos<<4));
    }

    @WrapOperation(method = {"trySpawningHostileMobs", "trySpawningPeacefulMobs"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/EntityLiving;getCanSpawnHere(Z)Z"))
    private boolean highway$spawnBudget(EntityLiving mob, boolean flag, Operation<Boolean> original) {
        return original.call(mob, flag) && BiomeRules.allowsSpawn(mob);
    }

    // ChunkProviderGenerate.populate samples the biome at origin + 16. Noise generation samples the origin.
    @Unique
    private static BlockPos highway$source(World world, int x, int z) {
        int offset = world.provider instanceof Dimensions.Provider ? 0 : 16;
        return new BlockPos(x + offset, ExtendedChunk.heights(world).getMaxY(), z + offset);
    }

    @WrapOperation(method="performWorldGenSpawning", at=@At(value="INVOKE",
            target="Lnet/minecraft/BiomeGenBase;getSpawnableList(Lnet/minecraft/EnumCreatureType;)Ljava/util/List;"))
    private static List<?> highway$initialSpawns(BiomeGenBase biome, EnumCreatureType type, Operation<List<?>> original,
            World world, BiomeGenBase source, EnumCreatureType category, int x, int z, int width, int depth, Random random) {
        if (!(world instanceof WorldServer) || !BiomeRules.hasSpawnRules()) return original.call(biome, type);
        var pos = highway$source(world, x, z);
        return BiomeRules.nativeSpawns(world, type, pos.getX(), pos.getY(), pos.getZ());
    }

    @WrapOperation(method="performWorldGenSpawning", at=@At(value="INVOKE",
            target="Lnet/minecraft/BiomeGenBase;getSpawningChance()F"))
    private static float highway$chance(BiomeGenBase biome, Operation<Float> original,
            World world, BiomeGenBase source, EnumCreatureType category, int x, int z, int width, int depth, Random random) {
        if (!(world.provider instanceof Dimensions.Provider) || !BiomeRules.hasSpawnRules()) return original.call(biome);
        float chance = ((ILevelExtension) world).environmentAttributes().getValue(
                EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, highway$source(world, x, z));
        if (!(chance >= 0 && chance < 1)) throw new IllegalArgumentException("Invalid worldgen spawn probability " + chance);
        return chance;
    }

    @WrapOperation(method="performWorldGenSpawning", at=@At(value="FIELD", target="Lnet/minecraft/World;rand:Ljava/util/Random;"))
    private static Random highway$selection(World world, Operation<Random> original,
            World level, BiomeGenBase biome, EnumCreatureType category, int x, int z, int width, int depth, Random random) {
        return world.provider instanceof Dimensions.Provider ? random : original.call(world);
    }

    @ModifyConstant(method="canCreatureTypeSpawnAtLocation", constant=@Constant(intValue=1, ordinal=0))
    private static int highway$minimum(int original, EnumCreatureType type, World world) {
        return world.provider instanceof Dimensions.Provider ? ExtendedChunk.heights(world).minY() + 1 : original;
    }

    @WrapOperation(method="performWorldGenSpawning", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;getTopSolidOrLiquidBlock(II)I"))
    private static int highway$floor(World world, int x, int z, Operation<Integer> original) {
        if (!(world.provider instanceof Dimensions.Provider)) return original.call(world, x, z);
        var range = ExtendedChunk.heights(world);
        for (int y = range.getMaxY(); y >= range.minY(); y--) {
            var block = world.getBlock(x, y, z);
            if (block != null && block.blockMaterial != Material.tree_leaves && world.isBlockSolid(block, x, y, z)) return y + 1;
        }
        return range.minY();
    }

    @WrapOperation(method="performWorldGenSpawning", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;getTopSolidOrLiquidBlockMITE(IIZ)I"))
    private static int highway$water(World world, int x, int z, boolean ignoreLeaves, Operation<Integer> original) {
        if (!(world.provider instanceof Dimensions.Provider)) return original.call(world, x, z, ignoreLeaves);
        var range = ExtendedChunk.heights(world);
        for (int y = range.getMaxY(); y >= range.minY(); y--) {
            var block = world.getBlock(x, y, z);
            if (block != null && (!ignoreLeaves || block.blockMaterial != Material.tree_leaves)
                    && (block.isSolid(world, x, y, z) || block.blockMaterial.isLiquid())) return y;
        }
        return range.minY();
    }
}
