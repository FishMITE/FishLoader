package net.minecraft.world.level.levelgen.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record GeodeFeature<S>(TerrainStateSampler<S> fillingProvider,
                              TerrainStateSampler<S> innerLayerProvider,
                              TerrainStateSampler<S> alternateInnerLayerProvider,
                              TerrainStateSampler<S> middleLayerProvider,
                              TerrainStateSampler<S> outerLayerProvider,
                              List<S> innerPlacements,
                              TerrainPredicate<S> cannotReplace,
                              double crackChance,
                              int outerWallDistance,
                              int distributionPoints,
                              int pointOffset) implements Feature<S> {
    public GeodeFeature {
        Objects.requireNonNull(fillingProvider);
        Objects.requireNonNull(innerLayerProvider);
        Objects.requireNonNull(alternateInnerLayerProvider);
        Objects.requireNonNull(middleLayerProvider);
        Objects.requireNonNull(outerLayerProvider);
        innerPlacements = List.copyOf(innerPlacements);
        if (outerWallDistance < 2 || outerWallDistance > 12) throw new IllegalArgumentException("Invalid outer_wall_distance");
        if (distributionPoints < 1 || distributionPoints > 12) throw new IllegalArgumentException("Invalid distribution_points");
        if (pointOffset < 0 || pointOffset > 4) throw new IllegalArgumentException("Invalid point_offset");
    }

    private record Point(Pos pos, int offset) {}

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int r = this.outerWallDistance;
        var points = new ArrayList<Point>(this.distributionPoints);
        for (int i = 0; i < this.distributionPoints; i++) {
            int dx = random.nextIntBetweenInclusive(-r, r);
            int dy = random.nextIntBetweenInclusive(-r, r);
            int dz = random.nextIntBetweenInclusive(-r, r);
            points.add(new Point(origin.offset(dx, dy, dz), this.pointOffset));
        }
        boolean cracked = random.nextDouble() < this.crackChance;
        Pos crackPoint = origin.offset(random.nextIntBetweenInclusive(-r, r),
                random.nextIntBetweenInclusive(-r, r), random.nextIntBetweenInclusive(-r, r));
        Noise noise = new NormalNoise(-4, 1, 1.0, NormalNoise.Normalization.ENABLED, List.of())
                .create(new WorldgenRandom(new LegacyRandomSource(random.nextLong())));
        double filling = 1.0 / Math.sqrt(1.7);
        double inner = 1.0 / Math.sqrt(2.2);
        double middle = 1.0 / Math.sqrt(3.2);
        double outer = 1.0 / Math.sqrt(4.2);
        int span = r + 3;
        var innerPositions = new ArrayList<Pos>();
        boolean placed = false;

        for (int dx = -span; dx <= span; dx++) {
            for (int dy = -span; dy <= span; dy++) {
                for (int dz = -span; dz <= span; dz++) {
                    Pos p = origin.offset(dx, dy, dz);
                    if (!p.writable(region)) continue;
                    if (this.cannotReplace != null && this.cannotReplace.test(region, p)) continue;
                    double n = noise.get(p.x(), p.y(), p.z()) * 0.05;
                    double field = 0.0;
                    for (Point pt : points) {
                        double ddx = p.x() - pt.pos.x();
                        double ddy = p.y() - pt.pos.y();
                        double ddz = p.z() - pt.pos.z();
                        field += 1.0 / Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz + pt.offset);
                    }
                    double value = field + n;
                    if (cracked) {
                        double cdx = p.x() - crackPoint.x();
                        double cdy = p.y() - crackPoint.y();
                        double cdz = p.z() - crackPoint.z();
                        double crackVal = 1.0 / Math.sqrt(cdx * cdx + cdy * cdy + cdz * cdz + 1.0);
                        if (crackVal + n > 0.42 && value >= outer) {
                            region.set(p.x(), p.y(), p.z(), this.fillingProvider.getState(region, random, p));
                            placed = true;
                            continue;
                        }
                    }
                    if (value >= filling) {
                        region.set(p.x(), p.y(), p.z(), this.fillingProvider.getState(region, random, p));
                        placed = true;
                    } else if (value >= inner) {
                        boolean alt = random.nextDouble() < 0.083;
                        var provider = alt ? this.alternateInnerLayerProvider : this.innerLayerProvider;
                        region.set(p.x(), p.y(), p.z(), provider.getState(region, random, p));
                        if (alt && !this.innerPlacements.isEmpty()) innerPositions.add(p);
                        placed = true;
                    } else if (value >= middle) {
                        region.set(p.x(), p.y(), p.z(), this.middleLayerProvider.getState(region, random, p));
                        placed = true;
                    } else if (value >= outer) {
                        region.set(p.x(), p.y(), p.z(), this.outerLayerProvider.getState(region, random, p));
                        placed = true;
                    }
                }
            }
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (Pos innerPos : innerPositions) {
            S bud = this.innerPlacements.get(random.nextInt(this.innerPlacements.size()));
            for (int[] d : dirs) {
                Pos adj = innerPos.offset(d[0], d[1], d[2]);
                if (adj.writable(region) && random.nextInt(3) == 0) {
                    region.set(adj.x(), adj.y(), adj.z(), bud);
                }
            }
        }
        return placed;
    }
}
