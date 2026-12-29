package net.neoforged.neoforge.common.util;

import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** Immutable pre-placement state. The level itself remains live. */
public final class BlockSnapshot {
    private final World level;
    private final BlockPos pos;
    private final BlockState state;

    private BlockSnapshot(World level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
        this.state = getCurrentState();
    }

    public static BlockSnapshot create(World level, BlockPos pos) { return new BlockSnapshot(level, pos); }
    public World getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public BlockState getState() { return state; }
    public BlockState getCurrentState() {
        return Highway.getBlockState(level, pos.getX(), pos.getY(), pos.getZ());
    }
}
