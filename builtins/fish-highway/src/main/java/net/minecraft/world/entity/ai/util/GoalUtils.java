package net.minecraft.world.entity.ai.util;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

public class GoalUtils {
    public static boolean hasGroundPathNavigation(Mob mob) {
        return mob.getNavigation().canNavigateGround();
    }

    public static boolean mobRestricted(PathfinderMob mob, double horizontalDist) {
        return mob.hasHome() && mob.homePosition().closerToCenterThan(mob.position(), mob.func_110174_bM() + horizontalDist + 1.0);
    }

    public static boolean isOutsideLimits(BlockPos pos, PathfinderMob mob) {
        return !org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.heights(mob.worldObj).contains(pos.getY());
    }

    public static boolean isRestricted(boolean restrict, PathfinderMob mob, BlockPos pos) {
        return restrict && !mob.isWithinHome(pos);
    }

    public static boolean isRestricted(boolean restrict, PathfinderMob mob, Vec3 pos) {
        return restrict && !mob.isWithinHome(pos);
    }

    public static boolean isNotStable(PathNavigation navigation, BlockPos pos) {
        return !navigation.isStableDestination(pos);
    }

    public static boolean isWater(PathfinderMob mob, BlockPos pos) {
        return net.minecraft.world.level.material.FluidState.read(mob.worldObj, pos).is(FluidTags.WATER);
    }

    public static boolean hasMalus(PathfinderMob mob, BlockPos pos) {
        return mob.getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(mob, pos)) != 0.0F;
    }

    public static boolean isSolid(PathfinderMob mob, BlockPos pos) {
        return new net.minecraft.world.level.PathNavigationRegion(mob.worldObj).isSolid(pos);
    }
}
