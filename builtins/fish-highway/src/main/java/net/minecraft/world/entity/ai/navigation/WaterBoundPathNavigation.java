package net.minecraft.world.entity.ai.navigation;

import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.SwimNodeEvaluator;
import net.minecraft.world.phys.Vec3;

public class WaterBoundPathNavigation extends PathNavigation {
    private boolean allowBreaching;

    public WaterBoundPathNavigation(EntityLiving mob, World level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.allowBreaching = this.mob instanceof Owner owner && owner.allowBreaching();
        this.nodeEvaluator = new SwimNodeEvaluator(this.allowBreaching);
        this.nodeEvaluator.setCanPassDoors(false);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected boolean canUpdatePath() {
        return this.allowBreaching || (this.mob.isInWater() || this.mob.isInsideOfMaterial(net.minecraft.Material.lava));
    }

    @Override
    protected Vec3 getTempMobPos() {
        return new Vec3(this.mob.posX, (this.mob.posY + this.mob.height * 0.5), this.mob.posZ);
    }

    @Override
    protected double getGroundY(Vec3 target) {
        return target.y;
    }

    @Override
    protected boolean canMoveDirectly(Vec3 startPos, Vec3 stopPos) {
        return isClearForMovementBetween(this.mob, startPos, stopPos, false);
    }

    @Override
    public boolean isStableDestination(BlockPos pos) {
        return !this.region.isSolid(pos);
    }

    @Override
    public void setCanFloat(boolean canFloat) {
    }

    @Override
    public boolean canNavigateGround() {
        return false;
    }

    @Override
    public float getMaxVerticalDistanceToWaypoint() {
        return 0.5F;
    }
}
