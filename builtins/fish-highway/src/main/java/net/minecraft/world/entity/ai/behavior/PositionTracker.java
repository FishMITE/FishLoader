package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityLivingBase;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;

public interface PositionTracker {
    Vec3 currentPosition();

    BlockPos currentBlockPosition();

    boolean isVisibleBy(final EntityLivingBase body);
}
