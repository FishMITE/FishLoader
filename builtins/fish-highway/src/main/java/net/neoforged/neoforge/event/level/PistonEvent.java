package net.neoforged.neoforge.event.level;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.*;

public abstract class PistonEvent extends BlockEvent {
    private final int direction;
    private final boolean extending;
    protected PistonEvent(World level, BlockPos pos, BlockState state, int direction, boolean extending) {
        super(level, pos, state);
        this.direction = direction;
        this.extending = extending;
    }
    public int getDirection() { return direction; }
    public boolean isExtending() { return extending; }

    public static final class Pre extends PistonEvent implements ICancellableEvent {
        public Pre(World level, BlockPos pos, BlockState state, int direction, boolean extending) {
            super(level, pos, state, direction, extending);
        }
    }

    public static final class Post extends PistonEvent {
        public Post(World level, BlockPos pos, BlockState state, int direction, boolean extending) {
            super(level, pos, state, direction, extending);
        }
    }
}
