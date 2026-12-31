package net.minecraft.world.entity.ai.navigation;

import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.Vec3;

public class AmphibiousPathNavigation extends PathNavigation {
    public AmphibiousPathNavigation(EntityLiving mob, World level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new AmphibiousNodeEvaluator(false);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected boolean canUpdatePath() {
        return true;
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
        return (this.mob.isInWater() || this.mob.isInsideOfMaterial(net.minecraft.Material.lava)) ? isClearForMovementBetween(this.mob, startPos, stopPos, false) : false;
    }

    @Override
    public boolean isStableDestination(BlockPos pos) {
        return !this.region.getBlockState(pos.below()).isAir();
    }

    @Override
    public void setCanFloat(boolean canFloat) {
    }

    @Override
    public boolean canNavigateGround() {
        return true;
    }
}
