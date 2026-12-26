package net.neoforged.neoforge.capabilities;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.World;
import net.minecraft.core.BlockPos;

/** Owned by one world, accessed on its tick thread. */
public final class CapabilityListenerHolder {
    public interface Access {
        CapabilityListenerHolder highway$listeners();
    }

    public static CapabilityListenerHolder of(World world) {
        return ((Access) world).highway$listeners();
    }

    private static final class Entry extends WeakReference<ICapabilityInvalidationListener> {
        final BlockPos pos;
        boolean notifying;
        Entry(BlockPos pos, ICapabilityInvalidationListener listener, ReferenceQueue<ICapabilityInvalidationListener> queue) {
            super(listener, queue);
            this.pos = pos;
        }
    }

    private final ReferenceQueue<ICapabilityInvalidationListener> queue = new ReferenceQueue<>();
    private final Map<Long, Map<BlockPos, List<Entry>>> chunks = new HashMap<>();
    private boolean closed;

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }
    private static long key(BlockPos pos) { return key(pos.getX() >> 4, pos.getZ() >> 4); }

    public boolean isClosed() { return closed; }
    public boolean isEmpty() { return chunks.isEmpty(); }

    public void addListener(BlockPos pos, ICapabilityInvalidationListener listener) {
        if (closed) throw new IllegalStateException("World closed");
        Objects.requireNonNull(listener);
        var entries = chunks.computeIfAbsent(key(pos), ignored -> new HashMap<>())
                .computeIfAbsent(pos, ignored -> new ArrayList<>());
        for (var entry : entries) if (entry.get() == listener) return;
        entries.add(new Entry(pos, listener, queue));
    }

    private void remove(Entry entry) {
        long key = key(entry.pos);
        var positions = chunks.get(key);
        if (positions == null) return;
        var entries = positions.get(entry.pos);
        if (entries == null) return;
        entries.remove(entry);
        if (entries.isEmpty()) positions.remove(entry.pos);
        if (positions.isEmpty()) chunks.remove(key);
    }

    public void clean() {
        for (Entry entry; (entry = (Entry) queue.poll()) != null;) remove(entry);
    }

    public void invalidatePos(BlockPos pos) {
        var positions = chunks.get(key(pos));
        if (positions == null) return;
        var entries = positions.get(pos);
        if (entries == null) return;
        for (var entry : List.copyOf(entries)) {
            if (entry.notifying) continue;
            entry.notifying = true;
            var listener = entry.get();
            try {
                if (listener == null || !listener.onInvalidate()) remove(entry);
            } catch (RuntimeException ex) {
                System.getLogger(CapabilityListenerHolder.class.getName()).log(System.Logger.Level.ERROR,
                        "Capability listener failed at " + pos, ex);
            } finally {
                entry.notifying = false;
            }
        }
    }

    public void invalidateChunk(int x, int z) {
        var positions = chunks.get(key(x, z));
        if (positions != null) List.copyOf(positions.keySet()).forEach(this::invalidatePos);
    }

    public void close() {
        if (closed) return;
        closed = true;
        for (var positions : List.copyOf(chunks.values()))
            List.copyOf(positions.keySet()).forEach(this::invalidatePos);
        chunks.clear();
    }
}
