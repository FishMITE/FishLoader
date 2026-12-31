package net.minecraft.world.entity.ai.navigation;

import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.pathfinder.FlyNodeEvaluator;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.Vec3;

public class FlyingPathNavigation extends PathNavigation {
    public FlyingPathNavigation(EntityLiving mob, World level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new FlyNodeEvaluator();
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected boolean canMoveDirectly(Vec3 startPos, Vec3 stopPos) {
        return isClearForMovementBetween(this.mob, startPos, stopPos, true);
    }

    @Override
    protected boolean canUpdatePath() {
        return this.canFloat() && (this.mob.isInWater() || this.mob.isInsideOfMaterial(net.minecraft.Material.lava)) || this.mob.ridingEntity == null;
    }

    @Override
    protected Vec3 getTempMobPos() {
        return new Vec3(this.mob.posX, this.mob.posY, this.mob.posZ);
    }

    @Override
    public Path createPath(Entity target, int reachRange) {
        return this.createPath(BlockPos.containing(target.posX, target.posY, target.posZ), reachRange);
    }

    @Override
    public void tick() {
        this.tick++;
        if (this.hasDelayedRecomputation) {
            this.recomputePath();
        }

        if (!this.isDone()) {
            if (this.canUpdatePath()) {
                this.followThePath();
            } else if (this.path != null && !this.path.isDone()) {
                Vec3 pos = this.path.getNextEntityPos(this.mob);
                if (this.mob.getBlockPosX() == Mth.floor(pos.x) && this.mob.getBlockPosY() == Mth.floor(pos.y) && this.mob.getBlockPosZ() == Mth.floor(pos.z)) {
                    this.path.advance();
                }
            }

            if (!this.isDone()) {
                Vec3 target = this.path.getNextEntityPos(this.mob);
                this.setWantedPosition(target.x, target.y, target.z, this.speedModifier);
            }
        }
    }

    @Override
    public boolean isStableDestination(BlockPos pos) {
        return this.region.isSolid(pos);
    }

    @Override
    public boolean canNavigateGround() {
        return false;
    }
}
