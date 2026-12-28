package net.minecraft.world.entity.ai.memory;

import net.minecraft.core.BlockPos;
import net.minecraft.Entity;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.Vec3;

public class WalkTarget {
    private final PositionTracker target;
    private final float speedModifier;
    private final int closeEnoughDist;

    public WalkTarget(BlockPos target, float speedModifier, int closeEnoughDist) {
        this(new BlockPosTracker(target), speedModifier, closeEnoughDist);
    }

    public WalkTarget(Vec3 target, float speedModifier, int closeEnoughDist) {
        this(new BlockPosTracker(new BlockPos((int)Math.floor(target.xCoord), (int)Math.floor(target.yCoord), (int)Math.floor(target.zCoord))), speedModifier, closeEnoughDist);
    }

    public WalkTarget(Entity target, float speedModifier, int closeEnoughDist) {
        this(new EntityTracker(target, false), speedModifier, closeEnoughDist);
    }

    public WalkTarget(PositionTracker target, float speedModifier, int closeEnoughDist) {
        if (!Float.isFinite(speedModifier) || speedModifier <= 0 || closeEnoughDist < 0)
            throw new IllegalArgumentException("Invalid walking speed or arrival radius");
        this.target = java.util.Objects.requireNonNull(target);
        this.speedModifier = speedModifier;
        this.closeEnoughDist = closeEnoughDist;
    }

    public PositionTracker getTarget() {
        return this.target;
    }

    public float getSpeedModifier() {
        return this.speedModifier;
    }

    public int getCloseEnoughDist() {
        return this.closeEnoughDist;
    }
}
