package net.minecraft.core;

import java.util.Objects;
import com.mojang.serialization.Codec;
import net.minecraft.util.FishUtil;
import java.util.stream.IntStream;
import net.minecraft.EnumDirection;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable block coordinates with the packed layout used by modern Minecraft. */
public final class BlockPos extends Vec3i {
    public static final BlockPos ZERO = new BlockPos(0, 0, 0);
    public static final Codec<BlockPos> CODEC = Codec.INT_STREAM.<BlockPos>comapFlatMap(
            input -> FishUtil.fixedSize(input.limit(4).boxed().toList(), 3).map(coords -> new BlockPos(coords.get(0), coords.get(1), coords.get(2))),
            pos -> IntStream.of(pos.getX(), pos.getY(), pos.getZ())).stable();
    public static BlockPos containing(double x, double y, double z) {
        return new BlockPos((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z));
    }

    public static BlockPos containing(net.minecraft.world.phys.Vec3 pos) {
        return containing(pos.x, pos.y, pos.z);
    }

    public boolean closerToCenterThan(net.minecraft.world.phys.Vec3 pos, double distance) {
        double dx = x + 0.5 - pos.x, dy = y + 0.5 - pos.y, dz = z + 0.5 - pos.z;
        return dx * dx + dy * dy + dz * dz < distance * distance;
    }

    public BlockPos atY(int y) { return new BlockPos(x, y, z); }
    public static final StreamCodec<StreamCodec.IO, BlockPos> STREAM_CODEC =
            ByteBufCodecs.LONG.map(BlockPos::of, BlockPos::asLong);
    private static final long X_MASK = (1L << 26) - 1;
    private static final long Z_MASK = (1L << 26) - 1;
    private static final long Y_MASK = (1L << 12) - 1;
    public BlockPos(int x, int y, int z) { super(x, y, z); }
    public BlockPos(Vec3i pos) { this(pos.getX(), pos.getY(), pos.getZ()); }
    public BlockPos offset(Vec3i offset) { return offset(offset.getX(), offset.getY(), offset.getZ()); }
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
    public long asLong() { return asLong(x, y, z); }
    public static long asLong(int x, int y, int z) { return ((long)x & X_MASK) << 38 | ((long)z & Z_MASK) << 12 | ((long)y & Y_MASK); }
    public static BlockPos of(long packed) { return new BlockPos((int)(packed >> 38), (int)(packed << 52 >> 52), (int)(packed << 26 >> 38)); }
    @Override public String toString() { return "BlockPos{" + x + ", " + y + ", " + z + "}"; }
}
