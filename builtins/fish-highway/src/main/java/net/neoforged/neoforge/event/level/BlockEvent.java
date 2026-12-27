package net.neoforged.neoforge.event.level;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.*;

public abstract class BlockEvent extends Event {
    public static final class FluidPlaceBlockEvent extends BlockEvent implements ICancellableEvent {
        private final BlockPos source;
        private final BlockState original;
        private BlockState result;
        public FluidPlaceBlockEvent(World w, BlockPos pos, BlockPos source, BlockState original, BlockState result) {
            super(w,pos,result);
            this.source = source;
            this.original = original;
            this.result = result;
        }
        public BlockPos getLiquidPos() { return source; }
        public BlockState getOriginalState() { return original; }
        public BlockState getNewState() { return result; }
        public void setNewState(BlockState state) { result = java.util.Objects.requireNonNull(state); }
    }
    private final World level;
    private final BlockPos pos;
    private final BlockState state;
    protected BlockEvent(World level, BlockPos pos, BlockState state) {
        this.level = level;
        this.pos = pos;
        this.state = state;
    }
    public World getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public BlockState getState() { return state; }

    /** Before replacement, inventory consumption and placement callbacks. */
    public static final class EntityPlaceEvent extends BlockEvent implements ICancellableEvent {
        private final Entity entity;
        private final BlockState replaced;
        public EntityPlaceEvent(World level, BlockPos pos, BlockState placed, Entity entity, BlockState replaced) {
            super(level, pos, placed);
            this.entity = entity;
            this.replaced = replaced;
        }
        public Entity getEntity() { return entity; }
        public BlockState getPlacedBlock() { return getState(); }
        public BlockState getReplacedBlock() { return replaced; }
    }

    public static final class BlockToolModificationEvent extends BlockEvent implements ICancellableEvent {
        private final net.neoforged.neoforge.common.ToolUseContext context;
        private final net.neoforged.neoforge.common.ItemAbility action;
        private BlockState result;

        public BlockToolModificationEvent(net.neoforged.neoforge.common.ToolUseContext context,
                                          net.neoforged.neoforge.common.ItemAbility action) {
            super(context.getLevel(), context.getClickedPos(), context.getState());
            this.context = context;
            this.action = action;
            result = getState();
        }

        public net.neoforged.neoforge.common.ToolUseContext getContext() { return context; }
        public net.neoforged.neoforge.common.ItemAbility getItemAbility() { return action; }
        public EntityPlayer getPlayer() { return context.getPlayer(); }
        public ItemStack getHeldItemStack() { return context.getItemInHand(); }
        public boolean isSimulated() { return getLevel().isRemote; }
        public BlockState getFinalState() { return result; }
        public void setFinalState(BlockState state) { result = state; }
    }
}
