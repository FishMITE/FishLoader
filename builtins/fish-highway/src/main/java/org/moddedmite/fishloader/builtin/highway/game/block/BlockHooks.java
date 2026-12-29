package org.moddedmite.fishloader.builtin.highway.game.block;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class BlockHooks {
    private BlockHooks() {}

    public static float friction(Entity entity, Block block, BlockInfo support) {
        int y = support.y;
        if (block == Block.snow && support.block != Block.snow) y++;
        var state = Highway.getBlockState(entity.worldObj, support.x, y, support.z);
        return state.block() == block
                ? state.getFriction(entity.worldObj, new BlockPos(support.x, y, support.z), entity)
                : block.slipperiness;
    }
}
