package net.neoforged.neoforge.capabilities;

import net.minecraft.TileEntity;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface IBlockCapabilityProvider<T, C> {
    T getCapability(World level, BlockPos pos, BlockState state, TileEntity blockEntity, C context);
}
