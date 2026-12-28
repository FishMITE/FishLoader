package net.minecraft.world.level.levelgen.blockpredicates;

import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import java.util.function.Predicate;

@FunctionalInterface
public interface BlockPredicate<S> {
    boolean test(RegionView<S> region, Pos pos);

    static <S> BlockPredicate<S> matching(Predicate<S> match) {
        return (region,p) -> region.heights().contains(p.y()) && match.test(region.get(p.x(),p.y(),p.z()));
    }

    default BlockPredicate<S> offset(int x, int y, int z) { return (w,p) -> test(w,p.offset(x,y,z)); }
    default BlockPredicate<S> not() { return (w,p) -> !test(w,p); }
    default BlockPredicate<S> and(BlockPredicate<S> other) { return (w,p) -> test(w,p) && other.test(w,p); }
    default BlockPredicate<S> or(BlockPredicate<S> other) { return (w,p) -> test(w,p) || other.test(w,p); }
}
