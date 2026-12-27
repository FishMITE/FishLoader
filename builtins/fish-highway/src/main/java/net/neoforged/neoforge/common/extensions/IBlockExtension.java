package net.neoforged.neoforge.common.extensions;

import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ToolUseContext;

public interface IBlockExtension {
    default net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return net.minecraft.world.level.material.FluidState.of(state.block(), state.metadata());
    }
    /** Compute a candidate without mutating the world or stack. */
    default BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                            ItemAbility action, boolean simulate) {
        return null;
    }
}
