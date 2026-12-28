package net.minecraft.world.level.levelgen.placement;

import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

@FunctionalInterface
public interface PlacementModifier<S> {
    void modify(RegionView<S> region, RandomSource random, Pos pos, Consumer<Pos> emit);

    static <S> PlacementModifier<S> count(int count) {
        if (count < 0) throw new IllegalArgumentException("Negative count");
        return (w,r,p,out) -> { for (int i = 0; i < count; i++) out.accept(p); };
    }

    static <S> PlacementModifier<S> inSquare() {
        return (w,r,p,out) -> out.accept(p.offset(r.nextInt(16),0,r.nextInt(16)));
    }

    static <S> PlacementModifier<S> offset(int x, int y, int z) {
        return (w,r,p,out) -> out.accept(p.offset(x,y,z));
    }

    static <S> PlacementModifier<S> heightRange(HeightProvider provider) {
        return (w,r,p,out) -> out.accept(new Pos(p.x(),provider.sample(r,w.heights()),p.z()));
    }

    static <S> PlacementModifier<S> heightmap(IntBinaryOperator height) {
        return (w,r,p,out) -> {
            int y = height.applyAsInt(p.x(),p.z());
            if (y > w.heights().minY()) out.accept(new Pos(p.x(),y,p.z()));
        };
    }

    static <S> PlacementModifier<S> filter(BlockPredicate<S> predicate) {
        return (w,r,p,out) -> { if (predicate.test(w,p)) out.accept(p); };
    }

    static <S> PlacementModifier<S> rarity(int chance) {
        if (chance < 1) throw new IllegalArgumentException("Invalid rarity");
        return randomChance(1f/chance);
    }

    static <S> PlacementModifier<S> randomChance(float chance) {
        if (!(chance >= 0 && chance <= 1)) throw new IllegalArgumentException("Invalid chance");
        return (w,r,p,out) -> { if (r.nextFloat() < chance) out.accept(p); };
    }
}
