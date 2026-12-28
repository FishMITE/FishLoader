package org.moddedmite.fishloader.builtin.highway.game.block.state;

import net.minecraft.Chunk;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import java.util.function.BooleanSupplier;

/** Only the matching chunk call belongs to this write. Nested callbacks may issue their own writes. */
public final class StateWrite {
    private static final ScopedValue<StateWrite> CURRENT = ScopedValue.newInstance();
    private final World world;
    private final BlockPos pos;
    private BlockState pending;

    private StateWrite(World world, BlockPos pos, BlockState state) {
        this.world = world;
        this.pos = pos;
        pending = state;
    }

    public static boolean apply(World world, BlockPos pos, BlockState state, BooleanSupplier write) {
        return ScopedValue.where(CURRENT, new StateWrite(world, pos, state)).call(write::getAsBoolean);
    }

    public static BlockState take(Chunk chunk, int x, int y, int z) {
        if (!CURRENT.isBound()) return null;
        var write = CURRENT.get();
        if (write.world != chunk.worldObj || write.pos.getY() != y
                || write.pos.getX() != (chunk.xPosition << 4) + x
                || write.pos.getZ() != (chunk.zPosition << 4) + z) return null;
        var state = write.pending;
        write.pending = null;
        return state;
    }
}
