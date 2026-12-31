package net.minecraft.world.entity.ai.util;

import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

public class LandRandomPos {
    public static Vec3 getPos(PathfinderMob mob, int horizontalDist, int verticalDist) {
        return getPos(mob, horizontalDist, verticalDist, mob::getWalkTargetValue);
    }

    public static Vec3 getPos(PathfinderMob mob, int horizontalDist, int verticalDist, ToDoubleFunction<BlockPos> positionWeight) {
        boolean restrict = GoalUtils.mobRestricted(mob, horizontalDist);
        return RandomPos.generateRandomPos(() -> {
            BlockPos direction = RandomPos.generateRandomDirection(mob.getRNG(), horizontalDist, verticalDist);
            BlockPos pos = generateRandomPosTowardDirection(mob, horizontalDist, restrict, direction);
            return pos == null ? null : movePosUpOutOfSolid(mob, pos);
        }, positionWeight);
    }

    public static Vec3 getPosTowards(PathfinderMob mob, int horizontalDist, int verticalDist, Vec3 towardsPos) {
        Vec3 dir = towardsPos.subtract(mob.position());
        boolean restrict = GoalUtils.mobRestricted(mob, horizontalDist);
        return getPosInDirection(mob, 0.0, horizontalDist, verticalDist, dir, restrict);
    }

    public static Vec3 getPosAway(PathfinderMob mob, int horizontalDist, int verticalDist, Vec3 avoidPos) {
        return getPosAway(mob, 0.0, horizontalDist, verticalDist, avoidPos);
    }

    public static Vec3 getPosAway(PathfinderMob mob, double minHorizontalDist, double maxHorizontalDist, int verticalDist, Vec3 avoidPos) {
        Vec3 dirAway = mob.position().subtract(avoidPos);
        if (dirAway.length() == 0.0) {
            dirAway = new Vec3(mob.getRNG().nextDouble() - 0.5, 0.0, mob.getRNG().nextDouble() - 0.5);
        }

        boolean restrict = GoalUtils.mobRestricted(mob, maxHorizontalDist);
        return getPosInDirection(mob, minHorizontalDist, maxHorizontalDist, verticalDist, dirAway, restrict);
    }

    private static Vec3 getPosInDirection(
        PathfinderMob mob, double minHorizontalDist, double maxHorizontalDist, int verticalDist, Vec3 dir, boolean restrict
    ) {
        return RandomPos.generateRandomPos(
            mob,
            () -> {
                BlockPos direction = RandomPos.generateRandomDirectionWithinRadians(
                    mob.getRNG(), minHorizontalDist, maxHorizontalDist, verticalDist, 0, dir.x, dir.z, (float) (Math.PI / 2)
                );
                if (direction == null) {
                    return null;
                }

                BlockPos pos = generateRandomPosTowardDirection(mob, maxHorizontalDist, restrict, direction);
                return pos == null ? null : movePosUpOutOfSolid(mob, pos);
            }
        );
    }

    public static BlockPos movePosUpOutOfSolid(PathfinderMob mob, BlockPos pos) {
        pos = RandomPos.moveUpOutOfSolid(pos, org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.heights(mob.worldObj).getMaxY(), blockPos -> GoalUtils.isSolid(mob, blockPos));
        return !GoalUtils.isWater(mob, pos) && !GoalUtils.hasMalus(mob, pos) ? pos : null;
    }

    public static BlockPos generateRandomPosTowardDirection(PathfinderMob mob, double horizontalDist, boolean restrict, BlockPos direction) {
        BlockPos pos = RandomPos.generateRandomPosTowardDirection(mob, horizontalDist, mob.getRNG(), direction);
        return !GoalUtils.isOutsideLimits(pos, mob) && !GoalUtils.isRestricted(restrict, mob, pos) && !GoalUtils.isNotStable(mob.getNavigation(), pos)
            ? pos
            : null;
    }
}
