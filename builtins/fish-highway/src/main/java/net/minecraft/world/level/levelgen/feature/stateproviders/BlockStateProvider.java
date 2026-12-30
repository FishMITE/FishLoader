package net.minecraft.world.level.levelgen.feature.stateproviders;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.util.RandomSource;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;

public interface BlockStateProvider {
    Codec<BlockStateProvider> TYPED_CODEC = Codec.lazyInitialized(() ->
        BuiltInRegistries.BLOCK_STATE_PROVIDER_TYPE.byNameCodec().dispatch(BlockStateProvider::codec, c -> c));
    Codec<Either<BlockState, BlockStateProvider>> STATE_OR_PROVIDER_CODEC = Codec.xor(BlockState.FULL_CODEC, TYPED_CODEC);
    Codec<BlockStateProvider> DIRECT_CODEC = STATE_OR_PROVIDER_CODEC.xmap(
        e -> e.map(SimpleStateProvider::new, s -> (BlockStateProvider)s),
        provider -> provider instanceof SimpleStateProvider(BlockState state) ? Either.left(state) : Either.right(provider)
    );
    Codec<Holder<BlockStateProvider>> CODEC = RegistryCodecs.holder(Registries.BLOCK_STATE_PROVIDER, DIRECT_CODEC);

    static SimpleStateProvider of(BlockState state) {
        return new SimpleStateProvider(state);
    }

    static SimpleStateProvider of(Block block) {
        return new SimpleStateProvider(BlockState.defaultState(block));
    }

    static Holder<BlockStateProvider> holderOf(BlockState state) {
        return Holder.direct(of(state));
    }

    static Holder<BlockStateProvider> holderOf(Block block) {
        return Holder.direct(of(block));
    }

    MapCodec<? extends BlockStateProvider> codec();

    BlockState getState(final RegionView<BlockState> level, final RandomSource random, final BlockPos pos);

    default BlockState getOptionalState(RegionView<BlockState> level, RandomSource random, BlockPos pos) {
        return this.getState(level, random, pos);
    }
}
