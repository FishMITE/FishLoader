package net.minecraft.core;

import java.util.Objects;
import net.minecraft.EnumDirection;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable block coordinates with the packed layout used by modern Minecraft. */
public final class BlockPos {
    public static final StreamCodec<StreamCodec.IO, BlockPos> STREAM_CODEC =
            ByteBufCodecs.LONG.map(BlockPos::of, BlockPos::asLong);
    private static final long X_MASK = (1L << 26) - 1;
    private static final long Z_MASK = (1L << 26) - 1;
    private static final long Y_MASK = (1L << 12) - 1;
    private final int x, y, z;
    public BlockPos(int x, int y, int z) { this.x=x; this.y=y; this.z=z; }
    public BlockPos(BlockPos pos) { this(pos.x, pos.y, pos.z); }
    public int getX() { return x; }
    public int getY() { return y; }
    public int getZ() { return z; }
    public BlockPos offset(int dx, int dy, int dz) { return dx == 0 && dy == 0 && dz == 0 ? this : new BlockPos(x+dx,y+dy,z+dz); }
    public BlockPos above() { return above(1); }
    public BlockPos above(int distance) { return offset(0,distance,0); }
    public BlockPos below() { return below(1); }
    public BlockPos below(int distance) { return offset(0,-distance,0); }
    public BlockPos relative(Direction direction) { return relative(direction, 1); }
    public BlockPos relative(Direction direction, int distance) { return relative(direction.toLegacy(), distance); }
    public BlockPos relative(EnumDirection direction) { return relative(direction, 1); }
    public BlockPos relative(EnumDirection direction, int distance) {
        Objects.requireNonNull(direction);
        return offset(direction.getNeighborX(0)*distance, direction.getNeighborY(0)*distance, direction.getNeighborZ(0)*distance);
    }
    public long asLong() { return ((long)x & X_MASK) << 38 | ((long)z & Z_MASK) << 12 | ((long)y & Y_MASK); }
    public static BlockPos of(long packed) { return new BlockPos((int)(packed >> 38), (int)(packed << 52 >> 52), (int)(packed << 26 >> 38)); }
    @Override public boolean equals(Object other) { return other instanceof BlockPos p && x==p.x && y==p.y && z==p.z; }
    @Override public int hashCode() { return (y + z * 31) * 31 + x; }
    @Override public String toString() { return "BlockPos{" + x + ", " + y + ", " + z + "}"; }
}
