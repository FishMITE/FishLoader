package net.minecraft.core;

import net.minecraft.EnumDirection;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Modern 3D order differs from the R196 enum declaration order. */
public enum Direction {
    DOWN(EnumDirection.DOWN), UP(EnumDirection.UP),
    NORTH(EnumDirection.NORTH), SOUTH(EnumDirection.SOUTH),
    WEST(EnumDirection.WEST), EAST(EnumDirection.EAST);

    private static final Direction[] ORDER = values();
    public static final StreamCodec<StreamCodec.IO, Direction> STREAM_CODEC =
            ByteBufCodecs.idMapper(id -> id >= 0 && id < ORDER.length ? ORDER[id] : null, Direction::get3DDataValue);
    private final EnumDirection legacy;

    Direction(EnumDirection legacy) { this.legacy = legacy; }

    public static Direction fromLegacy(EnumDirection direction) { return valueOf(direction.name()); }
    public EnumDirection toLegacy() { return legacy; }
    public int getStepX() { return legacy.getNeighborX(0); }
    public int getStepY() { return legacy.getNeighborY(0); }
    public int getStepZ() { return legacy.getNeighborZ(0); }
    public int get3DDataValue() { return ordinal(); }
    public Direction getOpposite() { return ORDER[ordinal() ^ 1]; }
}
