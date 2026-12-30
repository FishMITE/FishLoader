package net.minecraft.world.level.levelgen.feature;

import java.util.List;
import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record BlockColumnFeature<S>(List<Layer<S>> layers, int directionY,
                                    TerrainPredicate<S> allowedPlacement, boolean prioritizeTip) implements Feature<S> {
    public record Layer<S>(int height, TerrainStateSampler<S> provider) {
        public Layer {
            if (height < 0 || height > 256) throw new IllegalArgumentException("Invalid column layer height");
            Objects.requireNonNull(provider);
        }
    }

    public BlockColumnFeature {
        layers = List.copyOf(layers);
        if (directionY != 1 && directionY != -1) throw new IllegalArgumentException("Direction must be up or down");
        Objects.requireNonNull(allowedPlacement);
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int[] heights = new int[this.layers.size()];
        int total = 0;
        for (int i = 0; i < this.layers.size(); i++) {
            heights[i] = this.layers.get(i).height();
            total += heights[i];
        }
        if (total == 0) return false;
        int allowed = 0;
        for (int i = 0; i < total; i++) {
            Pos p = origin.offset(0, this.directionY * i, 0);
            if (!p.writable(region) || !this.allowedPlacement.test(region, p)) break;
            allowed++;
        }
        if (allowed < total) {
            int remaining = total - allowed;
            if (this.prioritizeTip) {
                for (int i = 0; i < heights.length && remaining > 0; i++) {
                    int cut = Math.min(heights[i], remaining);
                    heights[i] -= cut;
                    remaining -= cut;
                }
            } else {
                for (int i = heights.length - 1; i >= 0 && remaining > 0; i--) {
                    int cut = Math.min(heights[i], remaining);
                    heights[i] -= cut;
                    remaining -= cut;
                }
            }
        }
        boolean placed = false;
        Pos cursor = origin;
        for (int i = 0; i < this.layers.size(); i++) {
            TerrainStateSampler<S> provider = this.layers.get(i).provider();
            for (int step = 0; step < heights[i]; step++) {
                if (cursor.writable(region)) {
                    region.set(cursor.x(), cursor.y(), cursor.z(), provider.getState(region, random, cursor));
                    placed = true;
                }
                cursor = cursor.offset(0, this.directionY, 0);
            }
        }
        return placed;
    }
}
