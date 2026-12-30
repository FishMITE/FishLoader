package net.minecraft.world.level.levelgen.feature.stateproviders;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.world.level.block.state.BlockState;

public record SimpleStateProvider(BlockState state) implements BlockStateProvider {
    public static final MapCodec<SimpleStateProvider> CODEC = BlockState.CODEC.fieldOf("state").xmap(SimpleStateProvider::new, p -> p.state);

    @Override
    public MapCodec<SimpleStateProvider> codec() {
        return CODEC;
    }

    @Override
    public BlockState getState(RegionView<BlockState> level, RandomSource random, BlockPos pos) {
        return this.state;
    }
}
