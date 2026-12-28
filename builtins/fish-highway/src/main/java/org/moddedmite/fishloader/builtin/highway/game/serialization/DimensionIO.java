package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * One queue per save. Only the owner sees pending state and dirty callbacks.
 * The worker receives a region and detached, encoded chunk bytes, never a World or Chunk.
 */
public final class DimensionIO implements AutoCloseable {
    private record Key(RegionStorage store, RegionStorage.Pos pos) {}
    private record Region(RegionStorage store,int x,int z) {}
    private record Pending(RegionStorage.Update update, Runnable dirty) {}
    private record Batch(Region region,List<Key> keys,CompletableFuture<Void> completion) {}

    private final Thread owner = Thread.currentThread();
    private final RegionStorage.Cache cache = new RegionStorage.Cache(32);
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Highway region writer").factory());
    private final Map<Key,Pending> pending = new LinkedHashMap<>();
    private final Map<Key,Pending> writing = new HashMap<>();
    private final Deque<Batch> batches = new ArrayDeque<>();
    private final int limit, maxBytes;
    private int bytes;
    private boolean closed;
    private final RegionStorage.Session session;

    public DimensionIO(Path save) throws IOException {
        this(256,64<<20,RegionStorage.Session.open(save));
    }

    DimensionIO(int limit,int maxBytes,RegionStorage.Session session) {
        if (limit<1 || maxBytes<1) throw new IllegalArgumentException("Invalid write queue limits");
        this.limit = limit;
        this.maxBytes = maxBytes;
        this.session = Objects.requireNonNull(session);
    }

    RegionStorage storage(Path directory) {
        var store = new RegionStorage(directory,cache);
        try {
            store.recover(session);
            return store;
        } catch (IOException failure) {
            throw new RegistrySerializationException("Cannot recover region directory "+directory,failure);
        }
    }

    private void check() {
        if (closed || owner!=Thread.currentThread()) throw new IllegalStateException("Closed or foreign dimension I/O");
    }

    Optional<byte[]> read(RegionStorage store,int x,int z) throws IOException {
        check();
        var key = new Key(store,new RegionStorage.Pos(x,z));
        var latest = pending.getOrDefault(key,writing.get(key));
        return latest==null ? store.read(x,z) : Optional.of(latest.update.bytes());
    }

    /** A failed generation handoff must never appear in the read overlay or be retried as an ordinary save. */
    void prepare(RegionStorage store,int x,int z,byte[] data) {
        flush();
        var update = new RegionStorage.Update(new RegionStorage.Pos(x,z),null,data);
        try {
            write(worker,store,List.of(update),session).join();
        } catch (CompletionException failure) {
            throw new RegistrySerializationException("Cannot commit generated chunk "+update.pos(),failure.getCause());
        }
    }

    /** Ownership of the encoded buffer passes to the queue. Coalesce only before submission. */
    void enqueue(RegionStorage store,int x,int z,String expected,byte[] data,Runnable dirty) {
        check();
        if (data.length==0 || data.length>Math.min(maxBytes,RegionStorage.MAX_BYTES))
            throw new RegistrySerializationException("Invalid queued chunk size");
        var key = new Key(store,new RegionStorage.Pos(x,z));
        var old = pending.get(key);
        int growth = data.length-(old==null ? 0 : old.update.bytes().length);
        if (bytes+growth>maxBytes || (old==null && pending.size()+writing.size()>=limit)) {
            flush();
            old = null;
            growth = data.length;
        }
        var previous = old!=null ? old : writing.get(key);
        if (previous!=null && !RegionStorage.stamp(previous.update.bytes()).equals(expected))
            throw new RegistrySerializationException("Stale pending chunk "+key.pos);
        var update = new RegionStorage.Update(key.pos,old==null ? expected : old.update.expected(),data);
        pending.put(key,new Pending(update,dirty));
        bytes += growth;
    }

    private void submit() {
        if (pending.isEmpty() || !batches.isEmpty()) return;
        var groups = new LinkedHashMap<Region,List<Key>>();
        pending.forEach((key,value) -> {
            var region = new Region(key.store,key.pos.x()>>5,key.pos.z()>>5);
            groups.computeIfAbsent(region,k -> new ArrayList<>()).add(key);
        });
        writing.putAll(pending);
        pending.clear();
        groups.forEach((region,keys) -> {
            var updates = keys.stream().map(key -> writing.get(key).update).toList();
            batches.add(new Batch(region,keys,write(worker,region.store,updates,session)));
        });
    }

    private static CompletableFuture<Void> write(Executor executor,RegionStorage store,
                                                  List<RegionStorage.Update> updates,RegionStorage.Session session) {
        return CompletableFuture.runAsync(() -> {
            try {
                store.writeBatch(updates,session);
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        },executor);
    }

    /** A failed batch stays queued. A newer edit must still compare against the last committed record. */
    private void reap(boolean wait) {
        RegistrySerializationException failure = null;
        while (!batches.isEmpty() && (wait || batches.getFirst().completion.isDone())) {
            var batch = batches.removeFirst();
            try {
                batch.completion.join();
                for (var key : batch.keys) bytes -= writing.remove(key).update.bytes().length;
            } catch (CompletionException error) {
                for (var key : batch.keys) {
                    var failed = writing.remove(key);
                    failed.dirty.run();
                    var latest = pending.get(key);
                    if (latest==null) pending.put(key,failed);
                    else {
                        latest.dirty.run();
                        bytes -= failed.update.bytes().length;
                        pending.put(key,new Pending(new RegionStorage.Update(key.pos,failed.update.expected(),
                                latest.update.bytes()),latest.dirty));
                    }
                }
                var problem = new RegistrySerializationException("Cannot commit region "+batch.region,error.getCause());
                if (failure==null) failure = problem;
                else failure.addSuppressed(problem);
            }
        }
        if (failure!=null) throw failure;
    }

    public void tick() {
        check();
        reap(false);
        submit();
    }

    public void flush() {
        check();
        reap(true);
        submit();
        reap(true);
    }

    @Override public void close() {
        if (closed) return;
        check();
        try (var readers = cache; var executor = worker) {
            flush();
        } catch (IOException failure) {
            throw new RegistrySerializationException("Cannot close region cache",failure);
        } finally {
            pending.values().forEach(item -> item.dirty.run());
            closed = true;
        }
    }
}
