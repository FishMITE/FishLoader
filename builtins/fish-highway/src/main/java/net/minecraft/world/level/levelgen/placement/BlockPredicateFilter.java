package net.minecraft.world.level.levelgen.placement;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.data.BlockPredicateData;

public record BlockPredicateFilter(BlockPredicateData predicate) implements PlacementFilter {
    public static final MapCodec<BlockPredicateFilter> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(BlockPredicateData.CODEC.fieldOf("predicate").forGetter(BlockPredicateFilter::predicate)).apply(i, BlockPredicateFilter::new)
    );

    public static BlockPredicateFilter forPredicate(BlockPredicateData predicate) {
        return new BlockPredicateFilter(predicate);
    }

    @Override
    public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        return context.test(this.predicate, origin);
    }

    @Override
    public MapCodec<BlockPredicateFilter> codec() {
        return CODEC;
    }
}
