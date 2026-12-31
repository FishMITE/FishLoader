package net.minecraft.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.stream.IntStream;
import net.minecraft.util.FishUtil;

public class Vec3i implements Comparable<Vec3i> {
    public static final Codec<Vec3i> CODEC = Codec.INT_STREAM
        .comapFlatMap(
            input -> FishUtil.fixedSize(input.limit(4).boxed().toList(), 3).map(ints -> new Vec3i(ints.get(0), ints.get(1), ints.get(2))), pos -> IntStream.of(pos.getX(), pos.getY(), pos.getZ())
        );
    public static final Vec3i ZERO = new Vec3i(0, 0, 0);
    protected final int x;
    protected final int y;
    protected final int z;

    public static Codec<Vec3i> offsetCodec(int maxOffsetPerAxis) {
        return CODEC.validate(
            value -> Math.abs((long)value.getX()) <= maxOffsetPerAxis && Math.abs((long)value.getY()) <= maxOffsetPerAxis && Math.abs((long)value.getZ()) <= maxOffsetPerAxis
                ? DataResult.success(value)
                : DataResult.error(() -> "Position out of range, expected at most " + maxOffsetPerAxis + ": " + value)
        );
    }

    public Vec3i(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        } else {
            return !(o instanceof Vec3i vec3i) ? false : this.getX() == vec3i.getX() && this.getY() == vec3i.getY() && this.getZ() == vec3i.getZ();
        }
    }

    @Override
    public int hashCode() {
        return (this.getY() + this.getZ() * 31) * 31 + this.getX();
    }

    public int compareTo(Vec3i pos) {
        if (this.getY() == pos.getY()) {
            return this.getZ() == pos.getZ() ? this.getX() - pos.getX() : this.getZ() - pos.getZ();
        } else {
            return this.getY() - pos.getY();
        }
    }

    public double distSqr(Vec3i pos) {
        double dx = (double)x - pos.x, dy = (double)y - pos.y, dz = (double)z - pos.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public int distManhattan(Vec3i pos) {
        return Math.abs(x - pos.x) + Math.abs(y - pos.y) + Math.abs(z - pos.z);
    }

    public int getX() {
        return this.x;
    }

    public int getY() {
        return this.y;
    }

    public int getZ() {
        return this.z;
    }

    @Override public String toString() { return "Vec3i{" + x + ", " + y + ", " + z + "}"; }
}
