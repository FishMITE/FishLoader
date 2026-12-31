package net.minecraft.world.entity.ai.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

public class AirAndWaterRandomPos {
    public static Vec3 getPos(
        PathfinderMob mob, int horizontalDist, int verticalDist, int flyingHeight, double xDir, double zDir, double maxXzRadiansDifference
    ) {
        boolean restrict = GoalUtils.mobRestricted(mob, horizontalDist);
        return RandomPos.generateRandomPos(
            mob, () -> generateRandomPos(mob, horizontalDist, verticalDist, flyingHeight, xDir, zDir, maxXzRadiansDifference, restrict)
        );
    }

    public static BlockPos generateRandomPos(
        PathfinderMob mob, int horizontalDist, int verticalDist, int flyingHeight, double xDir, double zDir, double maxXzRadiansDifference, boolean restrict
    ) {
        BlockPos direction = RandomPos.generateRandomDirectionWithinRadians(
            mob.getRNG(), 0.0, horizontalDist, verticalDist, flyingHeight, xDir, zDir, maxXzRadiansDifference
        );
        if (direction == null) {
            return null;
        } else {
            BlockPos pos = RandomPos.generateRandomPosTowardDirection(mob, horizontalDist, mob.getRNG(), direction);
            if (!GoalUtils.isOutsideLimits(pos, mob) && !GoalUtils.isRestricted(restrict, mob, pos)) {
                pos = RandomPos.moveUpOutOfSolid(pos, org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.heights(mob.worldObj).getMaxY(), blockPos -> GoalUtils.isSolid(mob, blockPos));
                return GoalUtils.hasMalus(mob, pos) ? null : pos;
            } else {
                return null;
            }
        }
    }
}
