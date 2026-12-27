package net.minecraft.world.level.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public interface LiquidBlockContainer extends BucketPickup {
    BlockState withLiquid(BlockState original, FluidState source);
}
