package net.neoforged.neoforge.common.extensions;

import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ToolUseContext;

public interface IBlockExtension {
    /** Compute a candidate without mutating the world or stack. */
    default BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                            ItemAbility action, boolean simulate) {
        return null;
    }
}
