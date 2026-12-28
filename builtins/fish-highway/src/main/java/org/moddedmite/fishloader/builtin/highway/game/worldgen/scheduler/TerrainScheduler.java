package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.*;
import java.util.concurrent.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** One owner thread per server. Workers see only detached input and their own completion slot. */
public final class TerrainScheduler implements AutoCloseable {
    public record Limits(int workers, int queued, int slots, int subscriptions, long bytes, int ttlTicks) {
        public Limits {
            if (workers<1 || queued<1 || slots<1 || subscriptions<1 || bytes<1 || ttlTicks<1)
                throw new IllegalArgumentException("Invalid terrain limits");
        }
    }

    @FunctionalInterface
    public interface Work {
        PreparedTerrain compute(Chunk target, Runnable checkpoint);
    }

    /** Identity key. Allocate anew for each session, dimension, generator, layout or palette revision. */
    public static final class Binding {
        private final Work work;
        private final long workspace, result;
        public Binding(Work work, long workspace, long result) {
            this.work = Objects.requireNonNull(work);
            if (workspace<1 || result<1 || workspace>Long.MAX_VALUE-result)
                throw new IllegalArgumentException("Invalid terrain reservation");
            this.workspace = workspace;
            this.result = result;
        }
    }

    public record Stats(int slots, int queued, int ready, int subscriptions, long reservedBytes,
                        long merged, long rejected, long cancelled, long expired, long takenOver,
                        long claimed, long failed, int running, long runningTakeovers) {}

    private record Key(Binding binding, Chunk target) {}

    private static final class Job implements Runnable {
        final Key key;
        final BlockingQueue<Job> completions;
        volatile boolean cancelled, computing;
        PreparedTerrain terrain;
        Throwable failure;
        // Owner-only state.
        int subscribers;
        boolean ready;
        long readyTick;

        Job(Key key, BlockingQueue<Job> completions) {
            this.key = key;
            this.completions = completions;
        }

        void checkpoint() {
            if (cancelled) throw new CancellationException();
        }

        public void run() {
            try {
                checkpoint();
                computing = true;
                var output = Objects.requireNonNull(key.binding.work.compute(key.target,this::checkpoint));
                checkpoint();
                if (!key.target.equals(output.target()) || output.estimatedBytes()>key.binding.result)
                    throw new IllegalStateException("Invalid prepared terrain or exceeded reservation for "+key.target);
                terrain = output;
            } catch (Throwable error) {
                failure = error;
                if (error instanceof Error fatal) throw fatal;
            } finally {
                computing = false;
                // Exactly one completion per reserved slot, including cancelled running jobs.
                completions.add(this);
            }
        }
    }

    public final class Subscription implements AutoCloseable {
        private Job job;
        private Subscription(Job job) { this.job = job; }
        public boolean active() {
            checkOwner();
            return job!=null && TerrainScheduler.this.active.get(job.key)==job;
        }
        public void close() {
            checkOwner();
            if (job == null) return;
            var current = job;
            job = null;
            if (active.get(current.key) != current) return;
            subscriptions--;
            if (--current.subscribers == 0) discard(current);
        }
    }

    private final Thread owner = Thread.currentThread();
    private final Limits limits;
    private final ThreadPoolExecutor pool;
    private final ArrayBlockingQueue<Job> completions;
    private final Map<Key,Job> active = new HashMap<>();
    private int slots, subscriptions, ready;
    private long bytes, tick, merged, rejected, cancelled, expired, takenOver, claimed, failed, runningTakeovers;
    private boolean closed;

    public TerrainScheduler(Limits limits) {
        this.limits = limits;
        completions = new ArrayBlockingQueue<>(limits.slots);
        pool = new ThreadPoolExecutor(limits.workers,limits.workers,0,TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(limits.queued),Thread.ofPlatform().daemon().name("highway-terrain-",0).factory());
    }

    private void checkOwner() {
        if (Thread.currentThread()!=owner) throw new IllegalStateException("Off-thread terrain scheduler access");
    }

    private void drain() {
        checkOwner();
        for (Job job; (job=completions.poll())!=null;) {
            bytes -= job.key.binding.workspace;
            if (job.cancelled) {
                release(job);
            } else {
                job.ready = true;
                job.readyTick = tick;
                ready++;
                if (job.failure!=null) failed++;
            }
        }
    }

    private void release(Job job) {
        bytes -= job.key.binding.result;
        slots--;
        job.terrain = null;
        job.failure = null;
    }

    private void detach(Job job) {
        active.remove(job.key);
        subscriptions -= job.subscribers;
        if (job.ready) ready--;
    }

    private void discard(Job job) {
        detach(job);
        cancelled++;
        job.cancelled = true;
        if (job.ready) release(job);
        else if (pool.remove(job)) {
            bytes -= job.key.binding.workspace;
            release(job);
        }
        // A dequeued job keeps both reservations until the worker acknowledges cancellation.
    }

    public Optional<Subscription> request(Binding binding, Chunk target) {
        drain();
        if (closed) throw new IllegalStateException("Terrain scheduler closed");
        var key = new Key(Objects.requireNonNull(binding),Objects.requireNonNull(target));
        var job = active.get(key);
        long cost = binding.workspace+binding.result;
        if (subscriptions>=limits.subscriptions ||
                (job==null && (slots>=limits.slots || cost>limits.bytes-bytes))) {
            rejected++;
            return Optional.empty();
        }
        if (job==null) {
            job = new Job(key,completions);
            try {
                pool.execute(job);
            } catch (RejectedExecutionException full) {
                rejected++;
                return Optional.empty();
            }
            active.put(key,job);
            slots++;
            bytes += cost;
        } else merged++;
        subscriptions++;
        job.subscribers++;
        return Optional.of(new Subscription(job));
    }

    /** Called only on a generation miss. An empty return transfers work to the synchronous caller. */
    public Optional<PreparedTerrain> claim(Binding binding, Chunk target) {
        drain();
        var job = active.get(new Key(binding,target));
        if (job==null) return Optional.empty();
        if (!job.ready) {
            takenOver++;
            if (job.computing) runningTakeovers++;
            discard(job);
            return Optional.empty();
        }
        detach(job);
        try {
            if (job.failure!=null) throw new CompletionException("Terrain computation failed at "+target,job.failure);
            claimed++;
            return Optional.of(job.terrain);
        } finally {
            release(job);
        }
    }

    public void invalidate(Binding binding, Chunk target) {
        checkOwner();
        var job = active.get(new Key(binding,target));
        if (job!=null) discard(job);
    }

    public void tick() {
        checkOwner();
        tick++;
        drain();
        for (var job : List.copyOf(active.values()))
            if (job.ready && tick-job.readyTick>=limits.ttlTicks) {
                expired++;
                discard(job);
            }
    }

    public Stats stats() {
        drain();
        int running = 0;
        for (var job : active.values()) if (job.computing) running++;
        return new Stats(slots,pool.getQueue().size(),ready,subscriptions,bytes,merged,rejected,cancelled,
                expired,takenOver,claimed,failed,running,runningTakeovers);
    }

    public void close() {
        checkOwner();
        closed = true;
        for (var job : List.copyOf(active.values())) discard(job);
        pool.shutdown();
        try {
            if (!pool.awaitTermination(10,TimeUnit.SECONDS))
                throw new IllegalStateException("Terrain workers still active: "+stats());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted closing terrain scheduler",interrupted);
        } finally {
            drain();
        }
    }
}
