package net.neoforged.neoforge.common.extensions;

import net.minecraft.World;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;

public interface ILevelExtension {
    default net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
        return ((net.minecraft.world.level.WorldBlockStateAccess)this).getBlockState(pos).getFluidState();
    }
    default void registerCapabilityListener(BlockPos pos, ICapabilityInvalidationListener listener) {
        CapabilityListenerHolder.of((World) this).addListener(pos, listener);
    }

    default void invalidateCapabilities(BlockPos pos) {
        CapabilityListenerHolder.of((World) this).invalidatePos(pos);
    }

    default <T, C> T getCapability(BlockCapability<T, C> capability, BlockPos pos, C context) {
        return capability.getCapability((World) this, pos, null, null, context);
    }

    default <T> T getCapability(BlockCapability<T, Void> capability, BlockPos pos) {
        return capability.getCapability((World) this, pos, null, null, null);
    }

    default <T, C> T getCapability(BlockCapability<T, C> capability, BlockPos pos, BlockState state, TileEntity tile, C context) {
        return capability.getCapability((World) this, pos, state, tile, context);
    }

    default <T> T getCapability(BlockCapability<T, Void> capability, BlockPos pos, BlockState state, TileEntity tile) {
        return capability.getCapability((World) this, pos, state, tile, null);
    }
}
