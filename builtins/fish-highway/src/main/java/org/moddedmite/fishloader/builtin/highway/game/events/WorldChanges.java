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
    private State state = State.OPEN;
    @Override public State state() { return state; }
    private boolean reading;

    public WorldChanges(World world) {
        if (world.isRemote || Placement.restoring(world) || (parent != null && (parent.world != world || parent.state != State.OPEN)))
            throw new IllegalStateException("Expected one server world per transaction");
        this.world = world;
        CURRENT.set(this);
    }

    public static WorldTransaction active() { return CURRENT.get(); }

    public static boolean enlist(TileEntity tile) {
        var tx = CURRENT.get();
        if (tx==null) return true;
        if (tile.getWorldObj()!=tx.world || tile.isInvalid() ||
                tile.getWorldObj().getBlockTileEntity(tile.xCoord,tile.yCoord,tile.zCoord)!=tile) return false;
        tx.watch(new BlockPos(tile.xCoord,tile.yCoord,tile.zCoord),2);
        return true;
    }

    static WorldChanges current(World world) {
        var tx = CURRENT.get();
        return tx != null && tx.world == world && !Placement.restoring(world) ? tx : null;
    }

    private void check() {
        if (state != State.OPEN || CURRENT.get() != this) throw new IllegalStateException("Inactive world transaction");
    }

    private void detach(State next) {
        state = next;
        if (parent == null) CURRENT.remove();
        else CURRENT.set(parent);
    }

    @Override public void close() { if (state == State.OPEN) rollback(); }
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

    private static void attempt(RuntimeException failures, String phase, BlockPos pos, Runnable action) {
        try { action.run(); }
        catch (RuntimeException cause) {
            failures.addSuppressed(new IllegalStateException(phase + (pos == null ? "" : " at " + pos),cause));
        }
    }

    private void finishTiles(RuntimeException failures) {
        for (var tile : removed)
            attempt(failures,"remove",new BlockPos(tile.xCoord,tile.yCoord,tile.zCoord),() -> {
                if (tile.isInvalid()) ((IBlockEntityExtension)tile).onRemoved();
            });
        loads.forEach((pos,tile) -> attempt(failures,"load",pos,() -> {
            if (!tile.isInvalid() && world.getBlockTileEntity(pos.getX(),pos.getY(),pos.getZ()) == tile)
                ((IBlockEntityExtension)tile).onLoad();
        }));
    }

    boolean write(BlockPos pos, int flags, BooleanSupplier change) {
        check();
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
            detach(State.COMMITTED);
            return;
        }
        state = State.PREPARING;
        List<Runnable> notifications;
        List<Runnable> deferred;
        try {
            notifications = originals.values().stream()
                    .filter(s -> !s.equals(snapshot(s.getPos(),s.getFlags())))
                    .map(this::prepare).toList();
            deferred = List.copyOf(effects);
        } catch (RuntimeException ex) {
            state = State.OPEN;
            try { rollback(); } catch (RuntimeException failure) { ex.addSuppressed(failure); }
            throw ex;
        }
        detach(State.PUBLISHING);
        try {
            finishTiles(publication);
            notifications.forEach(Runnable::run);
            for (int i=0;i<deferred.size();i++) attempt(publication,"effect "+i,null,deferred.get(i));
        } finally { state = State.COMMITTED; }
        if (publication.getSuppressed().length != 0) throw publication;
    }

    private final PublicationException publication = new PublicationException();

    private Runnable prepare(BlockSnapshot s) {
        var pos = s.getPos();
        var state = s.getCurrentState();
        var old = s.getState();
        int flags = updates.getOrDefault(pos,s.getFlags());
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return () -> {
            attempt(publication,"dirty",pos,() -> world.getChunkFromChunkCoords(x>>4,z>>4).setChunkModified());
            if (state.equals(old))
                attempt(publication,"invalidate",pos,() ->
                        ((net.neoforged.neoforge.common.extensions.ILevelExtension)world).invalidateCapabilities(pos));
            attempt(publication,"added",pos,() -> {
                if (!state.isAir() && state.getBlock()!=old.getBlock() && state.equals(s.getCurrentState()))
                    state.getBlock().onBlockAdded(world,x,y,z);
            });
            attempt(publication,"state",pos,() -> {
                if (!state.equals(old) && state.equals(s.getCurrentState())) state.onBlockStateChange(world,pos,old);
            });
            if ((flags & 2)!=0) attempt(publication,"sync",pos,() -> world.markBlockForUpdate(x,y,z));
            if ((flags & 1)!=0) {
                attempt(publication,"neighbors",pos,() -> {
                    if (state.equals(s.getCurrentState())) world.notifyBlockChange(x,y,z,old.isAir()?0:old.getBlock().blockID);
                });
                attempt(publication,"comparator",pos,() -> {
                    if (!state.isAir() && state.equals(s.getCurrentState()) && state.getBlock().hasComparatorInputOverride())
                        world.func_96440_m(x,y,z,state.getBlock().blockID);
                });
            }
        };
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
        } finally { detach(State.ROLLED_BACK); }
        if (parent != null) {
            parent.loads.putAll(loads);
            parent.removed.addAll(removed);
        } else {
            finishTiles(failure);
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
