package net.minecraft.world.level.levelgen.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.levelgen.data.BlockPredicateData;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.Feature;

public record BoundPlacement<S>(Feature<S> feature, List<PlacementModifier> placement,
                               Map<BlockPredicateData, TerrainPredicate<S>> predicates) {
    public BoundPlacement(Feature<S> feature, List<PlacementModifier> placement) {
        this(feature, placement, Map.of());
    }

    public BoundPlacement {
        placement = List.copyOf(placement);
        predicates = Map.copyOf(predicates);
    }

    public boolean place(GenerationRegion<S> level, RandomSource random, Feature.Pos pos) {
        return new FeaturePlacer<>(level).place(this, random, new BlockPos(pos.x(), pos.y(), pos.z()));
    }
}
