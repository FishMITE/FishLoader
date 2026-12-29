package net.minecraft.world.level.levelgen.blockpredicates;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

@FunctionalInterface
public interface BlockPredicate<S> {
    boolean test(RegionView<S> region, Pos pos);

    static <S> BlockPredicate<S> matching(Predicate<S> match) {
        return (region, p) -> region.heights().contains(p.y()) && match.test(region.get(p.x(), p.y(), p.z()));
    }

    static <S> BlockPredicate<S> matchingTag(Identifier tag) {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).matchesTag(tag, region.get(p.x(), p.y(), p.z()));
    }

    static <S> BlockPredicate<S> matchingFluids(Set<S> fluids) {
        var allowed = Set.copyOf(fluids);
        return (region, p) -> region.heights().contains(p.y()) && allowed.contains(region.get(p.x(), p.y(), p.z()));
    }

    static <S> BlockPredicate<S> solid() {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).isSolid(region.get(p.x(), p.y(), p.z()));
    }

    static <S> BlockPredicate<S> replaceable() {
        return (region, p) -> region.heights().contains(p.y())
                && PlacementContext.of(region).isReplaceable(region.get(p.x(), p.y(), p.z()));
    }

    static <S> BlockPredicate<S> belowHeightmap(Heightmap.Types heightmap) {
        return (region, p) -> region.heights().contains(p.y())
                && p.y() < PlacementContext.of(region).height(region, heightmap, p.x(), p.z());
    }

    static <S> BlockPredicate<S> hasSturdyFace() {
        return solid();
    }

    default BlockPredicate<S> offset(int x, int y, int z) { return (w, p) -> test(w, p.offset(x, y, z)); }
    default BlockPredicate<S> not() { return (w, p) -> !test(w, p); }
    default BlockPredicate<S> and(BlockPredicate<S> other) { return (w, p) -> test(w, p) && other.test(w, p); }
    default BlockPredicate<S> or(BlockPredicate<S> other) { return (w, p) -> test(w, p) || other.test(w, p); }
}
