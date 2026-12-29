package net.neoforged.neoforge.event.level.block;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;

public abstract class CropGrowEvent extends BlockEvent {
    protected CropGrowEvent(World level, BlockPos pos, BlockState state) { super(level, pos, state); }

    public static final class Pre extends CropGrowEvent {
        public enum Result { GROW, DEFAULT, DO_NOT_GROW }
        private Result result = Result.DEFAULT;
        public Result getResult() { return result; }
        public void setResult(Result result) { this.result = java.util.Objects.requireNonNull(result); }
        public Pre(World level, BlockPos pos, BlockState state) { super(level, pos, state); }
    }

    public static final class Post extends CropGrowEvent {
        private final BlockState original;
        public Post(World level, BlockPos pos, BlockState original, BlockState state) {
            super(level, pos, state);
            this.original = original;
        }
        public BlockState getOriginalState() { return original; }
    }
}
