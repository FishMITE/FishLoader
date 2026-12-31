package net.minecraft.world.level;

import java.util.Random;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

/** Delegate group placement, MITE species restrictions and entity initialization to R196. */
public final class NaturalSpawner {
    private NaturalSpawner() {}

    public static void spawnMobsForChunkGeneration(Chunk chunk, Random random) {
        if (!(chunk.worldObj instanceof WorldServer world) || !world.getGameRules().getGameRuleBooleanValue("doMobSpawning")) return;
        var provider = (Dimensions.Provider) world.provider;
        int x = chunk.xPosition * 16, z = chunk.zPosition * 16;
        var biome = provider.nativeBiome(provider.biomeAt(x, provider.layout.physical().getMaxY(), z));
        SpawnerAnimals.performWorldGenSpawning(world, biome, EnumCreatureType.animal, x, z, 16, 16, random);
        SpawnerAnimals.performWorldGenSpawning(world, biome, EnumCreatureType.aquatic, x, z, 16, 16, random);
    }
}
