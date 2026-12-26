package net.neoforged.neoforge.event.level.block;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class BreakBlockEvent extends BlockEvent implements ICancellableEvent {
    private final EntityPlayer player;
    private boolean notify = true;
    public BreakBlockEvent(World level, BlockPos pos, BlockState state, EntityPlayer player) {
        super(level, pos, state);
        this.player = player;
    }
    public EntityPlayer getPlayer() { return player; }
    public boolean shouldNotifyClient() { return notify; }
    public void setNotifyClient(boolean notify) { this.notify = notify; }
}
