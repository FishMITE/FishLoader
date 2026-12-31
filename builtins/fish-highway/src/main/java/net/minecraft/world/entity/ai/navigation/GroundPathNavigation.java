package net.minecraft.world.entity.ai.navigation;

import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

public class GroundPathNavigation extends PathNavigation {
    private boolean avoidSun;
    private boolean canPathToTargetsBelowSurface;

    public GroundPathNavigation(EntityLiving mob, World level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new WalkNodeEvaluator();
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected boolean canUpdatePath() {
        return this.mob.onGround || (this.mob.isInWater() || this.mob.isInsideOfMaterial(net.minecraft.Material.lava)) || this.mob.ridingEntity != null;
    }

    @Override
    protected Vec3 getTempMobPos() {
        return new Vec3(this.mob.posX, this.getSurfaceY(), this.mob.posZ);
    }

    @Override
    public Path createPath(BlockPos pos, int reachRange) {
        if (!this.region.contains(pos)) {
            return null;
        }

        if (!this.canPathToTargetsBelowSurface) {
            pos = this.findSurfacePosition(pos);
        }

        return super.createPath(pos, reachRange);
    }

    private BlockPos findSurfacePosition(BlockPos pos) {
        if (this.region.getBlockState(pos).isAir()) {
            BlockPos columnPos = pos.below();

            while (columnPos.getY() >= this.region.getMinY() && this.region.getBlockState(columnPos).isAir()) {
                columnPos = columnPos.below();
            }

            if (columnPos.getY() >= this.region.getMinY()) {
                return columnPos.above();
            }

            columnPos = pos.above();

            while (columnPos.getY() <= this.region.getMaxY() && this.region.getBlockState(columnPos).isAir()) {
                columnPos = columnPos.above();
            }

            pos = columnPos;
        }

        if (!this.region.isSolid(pos)) {
            return pos;
        }

        BlockPos columnPos = pos.above();

        while (columnPos.getY() <= this.region.getMaxY() && this.region.isSolid(columnPos)) {
            columnPos = columnPos.above();
        }

        return columnPos;
    }

    @Override
    public Path createPath(Entity target, int reachRange) {
        return this.createPath(BlockPos.containing(target.posX, target.posY, target.posZ), reachRange);
    }

    private int getSurfaceY() {
        if (this.mob.isInWater() && this.canFloat()) {
            int surface = this.mob.getBlockPosY();
            BlockState state = this.region.getBlockState(BlockPos.containing(this.mob.posX, surface, this.mob.posZ));
            int steps = 0;

            while (state.getFluidState().is(FluidTags.WATER)) {
                state = this.region.getBlockState(BlockPos.containing(this.mob.posX, ++surface, this.mob.posZ));
                if (++steps > 16) {
                    return this.mob.getBlockPosY();
                }
            }

            return surface;
        } else {
            return Mth.floor(this.mob.posY + 0.5);
        }
    }

    @Override
    protected void trimPath() {
        super.trimPath();
        if (this.avoidSun) {
            if (this.region.canSeeSky(BlockPos.containing(this.mob.posX, this.mob.posY + 0.5, this.mob.posZ))) {
                return;
            }

            for (int i = 0; i < this.path.getNodeCount(); i++) {
                Node node = this.path.getNode(i);
                if (this.region.canSeeSky(new BlockPos(node.x, node.y, node.z))) {
                    this.path.truncateNodes(i);
                    return;
                }
            }
        }
    }

    @Override
    public boolean canNavigateGround() {
        return true;
    }

    public void setAvoidSun(boolean avoidSun) {
        this.avoidSun = avoidSun;
    }

    public void setCanWalkOverFences(boolean canWalkOverFences) {
        this.nodeEvaluator.setCanWalkOverFences(canWalkOverFences);
    }

    public void setCanPathToTargetsBelowSurface(boolean canPathToTargetsBelowSurface) {
        this.canPathToTargetsBelowSurface = canPathToTargetsBelowSurface;
    }
}
