package net.minecraft.world.level.levelgen.placement;

import java.util.List;
import net.minecraft.world.level.levelgen.feature.Feature;

public record PlacedFeature<S>(Feature<S> feature, List<PlacementModifier<S>> placement) {
    public PlacedFeature { placement = List.copyOf(placement); }
}
