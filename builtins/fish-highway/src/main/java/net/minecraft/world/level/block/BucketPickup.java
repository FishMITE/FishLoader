package net.minecraft.world.level.block;

import net.minecraft.world.level.block.state.BlockState;

public interface BucketPickup {
    /** Pure simulation. Return null to deny extraction. */
    BlockState afterPickup(BlockState original);
}
