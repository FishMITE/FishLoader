package net.neoforged.neoforge.event.level;

import net.minecraft.*;
import java.util.List;
import java.util.EnumSet;
import net.minecraft.world.level.portal.PortalShape;
import net.neoforged.neoforge.common.util.BlockSnapshot;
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

    /** The world contains the provisional state. The hand still shows the original item. */
    public static class EntityPlaceEvent extends BlockEvent implements ICancellableEvent {
        private final Entity entity;
        private final BlockSnapshot snapshot;
        private final BlockState against;

        public EntityPlaceEvent(BlockSnapshot snapshot, BlockState against, Entity entity) {
            super(snapshot.getLevel(), snapshot.getPos(), entity instanceof EntityPlayer
                    ? snapshot.getCurrentState() : snapshot.getState());
            this.entity = entity;
            this.snapshot = snapshot;
            this.against = against;
        }
        public Entity getEntity() { return entity; }
        public BlockState getPlacedBlock() { return getState(); }
        public BlockState getPlacedAgainst() { return against; }
        public BlockSnapshot getBlockSnapshot() { return snapshot; }
    }

    public static final class EntityMultiPlaceEvent extends EntityPlaceEvent {
        private final List<BlockSnapshot> snapshots;
        public EntityMultiPlaceEvent(List<BlockSnapshot> snapshots, BlockState against, Entity entity) {
            super(snapshots.getFirst(), against, entity);
            this.snapshots = List.copyOf(snapshots);
        }
        public List<BlockSnapshot> getReplacedBlockSnapshots() { return snapshots; }
    }

    public static final class BlockToolModificationEvent extends BlockEvent implements ICancellableEvent {
        private final net.neoforged.neoforge.common.ToolUseContext context;
        private final net.neoforged.neoforge.common.ItemAbility action;
        private BlockState result;
        private final boolean simulate;

        public BlockToolModificationEvent(BlockState original, net.neoforged.neoforge.common.ToolUseContext context,
                                          net.neoforged.neoforge.common.ItemAbility action, boolean simulate) {
            super(context.getLevel(), context.getClickedPos(), original);
            this.simulate = simulate;
            this.context = context;
            this.action = action;
            result = getState();
        }

        public net.neoforged.neoforge.common.ToolUseContext getContext() { return context; }
        public net.neoforged.neoforge.common.ItemAbility getItemAbility() { return action; }
        public EntityPlayer getPlayer() { return context.getPlayer(); }
        public ItemStack getHeldItemStack() { return context.getItemInHand(); }
        public boolean isSimulated() { return simulate; }
        public BlockState getFinalState() { return result; }
        public void setFinalState(BlockState state) { result = state; }
    }

    public static final class NeighborNotifyEvent extends BlockEvent implements ICancellableEvent {
        private final EnumSet<EnumFace> sides;
        private final boolean forceRedstoneUpdate;
        public NeighborNotifyEvent(World world, BlockPos pos, BlockState state, EnumSet<EnumFace> sides, boolean force) {
            super(world, pos, state);
            this.sides = sides.clone();
            this.forceRedstoneUpdate = force;
        }
        public EnumSet<EnumFace> getNotifiedSides() { return sides.clone(); }
        public boolean getForceRedstoneUpdate() { return forceRedstoneUpdate; }
    }

    public static final class FarmlandTrampleEvent extends BlockEvent implements ICancellableEvent {
        private final double distance;
        private final Entity entity;
        public FarmlandTrampleEvent(World world, BlockPos pos, BlockState state, double distance, Entity entity) {
            super(world, pos, state);
            this.distance = distance;
            this.entity = entity;
        }
        public double getFallDistance() { return distance; }
        public Entity getEntity() { return entity; }
    }

    public static final class PortalSpawnEvent extends BlockEvent implements ICancellableEvent {
        private final PortalShape shape;
        public PortalSpawnEvent(World world, BlockPos pos, BlockState state, PortalShape shape) {
            super(world, pos, state);
            this.shape = shape;
        }
        public PortalShape getPortalSize() { return shape; }
    }
}
