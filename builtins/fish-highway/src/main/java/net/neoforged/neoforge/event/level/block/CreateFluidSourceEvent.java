package net.neoforged.neoforge.event.level.block;

import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class CreateFluidSourceEvent extends BlockEvent {
    private final boolean initial;
    private boolean allowed;
    public CreateFluidSourceEvent(World w, BlockPos p, BlockState state, boolean initial) {
        super(w,p,state);
        allowed = this.initial = initial;
    }
    public boolean getVanillaResult() { return initial; }
    public boolean canConvert() { return allowed; }
    public void setCanConvert(boolean allow) { allowed = allow; }
}
