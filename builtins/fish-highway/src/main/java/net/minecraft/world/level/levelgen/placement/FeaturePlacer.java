package net.minecraft.world.level.levelgen.placement;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public class FeaturePlacer<S> {
    private final GenerationRegion<S> level;
    private final List<BlockPos> positions = new ArrayList<>();
    private final IntList modifierIndices = new IntArrayList();
    private final List<BlockPos> modifiedPositions = new ArrayList<>();

    public FeaturePlacer(GenerationRegion<S> level) {
        this.level = level;
    }

    public boolean place(BoundPlacement<S> placedFeature, RandomSource random, BlockPos origin) {
        return this.place(placedFeature, random, origin, false);
    }

    public boolean placeWithBiomeCheck(BoundPlacement<S> placedFeature, RandomSource random, BlockPos origin) {
        return this.place(placedFeature, random, origin, true);
    }

    private boolean place(BoundPlacement<S> placedFeature, RandomSource random, BlockPos origin, boolean biomeCheck) {
        var context = new PlacementContext<>(this.level, placedFeature, biomeCheck);
        Feature<S> feature = placedFeature.feature();
        List<PlacementModifier> placement = placedFeature.placement();
        if (placement.isEmpty()) {
            return feature.place(this.level, random, new Feature.Pos(origin.getX(), origin.getY(), origin.getZ()));
        } else {
            boolean placedAny = false;
            this.positions.add(origin);
            this.modifierIndices.add(0);

            for (; !this.positions.isEmpty(); this.modifiedPositions.clear()) {
                BlockPos pos = this.positions.removeLast();
                int modifierIndex = this.modifierIndices.removeInt(this.modifierIndices.size() - 1);
                PlacementModifier modifier = placement.get(modifierIndex);
                modifier.modify(context, random, pos, this.modifiedPositions::add);
                int nextModifierIndex = modifierIndex + 1;
                if (nextModifierIndex < placement.size()) {
                    for (int i = this.modifiedPositions.size() - 1; i >= 0; i--) {
                        this.positions.add(this.modifiedPositions.get(i));
                        this.modifierIndices.add(nextModifierIndex);
                    }
                } else {
                    for (BlockPos nextPos : this.modifiedPositions) {
                        placedAny |= feature.place(this.level, random, new Feature.Pos(nextPos.getX(), nextPos.getY(), nextPos.getZ()));
                    }
                }
            }

            return placedAny;
        }
    }
}
