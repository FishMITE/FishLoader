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
    private final EntityPlayer player;
    private final int slot;
    private final ItemStack held, before;
    private final Runnable resetPlacement;
    private boolean rejected;

    public static boolean reject(World world) {
        if (ACTIVE.isBound() && ACTIVE.get().world == world) ACTIVE.get().rejected = true;
        return false;
    }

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
    public static boolean capturing(World world) { return WorldChanges.current(world) != null; }

    public static void afterRollback(World world, Runnable undo) {
        var changes = WorldChanges.current(world);
        if (changes != null) changes.afterRollback(undo);
    }

    public static void afterCommit(World world, Runnable effect) {
        if (capturing(world)) WorldChanges.current(world).afterCommit(effect);
        else if (!restoring(world)) effect.run();
    }

    public static boolean captureDrop(World world, Entity entity) {
        if (!(entity instanceof EntityItem || entity instanceof EntityXPOrb || entity instanceof EntityTNTPrimed)
                || !(capturing(world) || restoring(world))) return false;
        afterCommit(world, () -> world.spawnEntityInWorld(entity));
        return true;
    }

    public static boolean write(World world, BlockPos pos, int flags, BooleanSupplier change) {
        return WorldChanges.current(world).write(pos,flags,change);
    }

    public static ToolUseResult useWithoutEdits(EntityPlayer player, EnumFace face, BooleanSupplier action) {
        if (capturing(player.worldObj)) return DENY;
        return use(player.worldObj, player, face, () -> action.getAsBoolean() ? SUCCESS : PASS, false);
    }

    public static ToolUseResult use(World world, Entity actor, EnumFace face, Supplier<ToolUseResult> action) {
        return use(world, actor, face, action, true);
    }

    private static ToolUseResult use(World world, Entity actor, EnumFace face, Supplier<ToolUseResult> action,
                                     boolean allowChanges) {
        if (world.isRemote || restoring(world) || (ACTIVE.isBound() && ACTIVE.get().world == world))
            return action.get();
        var placement = new Placement(world,actor,face);
        try (var tx = new WorldChanges(world)) {
            tx.afterRollback(placement::resetPlayer);
            var result = ScopedValue.where(ACTIVE, placement).call(action::get);
            var snapshots = tx.changes();
            tx.afterRollback(() -> placement.correct(snapshots));
            if (placement.rejected || result == DENY || (!snapshots.isEmpty() && (!allowChanges || result != SUCCESS || placement.vetoed(snapshots))))
                return DENY;
            try { tx.commit(); }
            catch (net.neoforged.neoforge.common.util.WorldTransaction.PublicationException ex) {
                System.getLogger(Placement.class.getName()).log(System.Logger.Level.ERROR,ex.getMessage(),ex);
            }
            return result;
        }
    }

    private void resetHand() {
        if (player == null) return;
        if (before != null) before.copyOver(held);
        player.inventory.mainInventory[slot] = held;
    }

    private boolean vetoed(List<BlockSnapshot> snapshots) {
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

    private void resetPlayer() {
        resetHand();
        resetPlacement.run();
        if (player instanceof ServerPlayer server && server.playerNetServerHandler != null)
            server.sendContainerToPlayer(server.inventoryContainer);
    }

    private void correct(List<BlockSnapshot> snapshots) {
        if (player instanceof ServerPlayer server) for (var snapshot : snapshots) {
            var pos = snapshot.getPos();
            StateChanges.correct(server,world,pos.getX(),pos.getY(),pos.getZ());
        }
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
