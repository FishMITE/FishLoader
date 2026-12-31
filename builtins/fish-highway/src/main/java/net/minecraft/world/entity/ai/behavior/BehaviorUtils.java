package net.minecraft.world.entity.ai.behavior;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;

public class BehaviorUtils {
    public static Vec3 getRandomSwimmablePos(PathfinderMob body, int maxHorizontalDistance, int maxVerticalDistance) {
        var region = new PathNavigationRegion(body.worldObj);
        for (int count = 0; count <= 10; count++) {
            Vec3 target = DefaultRandomPos.getPos(body, maxHorizontalDistance, maxVerticalDistance);
            if (target == null || region.isPathfindable(BlockPos.containing(target), PathComputationType.WATER)) return target;
        }
        return null;
    }
}
