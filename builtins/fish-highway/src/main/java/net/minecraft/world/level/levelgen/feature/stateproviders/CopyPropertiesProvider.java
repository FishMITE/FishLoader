package net.minecraft.world.level.levelgen.feature.stateproviders;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;

public record CopyPropertiesProvider(Holder<BlockStateProvider> source) implements BlockStateProvider {
    public static final MapCodec<CopyPropertiesProvider> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(BlockStateProvider.CODEC.fieldOf("source").forGetter(CopyPropertiesProvider::source)).apply(i, CopyPropertiesProvider::new)
    );

    public CopyPropertiesProvider(Block block) {
        this(BlockStateProvider.holderOf(block));
    }

    @Override
    public MapCodec<CopyPropertiesProvider> codec() {
        return CODEC;
    }

    @Override
    public BlockState getState(RegionView<BlockState> level, RandomSource random, BlockPos pos) {
        return this.source.value().getState(level, random, pos).withPropertiesOf(level.get(pos.getX(), pos.getY(), pos.getZ()));
    }
}
