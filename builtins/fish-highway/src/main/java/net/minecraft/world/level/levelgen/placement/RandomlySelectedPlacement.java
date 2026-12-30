package net.minecraft.world.level.levelgen.placement;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;

public record RandomlySelectedPlacement(List<PlacementModifier> placements) implements PlacementModifier {
    public static final MapCodec<RandomlySelectedPlacement> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(ExtraCodecs.nonEmptyList(PlacementModifier.CODEC.listOf()).fieldOf("placements").forGetter(RandomlySelectedPlacement::placements))
            .apply(i, RandomlySelectedPlacement::new)
    );

    public RandomlySelectedPlacement(PlacementModifier... placements) {
        this(List.of(placements));
    }

    @Override
    public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> output) {
        this.placements.get(random.nextInt(this.placements.size())).modify(context, random, origin, output);
    }

    @Override
    public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> inputDomain) {
        int minInclusive = Integer.MAX_VALUE;
        int maxInclusive = Integer.MIN_VALUE;

        for (PlacementModifier placement : this.placements) {
            InclusiveRange<Integer> placementDomain = placement.modifyXzDomain(inputDomain);
            minInclusive = Math.min(placementDomain.minInclusive(), minInclusive);
            maxInclusive = Math.max(placementDomain.maxInclusive(), maxInclusive);
        }

        return new InclusiveRange<>(minInclusive, maxInclusive);
    }

    @Override
    public MapCodec<RandomlySelectedPlacement> codec() {
        return CODEC;
    }
}
