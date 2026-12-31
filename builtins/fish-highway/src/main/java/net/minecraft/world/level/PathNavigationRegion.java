package net.minecraft.world.level;

import net.minecraft.AxisAlignedBB;
import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

/** Navigation reads only loaded chunks. The region bounds are horizontal chunk bounds. */
public class PathNavigationRegion {
    private final World world;
    private final HeightRange heights;
    private final int minX, minZ, maxX, maxZ;

    public PathNavigationRegion(World world) {
        this(world, new BlockPos(Integer.MIN_VALUE, 0, Integer.MIN_VALUE),
                new BlockPos(Integer.MAX_VALUE, 0, Integer.MAX_VALUE));
    }

    public PathNavigationRegion(World world, BlockPos from, BlockPos to) {
        this.world = world;
        heights = ExtendedChunk.heights(world);
        minX = from.getX() >> 4;
        minZ = from.getZ() >> 4;
        maxX = to.getX() >> 4;
        maxZ = to.getZ() >> 4;
    }

    public World world() { return world; }
    public int getMinY() { return heights.minY(); }
    public int getMaxY() { return heights.getMaxY(); }
    public int getSeaLevel() {
        return world.provider instanceof Dimensions.Provider provider ? provider.getSeaLevel() : 63;
    }

    public boolean contains(BlockPos pos) {
        int x = pos.getX() >> 4, z = pos.getZ() >> 4;
        if (!heights.contains(pos.getY()) || x < minX || x > maxX || z < minZ || z > maxZ) return false;
        var chunk = world.getChunkProvider().getChunkIfItExists(x, z);
        return chunk != null && chunk.worldObj == world && chunk.xPosition == x && chunk.zPosition == z;
    }

    public BlockState getBlockState(BlockPos pos) {
        return contains(pos) ? Highway.getBlockState(world, pos.getX(), pos.getY(), pos.getZ()) : BlockState.AIR;
    }

    public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }

    public boolean isSolid(BlockPos pos) {
        var state = getBlockState(pos);
        return !state.isAir() && state.getBlock().isSolid(state.metadata());
    }

    public boolean canSeeSky(BlockPos pos) {
        return contains(pos) && world.canBlockSeeTheSky(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean isPathfindable(BlockPos pos, PathComputationType type) {
        if (!contains(pos)) return false;
        var state = getBlockState(pos);
        if (type == PathComputationType.WATER) return state.getFluidState().is(FluidTags.WATER);
        return state.isAir() || !state.getBlock().isSolidStandardFormCube(state.metadata());
    }

    public double floorLevel(BlockPos below) {
        if (!contains(below)) return below.getY();
        var box = world.getCollisionBoundsCombined(below.getX(), below.getY(), below.getZ(), null);
        return box == null ? below.getY() : box.maxY;
    }

    public boolean noCollision(EntityLiving mob, AxisAlignedBB box) {
        return contains(BlockPos.containing(box.minX, box.minY, box.minZ))
                && contains(BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && world.getCollidingBlockBounds(box, mob).isEmpty();
    }
}
