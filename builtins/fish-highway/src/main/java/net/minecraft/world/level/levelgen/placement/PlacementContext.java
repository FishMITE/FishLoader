package net.minecraft.world.level.levelgen.placement;

import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

/** Runtime block, tag, biome, and heightmap queries available during feature and structure placement. */
public final class PlacementContext<S> {
    @FunctionalInterface
    public interface BiomeSampler {
        Object at(int x, int y, int z);
    }

    public record BlockInfo<S>(Predicate<S> isAir, Predicate<S> isSolid, Predicate<S> isFluid,
                               Predicate<S> isReplaceable, BiPredicate<Identifier, S> matchesTag) {
        public static <S> BlockInfo<S> fallback() {
            return new BlockInfo<>(
                    s -> s == null || s.toString().equals("air") || s.toString().equals("minecraft:air"),
                    s -> s != null && !s.toString().equals("air") && !s.toString().equals("minecraft:air")
                            && !s.toString().equals("water") && !s.toString().equals("lava"),
                    s -> s != null && (s.toString().contains("water") || s.toString().contains("lava")),
                    s -> s == null || s.toString().equals("air") || s.toString().equals("minecraft:air")
                            || s.toString().contains("water") || s.toString().contains("lava"),
                    (tag, s) -> false);
        }

        public static <S> BlockInfo<S> ofPalette(S air, S water, S lava, Predicate<S> solid) {
            return new BlockInfo<>(
                    air::equals,
                    solid,
                    s -> water.equals(s) || lava.equals(s),
                    s -> air.equals(s) || water.equals(s) || lava.equals(s),
                    (tag, s) -> false);
        }
    }

    public interface Holder<S> {
        PlacementContext<S> placementContext();
    }

    private final BlockInfo<S> info;
    private final BiomeSampler biomes;
    private Set<?> featureBiomes;

    public PlacementContext(BlockInfo<S> info, BiomeSampler biomes) {
        this.info = Objects.requireNonNull(info);
        this.biomes = Objects.requireNonNull(biomes);
    }

    public BlockInfo<S> info() { return this.info; }
    public boolean isAir(S state) { return this.info.isAir().test(state); }
    public boolean isSolid(S state) { return this.info.isSolid().test(state); }
    public boolean isFluid(S state) { return this.info.isFluid().test(state); }
    public boolean isReplaceable(S state) { return this.info.isReplaceable().test(state); }
    public boolean matchesTag(Identifier tag, S state) { return this.info.matchesTag().test(tag, state); }
    public Object biomeAt(int x, int y, int z) { return this.biomes.at(x, y, z); }

    public void setFeatureBiomes(Set<?> biomes) {
        this.featureBiomes = biomes;
    }

    public boolean matchesFeatureBiome(int x, int y, int z) {
        if (this.featureBiomes == null || this.featureBiomes.isEmpty()) return true;
        return this.featureBiomes.contains(this.biomes.at(x, y, z));
    }

    public int height(RegionView<S> region, Heightmap.Types type, int x, int z) {
        HeightRange range = region.heights();
        Predicate<S> occupied = switch (type) {
            case WORLD_SURFACE, WORLD_SURFACE_WG -> s -> !isAir(s);
            case OCEAN_FLOOR, OCEAN_FLOOR_WG, MOTION_BLOCKING, MOTION_BLOCKING_NO_LEAVES -> this.info.isSolid();
        };
        for (int y = range.endY() - 1; y >= range.minY(); y--) {
            if (occupied.test(region.get(x, y, z))) {
                return y + 1;
            }
        }
        return range.minY();
    }

    public boolean writable(GenerationRegion<S> region, Pos pos) {
        return region.heights().contains(pos.y()) && region.canWriteChunk(pos.x() >> 4, pos.z() >> 4);
    }

    @SuppressWarnings("unchecked")
    public static <S> PlacementContext<S> of(RegionView<S> region) {
        if (region instanceof Holder<?> holder) {
            return (PlacementContext<S>) holder.placementContext();
        }
        return new PlacementContext<>(BlockInfo.fallback(), (x, y, z) -> null);
    }

    public static <S> GenerationRegion<S> wrap(GenerationRegion<S> backing, PlacementContext<S> context) {
        return new ContextRegion<>(backing, context);
    }

    public record ContextRegion<S>(GenerationRegion<S> backing, PlacementContext<S> placementContext)
            implements GenerationRegion<S>, Holder<S> {
        @Override public HeightRange heights() { return this.backing.heights(); }
        @Override public boolean canWriteChunk(int chunkX, int chunkZ) { return this.backing.canWriteChunk(chunkX, chunkZ); }
        @Override public S get(int x, int y, int z) { return this.backing.get(x, y, z); }
        @Override public void set(int x, int y, int z, S state) { this.backing.set(x, y, z, state); }
    }
}
