package net.minecraft.world.entity.ai.navigation;

import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.Path;

public class WallClimberNavigation extends GroundPathNavigation {
    private BlockPos pathToPosition;

    public WallClimberNavigation(EntityLiving mob, World level) {
        super(mob, level);
    }

    @Override
    public Path createPath(BlockPos pos, int reachRange) {
        this.pathToPosition = pos;
        return super.createPath(pos, reachRange);
    }

    @Override
    public Path createPath(Entity target, int reachRange) {
        this.pathToPosition = BlockPos.containing(target.posX, target.posY, target.posZ);
        return super.createPath(target, reachRange);
    }

    @Override
    public boolean moveTo(Entity target, double speedModifier) {
        Path newPath = this.createPath(target, 0);
        if (newPath != null) {
            return this.moveTo(newPath, speedModifier);
        }

        this.pathToPosition = BlockPos.containing(target.posX, target.posY, target.posZ);
        this.speedModifier = speedModifier;
        return true;
    }

    @Override
    public void tick() {
        if (!this.isDone()) {
            super.tick();
        } else {
            if (this.pathToPosition != null) {
                // Neo: Fix MC-94054
                if (!this.pathToPosition.closerToCenterThan(new Vec3(this.mob.posX, this.mob.posY, this.mob.posZ), Math.max(this.mob.width, 1.0D))
                    && (
                        !(this.mob.posY > this.pathToPosition.getY())
                            || !BlockPos.containing(this.pathToPosition.getX(), this.mob.posY, this.pathToPosition.getZ())
                                // Neo: Fix MC-94054
                                .closerToCenterThan(new Vec3(this.mob.posX, this.mob.posY, this.mob.posZ), Math.max(this.mob.width, 1.0D))
                    )) {
                    this.setWantedPosition(this.pathToPosition.getX(), this.pathToPosition.getY(), this.pathToPosition.getZ(), this.speedModifier);
                } else {
                    this.pathToPosition = null;
                }
            }
        }
    }
}
