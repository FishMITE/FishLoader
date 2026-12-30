package net.minecraft.world.level.levelgen.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.data.BlockPredicateData;

public record EnvironmentScanPlacement(Direction directionOfSearch, BlockPredicateData targetCondition, BlockPredicateData allowedSearchCondition, int maxSteps)
    implements PlacementModifier {
    public static final MapCodec<EnvironmentScanPlacement> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(
                // Neo: Allow any direction, not just vertical. The code already handles it fine.
                Codec.lazyInitialized(() -> Direction.CODEC).fieldOf("direction_of_search").forGetter(EnvironmentScanPlacement::directionOfSearch),
                BlockPredicateData.CODEC.fieldOf("target_condition").forGetter(EnvironmentScanPlacement::targetCondition),
                BlockPredicateData.CODEC
                    .optionalFieldOf("allowed_search_condition", BlockPredicateData.alwaysTrue())
                    .forGetter(EnvironmentScanPlacement::allowedSearchCondition),
                Codec.intRange(1, 32).fieldOf("max_steps").forGetter(EnvironmentScanPlacement::maxSteps)
            )
            .apply(i, EnvironmentScanPlacement::new)
    );

    public static EnvironmentScanPlacement scanningFor(
        Direction directionOfSearch, BlockPredicateData targetCondition, BlockPredicateData allowedSearchCondition, int maxSteps
    ) {
        return new EnvironmentScanPlacement(directionOfSearch, targetCondition, allowedSearchCondition, maxSteps);
    }

    public static EnvironmentScanPlacement scanningFor(Direction directionOfSearch, BlockPredicateData targetCondition, int maxSteps) {
        return scanningFor(directionOfSearch, targetCondition, BlockPredicateData.alwaysTrue(), maxSteps);
    }

    @Override
    public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> output) {
        BlockPos pos = origin;
        if (context.test(this.allowedSearchCondition, pos)) {
            for (int i = 0; i < this.maxSteps; i++) {
                if (context.test(this.targetCondition, pos)) {
                    output.accept(pos);
                    return;
                }

                pos = pos.relative(this.directionOfSearch);
                if (!context.level().heights().contains(pos.getY())) {
                    return;
                }

                if (!context.test(this.allowedSearchCondition, pos)) {
                    break;
                }
            }

            if (context.test(this.targetCondition, pos)) {
                output.accept(pos);
            }

            return;
        }
    }

    @Override
    public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> inputDomain) {
        return inputDomain;
    }

    @Override
    public MapCodec<EnvironmentScanPlacement> codec() {
        return CODEC;
    }
}
