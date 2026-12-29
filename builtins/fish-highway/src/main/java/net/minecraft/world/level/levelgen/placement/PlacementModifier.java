package net.minecraft.world.level.levelgen.placement;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

@FunctionalInterface
public interface PlacementModifier<S> {
    SimplexNoise BIOME_INFO_NOISE = new SimplexNoise(new WorldgenRandom(new LegacyRandomSource(2345L)), true);

    void modify(RegionView<S> region, RandomSource random, Pos pos, Consumer<Pos> emit);

    static <S> PlacementModifier<S> count(int count) {
        if (count < 0) throw new IllegalArgumentException("Negative count");
        return (w, r, p, out) -> { for (int i = 0; i < count; i++) out.accept(p); };
    }

    static <S> PlacementModifier<S> inSquare() {
        return (w, r, p, out) -> out.accept(p.offset(r.nextInt(16), 0, r.nextInt(16)));
    }

    static <S> PlacementModifier<S> offset(int x, int y, int z) {
        return (w, r, p, out) -> out.accept(p.offset(x, y, z));
    }

    static <S> PlacementModifier<S> offsetSpread(int xzSpread, int ySpread) {
        if (xzSpread < -16 || xzSpread > 16 || ySpread < -16 || ySpread > 16)
            throw new IllegalArgumentException("Offset spread outside [-16,16]");
        return (w, r, p, out) -> {
            int dx = xzSpread == 0 ? 0 : r.nextIntBetweenInclusive(-Math.abs(xzSpread), Math.abs(xzSpread));
            int dy = ySpread == 0 ? 0 : r.nextIntBetweenInclusive(-Math.abs(ySpread), Math.abs(ySpread));
            int dz = xzSpread == 0 ? 0 : r.nextIntBetweenInclusive(-Math.abs(xzSpread), Math.abs(xzSpread));
            out.accept(p.offset(dx, dy, dz));
        };
    }

    static <S> PlacementModifier<S> heightRange(HeightProvider provider) {
        return (w, r, p, out) -> out.accept(new Pos(p.x(), provider.sample(r, w.heights()), p.z()));
    }

    static <S> PlacementModifier<S> heightmap(IntBinaryOperator height) {
        return (w, r, p, out) -> {
            int y = height.applyAsInt(p.x(), p.z());
            if (y > w.heights().minY()) out.accept(new Pos(p.x(), y, p.z()));
        };
    }

    static <S> PlacementModifier<S> heightmap(Heightmap.Types type) {
        return (w, r, p, out) -> {
            int y = PlacementContext.of(w).height(w, type, p.x(), p.z());
            if (y > w.heights().minY()) out.accept(new Pos(p.x(), y, p.z()));
        };
    }

    static <S> PlacementModifier<S> biome() {
        return (w, r, p, out) -> {
            if (PlacementContext.of(w).matchesFeatureBiome(p.x(), p.y(), p.z())) {
                out.accept(p);
            }
        };
    }

    static <S> PlacementModifier<S> environmentScan(int directionY, BlockPredicate<S> targetCondition,
                                                    BlockPredicate<S> allowedSearchCondition, int maxSteps) {
        if (directionY != 1 && directionY != -1) throw new IllegalArgumentException("Direction must be up or down");
        if (maxSteps < 1 || maxSteps > 32) throw new IllegalArgumentException("max_steps outside [1,32]");
        return (w, r, p, out) -> {
            Pos cur = p;
            if (!allowedSearchCondition.test(w, cur)) return;
            for (int step = 0; step < maxSteps; step++) {
                if (targetCondition.test(w, cur)) {
                    out.accept(cur);
                    return;
                }
                cur = cur.offset(0, directionY, 0);
                if (!w.heights().contains(cur.y()) || !allowedSearchCondition.test(w, cur)) {
                    return;
                }
            }
            if (targetCondition.test(w, cur)) {
                out.accept(cur);
            }
        };
    }

    static <S> PlacementModifier<S> surfaceWaterDepthFilter(int maxWaterDepth) {
        return (w, r, p, out) -> {
            var ctx = PlacementContext.of(w);
            int surface = ctx.height(w, Heightmap.Types.WORLD_SURFACE_WG, p.x(), p.z());
            int floor = ctx.height(w, Heightmap.Types.OCEAN_FLOOR_WG, p.x(), p.z());
            if (surface - floor <= maxWaterDepth) {
                out.accept(p);
            }
        };
    }

    static <S> PlacementModifier<S> surfaceRelativeThresholdFilter(Heightmap.Types heightmap, int minInclusive, int maxInclusive) {
        return (w, r, p, out) -> {
            int y = PlacementContext.of(w).height(w, heightmap, p.x(), p.z());
            long min = (long) y + minInclusive;
            long max = (long) y + maxInclusive;
            if (p.y() >= min && p.y() <= max) {
                out.accept(p);
            }
        };
    }

    static <S> PlacementModifier<S> countOnEveryLayer(int count) {
        if (count < 0 || count > 256) throw new IllegalArgumentException("count outside [0,256]");
        return (w, r, p, out) -> {
            var ctx = PlacementContext.of(w);
            var range = w.heights();
            int chunkX = (p.x() >> 4) << 4;
            int chunkZ = (p.z() >> 4) << 4;
            for (int layer = 0; ; layer++) {
                boolean foundAny = false;
                for (int i = 0; i < count; i++) {
                    int x = chunkX + r.nextInt(16);
                    int z = chunkZ + r.nextInt(16);
                    int top = ctx.height(w, Heightmap.Types.MOTION_BLOCKING, x, z);
                    int targetY = findOnGroundYPosition(w, ctx, x, top, z, layer, range.minY());
                    if (targetY != Integer.MAX_VALUE) {
                        out.accept(new Pos(x, targetY, z));
                        foundAny = true;
                    }
                }
                if (!foundAny) break;
            }
        };
    }

    private static <S> int findOnGroundYPosition(RegionView<S> w, PlacementContext<S> ctx,
                                                 int x, int maxY, int z, int targetLayer, int minY) {
        int found = 0;
        for (int y = Math.min(maxY, w.heights().endY() - 1); y > minY; y--) {
            S current = w.get(x, y, z);
            S below = w.get(x, y - 1, z);
            if (!ctx.isSolid(current) && ctx.isSolid(below)) {
                if (found == targetLayer) {
                    return y;
                }
                found++;
            }
        }
        return Integer.MAX_VALUE;
    }

    static <S> PlacementModifier<S> noiseBasedCount(int noiseToCountRatio, double noiseFactor, double noiseOffset) {
        if (noiseToCountRatio < 0) throw new IllegalArgumentException("Negative noise_to_count_ratio");
        return (w, r, p, out) -> {
            double noise = BIOME_INFO_NOISE.get(p.x() / noiseFactor, p.z() / noiseFactor);
            int c = (int) Math.ceil((noise + noiseOffset) * noiseToCountRatio);
            for (int i = 0; i < c; i++) out.accept(p);
        };
    }

    static <S> PlacementModifier<S> noiseThresholdCount(double noiseLevel, int belowNoise, int aboveNoise) {
        return (w, r, p, out) -> {
            double noise = BIOME_INFO_NOISE.get(p.x() / 200.0, p.z() / 200.0);
            int c = noise < noiseLevel ? belowNoise : aboveNoise;
            for (int i = 0; i < c; i++) out.accept(p);
        };
    }

    static <S> PlacementModifier<S> fixedPlacement(List<Pos> positions) {
        var copy = List.copyOf(positions);
        return (w, r, p, out) -> {
            for (Pos fixed : copy) out.accept(fixed);
        };
    }

    static <S> PlacementModifier<S> filter(BlockPredicate<S> predicate) {
        return (w, r, p, out) -> { if (predicate.test(w, p)) out.accept(p); };
    }

    static <S> PlacementModifier<S> rarity(int chance) {
        if (chance < 1) throw new IllegalArgumentException("Invalid rarity");
        return randomChance(1f / chance);
    }

    static <S> PlacementModifier<S> randomChance(float chance) {
        if (!(chance >= 0 && chance <= 1)) throw new IllegalArgumentException("Invalid chance");
        return (w, r, p, out) -> { if (r.nextFloat() < chance) out.accept(p); };
    }
}
