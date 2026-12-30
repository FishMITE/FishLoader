package net.minecraft.world.level.levelgen.placement;

import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.level.levelgen.Heightmap;

@Deprecated
public record CountOnEveryLayerPlacement(IntProvider count) implements PlacementModifier {
    public static final MapCodec<CountOnEveryLayerPlacement> CODEC = IntProviders.codec(0, 256)
        .fieldOf("count")
        .xmap(CountOnEveryLayerPlacement::new, CountOnEveryLayerPlacement::count);

    public static CountOnEveryLayerPlacement of(IntProvider count) {
        return new CountOnEveryLayerPlacement(count);
    }

    public static CountOnEveryLayerPlacement of(int count) {
        return of(ConstantInt.of(count));
    }

    @Override
    public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> output) {
        int layer = 0;

        boolean foundAny;
        do {
            foundAny = false;

            for (int i = 0; i < this.count.sample(random); i++) {
                int x = random.nextInt(16) + origin.getX();
                int z = random.nextInt(16) + origin.getZ();
                int startY = context.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int y = findOnGroundYPosition(context, x, startY, z, layer);
                if (y != Integer.MAX_VALUE) {
                    output.accept(new BlockPos(x, y, z));
                    foundAny = true;
                }
            }

            layer++;
        } while (foundAny);
    }

    @Override
    public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> inputDomain) {
        return new InclusiveRange<>(inputDomain.minInclusive(), inputDomain.maxInclusive() + 16 - 1);
    }

    @Override
    public MapCodec<CountOnEveryLayerPlacement> codec() {
        return CODEC;
    }

    private static int findOnGroundYPosition(PlacementContext context, int xStart, int yStart, int zStart, int layerToPlaceOn) {
        int currentLayer = 0;
        boolean empty = context.isEmptyForLayer(xStart, yStart, zStart);
        for (int y = yStart; y >= context.getMinY() + 1; y--) {
            boolean belowEmpty = context.isEmptyForLayer(xStart, y - 1, zStart);
            if (!belowEmpty && empty && !context.isBedrock(xStart, y - 1, zStart)) {
                if (currentLayer == layerToPlaceOn) return y;
                currentLayer++;
            }
            empty = belowEmpty;
        }
        return Integer.MAX_VALUE;
    }
}
