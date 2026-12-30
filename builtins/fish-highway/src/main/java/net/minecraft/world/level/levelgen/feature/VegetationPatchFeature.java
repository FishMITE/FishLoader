package net.minecraft.world.level.levelgen.feature;

import java.util.HashSet;
import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record VegetationPatchFeature<S>(int surfaceDirY,
                                        TerrainPredicate<S> replaceable,
                                        TerrainStateSampler<S> groundState,
                                        Feature<S> vegetationFeature,
                                        int depth,
                                        float extraBottomBlockChance,
                                        int verticalRange,
                                        float vegetationChance,
                                        int xzRadius,
                                        float extraEdgeColumnChance) implements Feature<S> {
    public VegetationPatchFeature {
        if (surfaceDirY != -1 && surfaceDirY != 1) throw new IllegalArgumentException("Invalid surface direction");
        Objects.requireNonNull(replaceable);
        Objects.requireNonNull(groundState);
        Objects.requireNonNull(vegetationFeature);
        if (depth < 1 || depth > 128 || verticalRange < 1 || verticalRange > 256 || xzRadius < 0 || xzRadius > 16) {
            throw new IllegalArgumentException("Invalid vegetation_patch bounds");
        }
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        var groundPositions = new HashSet<Pos>();
        int xRadius = this.xzRadius + 1;
        int zRadius = this.xzRadius + 1;
        for (int dx = -xRadius; dx <= xRadius; dx++) {
            boolean xEdge = dx == -xRadius || dx == xRadius;
            for (int dz = -zRadius; dz <= zRadius; dz++) {
                boolean zEdge = dz == -zRadius || dz == zRadius;
                if (xEdge && zEdge) continue;
                if ((xEdge || zEdge) && random.nextFloat() >= this.extraEdgeColumnChance) continue;
                Pos column = origin.offset(dx, 0, dz);
                if (!region.canWriteChunk(column.x() >> 4, column.z() >> 4)) continue;
                Pos found = findGround(region, column);
                if (found == null) continue;
                int d = this.depth + (random.nextFloat() < this.extraBottomBlockChance ? 1 : 0);
                for (int i = 0; i < d; i++) {
                    Pos target = found.offset(0, this.surfaceDirY * i, 0);
                    if (!target.writable(region) || !this.replaceable.test(region, target)) break;
                    region.set(target.x(), target.y(), target.z(), this.groundState.getState(region, random, target));
                }
                groundPositions.add(found);
            }
        }
        if (groundPositions.isEmpty()) return false;
        int airStep = -this.surfaceDirY;
        for (Pos g : groundPositions) {
            if (this.vegetationChance > 0 && random.nextFloat() < this.vegetationChance) {
                Pos above = g.offset(0, airStep, 0);
                if (above.writable(region)) {
                    this.vegetationFeature.place(region, random, above);
                }
            }
        }
        return true;
    }

    private Pos findGround(GenerationRegion<S> region, Pos start) {
        int outStep = -this.surfaceDirY;
        for (int i = 0; i < this.verticalRange; i++) {
            Pos p = start.offset(0, this.surfaceDirY * i, 0);
            Pos air = p.offset(0, outStep, 0);
            if (p.writable(region) && this.replaceable.test(region, p)
                    && (!air.writable(region) || !this.replaceable.test(region, air))) {
                return p;
            }
        }
        return null;
    }
}
