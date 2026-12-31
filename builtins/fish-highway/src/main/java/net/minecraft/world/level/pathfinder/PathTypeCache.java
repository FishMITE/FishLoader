package net.minecraft.world.level.pathfinder;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.PathNavigationRegion;

public class PathTypeCache {
    private final net.minecraft.EntityLiving mob;

    PathTypeCache(net.minecraft.EntityLiving mob) {
        this.mob = mob;
    }

    private static final int SIZE = 4096;
    private static final int MASK = 4095;
    private final long[] positions = new long[SIZE];
    private final PathType[] pathTypes = new PathType[SIZE];

    public PathType getOrCompute(PathNavigationRegion level, BlockPos pos) {
        long key = pos.asLong();
        int index = index(key);
        PathType cachedPathType = this.get(index, key);
        return cachedPathType != null ? cachedPathType : this.compute(level, pos, index, key);
    }

    private PathType get(int index, long key) {
        return this.positions[index] == key ? this.pathTypes[index] : null;
    }

    private PathType compute(PathNavigationRegion level, BlockPos pos, int index, long key) {
        PathType pathType = WalkNodeEvaluator.getPathTypeFromState(level, pos, mob);
        this.positions[index] = key;
        this.pathTypes[index] = pathType;
        return pathType;
    }

    public void invalidate(BlockPos pos) {
        long key = pos.asLong();
        int index = index(key);
        if (this.positions[index] == key) {
            this.pathTypes[index] = null;
        }
    }

    private static int index(long pos) {
        return (int)HashCommon.mix(pos) & MASK;
    }
}
