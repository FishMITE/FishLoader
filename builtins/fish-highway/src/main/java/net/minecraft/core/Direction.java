package net.minecraft.core;

import net.minecraft.EnumDirection;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Modern 3D order differs from the R196 enum declaration order. */
public enum Direction implements net.minecraft.util.StringRepresentable, Directional {
    DOWN(EnumDirection.DOWN), UP(EnumDirection.UP),
    NORTH(EnumDirection.NORTH), SOUTH(EnumDirection.SOUTH),
    WEST(EnumDirection.WEST), EAST(EnumDirection.EAST);

    public static final net.minecraft.util.StringRepresentable.EnumCodec<Direction> CODEC =
            net.minecraft.util.StringRepresentable.fromEnum(Direction::values);
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }

    private static final Direction[] ORDER = values();
    public static final StreamCodec<StreamCodec.IO, Direction> STREAM_CODEC =
            ByteBufCodecs.idMapper(id -> id >= 0 && id < ORDER.length ? ORDER[id] : null, Direction::get3DDataValue);
    private final EnumDirection legacy;

    Direction(EnumDirection legacy) { this.legacy = legacy; }

    public static Direction fromLegacy(EnumDirection direction) { return valueOf(direction.name()); }
    public EnumDirection toLegacy() { return legacy; }
    public Vec3i getStep() { return new Vec3i(getStepX(), getStepY(), getStepZ()); }
    public int getStepX() { return legacy.getNeighborX(0); }
    public int getStepY() { return legacy.getNeighborY(0); }
    public int getStepZ() { return legacy.getNeighborZ(0); }
    public int get2DDataValue() {
        return switch (this) {
            case SOUTH -> 0;
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> -1;
        };
    }

    public Direction getClockWise() {
        return switch (this) {
            case NORTH -> EAST;
            case EAST -> SOUTH;
            case SOUTH -> WEST;
            case WEST -> NORTH;
            default -> throw new IllegalStateException("Not horizontal: " + this);
        };
    }

    public int get3DDataValue() { return ordinal(); }
    public static Direction getRandom(net.minecraft.util.RandomSource random) {
        return ORDER[random.nextInt(ORDER.length)];
    }

    public enum Axis implements net.minecraft.util.StringRepresentable {
        X, Y, Z;

        public boolean isHorizontal() { return this == X || this == Z; }
        public boolean isVertical() { return this == Y; }
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public Axis getAxis() {
        return switch (this) {
            case UP, DOWN -> Axis.Y;
            case NORTH, SOUTH -> Axis.Z;
            case WEST, EAST -> Axis.X;
        };
    }

    public Direction getOpposite() { return ORDER[ordinal() ^ 1]; }
}
