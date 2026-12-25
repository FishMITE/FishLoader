package net.minecraft.world.level;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Modern state access backed by the world's existing block ID and metadata arrays. */
public interface WorldBlockStateAccess {
    BlockState getBlockState(BlockPos pos);
    boolean setBlock(BlockPos pos, BlockState state, int flags);
}
