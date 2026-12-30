package net.minecraft.world.level.levelgen.feature.stateproviders;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;

public record RandomBlockProvider(HolderSet<Block> blocks) implements BlockStateProvider {
    public static final MapCodec<RandomBlockProvider> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(RegistryCodecs.holderSet(Registries.BLOCK).fieldOf("blocks").forGetter(RandomBlockProvider::blocks)).apply(i, RandomBlockProvider::new)
    );

    @Override
    public MapCodec<RandomBlockProvider> codec() {
        return CODEC;
    }

    @Override
    public BlockState getState(RegionView<BlockState> level, RandomSource random, BlockPos pos) {
        return this.getState(random).orElseGet(() -> level.get(pos.getX(), pos.getY(), pos.getZ()));
    }

    @Override
    public BlockState getOptionalState(RegionView<BlockState> level, RandomSource random, BlockPos pos) {
        return this.getState(random).orElse(null);
    }

    private Optional<BlockState> getState(RandomSource random) {
        return this.blocks.getRandomElement(random).map(Holder::value).map(BlockState::defaultState);
    }
}
