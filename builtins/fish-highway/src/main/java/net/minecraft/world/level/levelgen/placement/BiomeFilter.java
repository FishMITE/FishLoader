package net.minecraft.world.level.levelgen.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

public class BiomeFilter implements PlacementFilter {
    private static final BiomeFilter INSTANCE = new BiomeFilter();
    public static final MapCodec<BiomeFilter> CODEC = MapCodec.unit(() -> INSTANCE);

    private BiomeFilter() {
    }

    public static BiomeFilter biome() {
        return INSTANCE;
    }

    @Override
    public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        return context.matchesFeatureBiome(origin.getX(), origin.getY(), origin.getZ());
    }

    @Override
    public MapCodec<BiomeFilter> codec() {
        return CODEC;
    }
}
