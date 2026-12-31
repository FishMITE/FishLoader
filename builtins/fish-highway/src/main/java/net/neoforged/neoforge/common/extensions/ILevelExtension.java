package net.neoforged.neoforge.common.extensions;

import net.minecraft.World;
import net.neoforged.neoforge.common.util.WorldTransaction;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.clock.ClockInstance;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;

public interface ILevelExtension {
    default WorldTransaction beginTransaction() { return WorldTransaction.begin((World)this); }

    default EnvironmentAttributeSystem environmentAttributes() {
        return ((TimelineReload.Access)this).highway$timelines().get();
    }

    default net.minecraft.world.clock.ClockManager clockManager() {
        return ((TimelineReload.Access)this).highway$timelines().clockManager();
    }

    default void bindTimelines(java.util.List<Identifier> ids) {
        ((TimelineReload.Access)this).highway$timelines().bind(ids);
    }

    default void bindClock(Identifier id, ClockInstance instance) {
        ((TimelineReload.Access)this).highway$timelines().bindClock(id, instance);
    }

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
