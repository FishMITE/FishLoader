package net.neoforged.neoforge.common.util;

import java.util.Objects;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;

/** A full state and a detached copy of the block entity's persistent data. */
public final class BlockSnapshot {
    private final World level;
    private final BlockPos pos;
    private final BlockState state;
    private final int flags;
    private final NBTTagCompound tag;

    private BlockSnapshot(World level, BlockPos pos, int flags) {
        this.level = level;
        this.pos = pos;
        this.flags = flags;
        state = getCurrentState();
        var tile = state.isAir() ? null : level.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ());
        if (tile == null) tag = null;
        else {
            var data = new NBTTagCompound();
            tile.writeToNBT(data);
            tag = (NBTTagCompound)data.copy();
        }
    }

    public static BlockSnapshot create(World level, BlockPos pos, int flags) {
        return new BlockSnapshot(level, pos, flags);
    }
    public static BlockSnapshot create(World level, BlockPos pos) { return create(level, pos, 3); }
    public World getLevel() { return level; }
    public int getDimension() { return level.getDimensionId(); }
    public int getFlags() { return flags; }
    public BlockPos getPos() { return pos; }
    public BlockState getState() { return state; }
    public NBTTagCompound getTag() { return tag == null ? null : (NBTTagCompound)tag.copy(); }
    public BlockState getCurrentState() { return ((WorldBlockStateAccess)level).getBlockState(pos); }

    public TileEntity recreateBlockEntity() { return recreate(pos); }

    private TileEntity recreate(BlockPos target) {
        var data = getTag();
        if (data == null) return null;
        data.setInteger("x", target.getX());
        data.setInteger("y", target.getY());
        data.setInteger("z", target.getZ());
        return TileEntity.createAndLoadEntity(data);
    }

    public boolean restoreBlockEntity(World world, BlockPos target) {
        if (tag == null || ((WorldBlockStateAccess)world).getBlockState(target).getBlock() != state.getBlock())
            return false;
        var tile = recreate(target);
        if (tile == null) return false;
        int x = target.getX(), y = target.getY(), z = target.getZ();
        world.removeBlockTileEntity(x,y,z);
        world.setBlockTileEntity(x,y,z,tile);
        world.getChunkFromChunkCoords(x >> 4, z >> 4).setChunkModified();
        return world.getBlockTileEntity(x,y,z) == tile;
    }

    public boolean restoreToLocation(World world, BlockPos target, int flags) {
        if (!world.isWithinBlockBounds(target.getX(), target.getY(), target.getZ())) return false;
        if (Placement.capturing(world))
            return Placement.write(world,target,flags,() -> restoreContents(world,target));
        var old = ((WorldBlockStateAccess)world).getBlockState(target);
        boolean restored = restoreContents(world,target);
        if (restored) Placement.publish(world,target,old,flags);
        return restored;
    }

    private boolean restoreContents(World world, BlockPos target) {
        var access = (WorldBlockStateAccess)world;
        var old = access.getBlockState(target);
        return Placement.restoring(world, () -> {
            if (!state.equals(old) && !access.setBlock(target, state, 0)) return false;
            return state.equals(access.getBlockState(target)) && (tag == null || restoreBlockEntity(world,target));
        });
    }

    public boolean restore(int flags) { return restoreToLocation(level, pos, flags); }
    public boolean restore() { return restore(flags); }

    @Override public boolean equals(Object other) {
        return other instanceof BlockSnapshot s && level == s.level && pos.equals(s.pos)
                && flags == s.flags && state.equals(s.state) && Objects.equals(tag,s.tag);
    }
    @Override public int hashCode() { return Objects.hash(level,pos,state,flags,tag); }
    @Override public String toString() { return "BlockSnapshot[" + getDimension() + ", " + pos + ", " + state + ", flags=" + flags + "]"; }
}
