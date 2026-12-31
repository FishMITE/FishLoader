package net.minecraft.world.level.pathfinder;

import net.minecraft.EntityLiving;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;

public class PathfindingContext {
    private final PathNavigationRegion level;
    private final PathTypeCache cache;
    private final BlockPos mobPosition;
    private final EntityLiving mob;

    public PathfindingContext(PathNavigationRegion level, EntityLiving mob) {
        this.level = level;
        this.mob = mob;
        // R196 block hooks receive the entity. Never reuse their answers across searches.
        this.cache = new PathTypeCache(mob);
        this.mobPosition = BlockPos.containing(mob.posX, mob.posY, mob.posZ);
    }

    public PathType getPathTypeFromState(int x, int y, int z) {
        return cache.getOrCompute(level, new BlockPos(x, y, z));
    }

    public BlockState getBlockState(BlockPos pos) { return level.getBlockState(pos); }
    public PathNavigationRegion level() { return level; }
    public BlockPos mobPosition() { return mobPosition; }
    EntityLiving mob() { return mob; }
}
