package net.minecraft.world.level.block.state.properties;

import net.minecraft.core.Direction;

public final class BlockStateProperties {
    private BlockStateProperties() {}

    public static final EnumProperty<Direction.Axis> AXIS = EnumProperty.create("axis", Direction.Axis.class);
    public static final EnumProperty<Direction> FACING = EnumProperty.create(
            "facing", Direction.class, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN);
    public static final EnumProperty<Direction> HORIZONTAL_FACING = EnumProperty.create(
            "facing", Direction.class, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
}
