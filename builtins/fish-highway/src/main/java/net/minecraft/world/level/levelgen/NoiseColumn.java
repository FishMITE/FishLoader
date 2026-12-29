package net.minecraft.world.level.levelgen;

import java.util.List;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Immutable pre-carving column. SOLID is a placeholder for material selection. */
public record NoiseColumn(int minBlockY, List<Aquifer.Sample> blocks) {
    public NoiseColumn { blocks = List.copyOf(blocks); }
    public int sizeY() { return blocks.size(); }
    public Aquifer.Sample at(int y) { return blocks.get(y - minBlockY); }

    public int height(boolean oceanFloor) {
        for (int i = sizeY() - 1; i >= 0; i--) {
            var state = blocks.get(i).state();
            if (state == Aquifer.State.SOLID || (!oceanFloor && state != Aquifer.State.AIR))
                return minBlockY + i + 1;
        }
        return minBlockY;
    }

    public static NoiseColumn sample(DensitySampler density, Aquifer aquifer, int x, int z, HeightRange range) {
        float[] values = density.sampleColumn(x, z, range);
        return sampleFromArray(values, 0, aquifer, x, z, range);
    }

    public static NoiseColumn sampleFromArray(float[] densities, int offset, Aquifer aquifer, int x, int z, HeightRange range) {
        int height = range.height();
        var cells = new Aquifer.Sample[height];
        for (int i = 0; i < height; i++) {
            cells[i] = aquifer.computeSubstance(x, range.minY() + i, z, densities[offset + i]);
        }
        return new NoiseColumn(range.minY(), List.of(cells));
    }
}
