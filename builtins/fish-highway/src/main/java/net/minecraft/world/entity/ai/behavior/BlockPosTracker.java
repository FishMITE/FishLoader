package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityLivingBase;
import net.minecraft.Vec3;
import net.minecraft.core.BlockPos;

public final class BlockPosTracker implements PositionTracker {
    private final BlockPos pos;
    private final double x, y, z;

    public BlockPosTracker(BlockPos pos) {
        this.pos = pos;
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
    }

    public BlockPosTracker(Vec3 vector) {
        x = vector.xCoord;
        y = vector.yCoord;
        z = vector.zCoord;
        pos = new BlockPos((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z));
    }

    public BlockPos currentBlockPosition() { return pos; }
    public Vec3 currentPosition() { return Vec3.createVectorHelper(x, y, z); }

    public boolean isVisibleBy(EntityLivingBase body) { return true; }
}
