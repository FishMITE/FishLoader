package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ToolUseResult;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static net.neoforged.neoforge.common.ToolUseResult.*;

/** One synchronous item action, including any nested native placements. */
public final class Placement {
    private static final ScopedValue<Placement> ACTIVE = ScopedValue.newInstance();
    private static final ScopedValue<World> RESTORE = ScopedValue.newInstance();
    private final World world;
    private final Entity actor;
    private final EnumFace face;
    private final Map<BlockPos, BlockSnapshot> originals = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> updates = new HashMap<>();
    private final List<Runnable> effects = new ArrayList<>();
    private final EntityPlayer player;
    private final int slot;
    private final ItemStack held, before;
    private final Runnable resetPlacement;

    private Placement(World world, Entity actor, EnumFace face) {
        this.world = world;
        this.actor = actor;
        this.face = face;
        player = actor instanceof EntityPlayer p ? p : null;
        slot = player == null ? -1 : player.inventory.currentItem;
        held = player == null ? null : player.getHeldItemStack();
        before = ItemStack.copyItemStack(held);
        if (player == null) resetPlacement = () -> {};
        else {
            var tick = player.block_placement_tick;
            var level = player.block_placement_world;
            double x = player.block_placement_pos_x, y = player.block_placement_pos_y, z = player.block_placement_pos_z;
            resetPlacement = () -> {
                player.block_placement_tick = tick;
                player.block_placement_world = level;
                player.block_placement_pos_x = x;
                player.block_placement_pos_y = y;
                player.block_placement_pos_z = z;
            };
        }
    }

    public static boolean restoring(World world, BooleanSupplier work) {
        return ScopedValue.where(RESTORE, world).call(work::getAsBoolean);
    }

    public static boolean restoring(World world) { return RESTORE.isBound() && RESTORE.get() == world; }
    public static boolean capturing(World world) { return ACTIVE.isBound() && ACTIVE.get().world == world && !restoring(world); }

    public static void afterCommit(World world, Runnable effect) {
        if (capturing(world)) ACTIVE.get().effects.add(effect);
        else if (!restoring(world)) effect.run();
    }

    public static boolean captureDrop(World world, Entity entity) {
        if (!(entity instanceof EntityItem || entity instanceof EntityXPOrb || entity instanceof EntityTNTPrimed)
                || !(capturing(world) || restoring(world))) return false;
        afterCommit(world, () -> world.spawnEntityInWorld(entity));
        return true;
    }

    public static boolean write(World world, BlockPos pos, int flags, BooleanSupplier change) {
        var tx = ACTIVE.get();
        var snapshot = tx.originals.computeIfAbsent(pos, p -> BlockSnapshot.create(world,p,flags));
        boolean changed = change.getAsBoolean();
        if (changed && flags == 0 && snapshot.getFlags() == 0 && snapshot.getState().equals(snapshot.getCurrentState())
                && snapshot.getTag() == null) {
            // Drop the paired metadata probes before the real placement records its flags.
            tx.originals.remove(pos);
            tx.updates.remove(pos);
        } else if (changed) tx.updates.merge(pos,flags,(a,b) -> a | b);
        else if (!tx.updates.containsKey(pos)) tx.originals.remove(pos);
        return changed;
    }

    public static ToolUseResult use(World world, Entity actor, EnumFace face, Supplier<ToolUseResult> action) {
        if (world.isRemote || capturing(world) || restoring(world)) return action.get();
        var tx = new Placement(world,actor,face);
        ToolUseResult result;
        try {
            result = ScopedValue.where(ACTIVE, tx).call(action::get);
            // Native collision tests temporarily swap metadata and then restore it.
            tx.originals.values().removeIf(s -> s.getState().equals(s.getCurrentState())
                    && (s.getTag() == null || s.equals(BlockSnapshot.create(world,s.getPos(),s.getFlags()))));
            if (!tx.originals.isEmpty() && (result != SUCCESS || tx.vetoed())) result = DENY;
        } catch (RuntimeException | Error failure) {
            try { tx.rollback(); } catch (Throwable restore) { failure.addSuppressed(restore); }
            throw failure;
        }
        if (result == DENY) tx.rollback();
        else tx.commit();
        return result;
    }

    private void resetHand() {
        if (player == null) return;
        if (before != null) before.copyOver(held);
        player.inventory.mainInventory[slot] = held;
    }

    private boolean vetoed() {
        var snapshots = List.copyOf(originals.values());
        var first = snapshots.getFirst();
        var pos = first.getPos();
        var opposite = face == null ? null : face.getOpposite();
        var against = opposite == null ? first.getState() : ((WorldBlockStateAccess)world).getBlockState(
                new BlockPos(opposite.getNeighborX(pos.getX()), opposite.getNeighborY(pos.getY()), opposite.getNeighborZ(pos.getZ())));
        var event = snapshots.size() == 1 ? new BlockEvent.EntityPlaceEvent(first,against,actor)
                : new BlockEvent.EntityMultiPlaceEvent(snapshots,against,actor);
        var after = player == null ? null : player.inventory.mainInventory[slot];
        var consumed = after == held ? ItemStack.copyItemStack(after) : null;
        resetHand();
        if (EVENT_BUS.post(event).isCanceled()) return true;
        if (consumed != null) consumed.copyOver(held);
        if (player != null) player.inventory.mainInventory[slot] = after;
        return false;
    }

    private void rollback() {
        resetHand();
        resetPlacement.run();
        var snapshots = List.copyOf(originals.values()).reversed();
        IllegalStateException failure = null;
        for (var s : snapshots) {
            try {
                if (!restoring(world, () -> s.restore(0))) throw new IllegalStateException("Cannot restore " + s);
            } catch (RuntimeException ex) {
                if (failure == null) failure = new IllegalStateException("Placement rollback failed");
                failure.addSuppressed(ex);
            }
        }
        for (var pos : originals.keySet()) {
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            world.markBlockForUpdate(x,y,z);
            if (player instanceof ServerPlayer server) StateChanges.correct(server,world,x,y,z);
        }
        if (player instanceof ServerPlayer server && server.playerNetServerHandler != null)
            server.sendContainerToPlayer(server.inventoryContainer);
        if (failure != null) throw failure;
    }

    private void commit() {
        for (var s : originals.values()) {
            var pos = s.getPos();
            var state = s.getCurrentState();
            if (!state.isAir() && state.getBlock() != s.getState().getBlock())
                state.getBlock().onBlockAdded(world,pos.getX(),pos.getY(),pos.getZ());
            if (state.equals(s.getCurrentState())) publish(world,pos,s.getState(),updates.getOrDefault(pos,s.getFlags()));
        }
        effects.forEach(Runnable::run);
    }

    public static void publish(World world, BlockPos pos, BlockState old, int flags) {
        if (restoring(world)) return;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var state = ((WorldBlockStateAccess)world).getBlockState(pos);
        if (!old.equals(state)) state.onBlockStateChange(world,pos,old);
        if ((flags & 2) != 0 && (!world.isRemote || (flags & 4) == 0)) world.markBlockForUpdate(x,y,z);
        if (!world.isRemote && (flags & 1) != 0) {
            world.notifyBlockChange(x,y,z,old.isAir() ? 0 : old.getBlock().blockID);
            if (!state.isAir() && state.getBlock().hasComparatorInputOverride())
                world.func_96440_m(x,y,z,state.getBlock().blockID);
        }
    }
}
