package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.World;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.extensions.IBlockEntityExtension;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.WorldTransaction;

/** Thread-confined savepoints. Native writes remain visible to subsequent reads. */
public final class WorldChanges implements WorldTransaction {
    private static final ThreadLocal<WorldChanges> CURRENT = new ThreadLocal<>();
    private final WorldChanges parent = CURRENT.get();
    private final World world;
    private final Map<BlockPos, BlockSnapshot> originals = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> updates = new HashMap<>();
    private final List<Runnable> effects = new ArrayList<>();
    private final List<Runnable> undo = new ArrayList<>();
    private final Map<BlockPos, TileEntity> loads = new LinkedHashMap<>();
    private final Set<TileEntity> removed = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean closed;
    private boolean reading;

    public WorldChanges(World world) {
        if (world.isRemote || Placement.restoring(world) || (parent != null && parent.world != world))
            throw new IllegalStateException("Expected one server world per transaction");
        this.world = world;
        CURRENT.set(this);
    }

    static WorldChanges current(World world) {
        var tx = CURRENT.get();
        return tx != null && tx.world == world && !Placement.restoring(world) ? tx : null;
    }

    private void check() {
        if (closed || CURRENT.get() != this) throw new IllegalStateException("Inactive world transaction");
    }

    private void detach() {
        check();
        closed = true;
        if (parent == null) CURRENT.remove();
        else CURRENT.set(parent);
    }

    @Override public void close() { if (!closed) rollback(); }
    @Override public void afterCommit(Runnable effect) { check(); effects.add(Objects.requireNonNull(effect)); }
    @Override public void afterRollback(Runnable action) { check(); undo.add(Objects.requireNonNull(action)); }

    private BlockSnapshot snapshot(BlockPos pos, int flags) {
        reading = true;
        try { return BlockSnapshot.create(world,pos,flags); }
        finally { reading = false; }
    }

    @Override public void watch(BlockPos pos, int flags) {
        check();
        if (!world.isWithinBlockBounds(pos.getX(),pos.getY(),pos.getZ()))
            throw new IllegalArgumentException("Out of bounds " + pos);
        originals.computeIfAbsent(pos, p -> snapshot(p,flags));
        updates.merge(pos,flags,(a,b) -> a | b);
    }

    public static void beforeTileChange(World world, int x, int y, int z) {
        var tx = current(world);
        if (tx == null || tx.reading || !world.isWithinBlockBounds(x,y,z)) return;
        var pos = new BlockPos(x,y,z);
        if (!tx.originals.containsKey(pos)) tx.watch(pos,2);
    }

    public static void load(World world, TileEntity tile) {
        var tx = CURRENT.get();
        if (tx != null && tx.world == world)
            tx.loads.put(new BlockPos(tile.xCoord,tile.yCoord,tile.zCoord),tile);
        else ((IBlockEntityExtension)tile).onLoad();
    }

    public static void removed(World world, TileEntity tile) {
        var tx = CURRENT.get();
        if (tx == null || tx.world != world) {
            ((IBlockEntityExtension)tile).onRemoved();
            return;
        }
        // A provisional instance never received onLoad.
        var pos = new BlockPos(tile.xCoord,tile.yCoord,tile.zCoord);
        for (var scope = tx; scope != null; scope = scope.parent)
            if (scope.loads.get(pos) == tile) return;
        tx.removed.add(tile);
    }

    private void finishTiles() {
        for (var tile : removed)
            if (tile.isInvalid()) ((IBlockEntityExtension)tile).onRemoved();
        for (var tile : loads.values())
            if (!tile.isInvalid() && world.getBlockTileEntity(tile.xCoord,tile.yCoord,tile.zCoord) == tile)
                ((IBlockEntityExtension)tile).onLoad();
    }

    boolean write(BlockPos pos, int flags, BooleanSupplier change) {
        var original = originals.computeIfAbsent(pos, p -> snapshot(p,flags));
        boolean changed = change.getAsBoolean();
        if (changed && flags == 0 && original.getFlags() == 0 && updates.getOrDefault(pos,0) == 0
                && original.getTag() == null && original.getState().equals(original.getCurrentState())) {
            // Native collision checks temporarily swap metadata.
            originals.remove(pos);
            updates.remove(pos);
        } else if (changed) updates.merge(pos,flags,(a,b) -> a | b);
        else if (!updates.containsKey(pos)) originals.remove(pos);
        return changed;
    }

    @Override public List<BlockSnapshot> changes() {
        check();
        return originals.values().stream().filter(s -> !s.getState().equals(s.getCurrentState())
                || !s.equals(snapshot(s.getPos(),s.getFlags()))).toList();
    }

    @Override public void commit() {
        check();
        if (parent != null) {
            originals.forEach(parent.originals::putIfAbsent);
            updates.forEach((p,f) -> parent.updates.merge(p,f,(a,b) -> a | b));
            parent.loads.putAll(loads);
            parent.removed.addAll(removed);
            parent.effects.addAll(effects);
            parent.undo.addAll(undo);
            detach();
            return;
        }
        var changed = changes();
        detach();
        finishTiles();
        for (var s : changed) {
            var pos = s.getPos();
            var state = s.getCurrentState();
            if (state.equals(s.getState())) {
                // In-place inventory and attachment edits need not call markDirty themselves.
                world.getChunkFromChunkCoords(pos.getX() >> 4,pos.getZ() >> 4).setChunkModified();
                ((net.neoforged.neoforge.common.extensions.ILevelExtension)world).invalidateCapabilities(pos);
            }
            if (!state.isAir() && state.getBlock() != s.getState().getBlock())
                state.getBlock().onBlockAdded(world,pos.getX(),pos.getY(),pos.getZ());
            if (state.equals(s.getCurrentState()))
                Placement.publish(world,pos,s.getState(),updates.getOrDefault(pos,s.getFlags()));
        }
        effects.forEach(Runnable::run);
    }

    @Override public void rollback() {
        check();
        var failure = new IllegalStateException("World rollback failed");
        try {
            for (var s : List.copyOf(originals.values()).reversed()) {
                try {
                    if (!Placement.restoring(world, () -> s.restore(0)))
                        throw new IllegalStateException("Cannot restore " + s);
                } catch (RuntimeException ex) { failure.addSuppressed(ex); }
            }
        } finally { detach(); }
        if (parent != null) {
            parent.loads.putAll(loads);
            parent.removed.addAll(removed);
        } else {
            try { finishTiles(); } catch (RuntimeException ex) { failure.addSuppressed(ex); }
        }
        for (var pos : originals.keySet()) {
            try { world.markBlockForUpdate(pos.getX(),pos.getY(),pos.getZ()); }
            catch (RuntimeException ex) { failure.addSuppressed(ex); }
        }
        for (var action : undo.reversed()) {
            try { action.run(); } catch (RuntimeException ex) { failure.addSuppressed(ex); }
        }
        if (failure.getSuppressed().length != 0) throw failure;
    }
}
