package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityLivingBase;
import net.minecraft.Vec3;
import net.minecraft.core.BlockPos;

public record BlockPosTracker(BlockPos currentBlockPosition) implements PositionTracker {
    public Vec3 currentPosition() {
        var p = currentBlockPosition;
        return Vec3.createVectorHelper(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
    }

    public boolean isVisibleBy(EntityLivingBase body) { return true; }
}
