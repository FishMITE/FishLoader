package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.core.BlockPos;

/** Shared by the native and extended-height packet handlers. */
public interface DigEvents {
    boolean highway$finish(BlockPos pos);
    void highway$abort(BlockPos pos);
}
