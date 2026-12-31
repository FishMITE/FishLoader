package net.minecraft.world.entity.ai.util;

import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import java.util.Random;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

public class RandomPos {
    private static final int RANDOM_POS_ATTEMPTS = 10;

    public static BlockPos generateRandomDirection(Random random, int horizontalDist, int verticalDist) {
        int xt = random.nextInt(2 * horizontalDist + 1) - horizontalDist;
        int yt = random.nextInt(2 * verticalDist + 1) - verticalDist;
        int zt = random.nextInt(2 * horizontalDist + 1) - horizontalDist;
        return new BlockPos(xt, yt, zt);
    }

    public static BlockPos generateRandomDirectionWithinRadians(
        Random random,
        double minHorizontalDist,
        double maxHorizontalDist,
        int verticalDist,
        int flyingHeight,
        double xDir,
        double zDir,
        double maxXzRadiansFromDir
    ) {
        double yRadiansCenter = Math.atan2(zDir, xDir) - (float) (Math.PI / 2);
        double yRadians = yRadiansCenter + (2.0F * random.nextFloat() - 1.0F) * maxXzRadiansFromDir;
        double dist = (minHorizontalDist + Math.sqrt(random.nextDouble()) * (maxHorizontalDist - minHorizontalDist)) * Math.sqrt(2.0);
        double xt = -dist * Math.sin(yRadians);
        double zt = dist * Math.cos(yRadians);
        if (!(Math.abs(xt) > maxHorizontalDist) && !(Math.abs(zt) > maxHorizontalDist)) {
            int yt = random.nextInt(2 * verticalDist + 1) - verticalDist + flyingHeight;
            return BlockPos.containing(xt, yt, zt);
        } else {
            return null;
        }
    }

    public static BlockPos moveUpOutOfSolid(BlockPos pos, int maxY, Predicate<BlockPos> solidityTester) {
        if (!solidityTester.test(pos)) {
            return pos;
        }

        BlockPos onGroundPos = pos.above();

        while (onGroundPos.getY() <= maxY && solidityTester.test(onGroundPos)) {
            onGroundPos = onGroundPos.above();
        }

        return onGroundPos;
    }

    public static BlockPos moveUpToAboveSolid(BlockPos pos, int aboveSolidAmount, int maxY, Predicate<BlockPos> solidityTester) {
        if (aboveSolidAmount < 0) {
            throw new IllegalArgumentException("aboveSolidAmount was " + aboveSolidAmount + ", expected >= 0");
        }

        if (!solidityTester.test(pos)) {
            return pos;
        }

        BlockPos mutablePos = pos.above();

        while (mutablePos.getY() <= maxY && solidityTester.test(mutablePos)) {
            mutablePos = mutablePos.above();
        }

        int firstNonSolidY = mutablePos.getY();

        while (mutablePos.getY() <= maxY && mutablePos.getY() - firstNonSolidY < aboveSolidAmount) {
            mutablePos = mutablePos.above();
            if (solidityTester.test(mutablePos)) {
                mutablePos = mutablePos.below();
                break;
            }
        }

        return mutablePos;
    }

    public static Vec3 generateRandomPos(PathfinderMob mob, Supplier<BlockPos> posSupplier) {
        return generateRandomPos(posSupplier, mob::getWalkTargetValue);
    }

    public static Vec3 generateRandomPos(Supplier<BlockPos> posSupplier, ToDoubleFunction<BlockPos> positionWeightFunction) {
        double bestWeight = Double.NEGATIVE_INFINITY;
        BlockPos bestPos = null;

        for (int i = 0; i < 10; i++) {
            BlockPos pos = posSupplier.get();
            if (pos != null) {
                double value = positionWeightFunction.applyAsDouble(pos);
                if (value > bestWeight) {
                    bestWeight = value;
                    bestPos = pos;
                }
            }
        }

        return bestPos != null ? Vec3.atBottomCenterOf(bestPos) : null;
    }

    public static BlockPos generateRandomPosTowardDirection(PathfinderMob mob, double xzDist, Random random, BlockPos direction) {
        double xt = direction.getX();
        double zt = direction.getZ();
        if (mob.hasHome() && xzDist > 1.0) {
            BlockPos center = mob.homePosition();
            if (mob.posX > center.getX()) {
                xt -= random.nextDouble() * xzDist / 2.0;
            } else {
                xt += random.nextDouble() * xzDist / 2.0;
            }

            if (mob.posZ > center.getZ()) {
                zt -= random.nextDouble() * xzDist / 2.0;
            } else {
                zt += random.nextDouble() * xzDist / 2.0;
            }
        }

        return BlockPos.containing(xt + mob.posX, direction.getY() + mob.posY, zt + mob.posZ);
    }
}
