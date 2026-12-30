package net.minecraft.world.level.levelgen.blockpredicates;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

@FunctionalInterface
public interface TerrainPredicate<S> {
    boolean test(RegionView<S> region, Pos pos);

    static <S> TerrainPredicate<S> matching(Predicate<S> match) {
        return (region, p) -> region.heights().contains(p.y()) && match.test(region.get(p.x(), p.y(), p.z()));
    }

    static <S> TerrainPredicate<S> matchingTag(Identifier tag) {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).matchesTag(tag, region.get(p.x(), p.y(), p.z()));
    }

    static <S> TerrainPredicate<S> matchingFluids(Set<S> fluids) {
        var allowed = Set.copyOf(fluids);
        return (region, p) -> region.heights().contains(p.y()) && allowed.contains(region.get(p.x(), p.y(), p.z()));
    }

    static <S> TerrainPredicate<S> solid() {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).isSolid(region.get(p.x(), p.y(), p.z()));
    }

    static <S> TerrainPredicate<S> replaceable() {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).isReplaceable(region.get(p.x(), p.y(), p.z()));
    }

    static <S> TerrainPredicate<S> belowHeightmap(Heightmap.Types heightmap) {
        return (region, p) -> region.heights().contains(p.y())
                && p.y() < PlacementContext.of(region).height(region, heightmap, p.x(), p.z());
    }

    default TerrainPredicate<S> offset(int x, int y, int z) { return (w, p) -> test(w, p.offset(x, y, z)); }
    default TerrainPredicate<S> not() { return (w, p) -> !test(w, p); }
}
