package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainScheduler.*;

import static org.junit.jupiter.api.Assertions.*;

class SchedulingTest {
    private static final Chunk A = new Chunk(0,0), B = new Chunk(1,0), C = new Chunk(2,0);
    private static PreparedTerrain empty(Chunk c) {
        var region = new MemoryRegion<>(new HeightRange(0,16),c.x(),c.z(),0,0,List.of("air"));
        return new PreparedTerrain(c,region,List.of(),List.of(),List.of());
    }

    private static void await(CountDownLatch gate) {
        try {
            assertTrue(gate.await(5,TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static void until(BooleanSupplier done) {
        long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while (!done.getAsBoolean()) {
            if (System.nanoTime()-deadline>=0) fail("Missing terrain completion");
            Thread.yield();
        }
    }

    @Test void mergedSubscriptionsAndQueuePressure() {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var input = new Binding((chunk,check) -> {
            calls.incrementAndGet();
            entered.countDown();
            await(resume);
            return empty(chunk);
        },500,500);
        try (var pool = new TerrainScheduler(new Limits(1,1,4,3,4000,2))) {
            var first = pool.request(input,A).orElseThrow();
            await(entered);
            var other = pool.request(input,A).orElseThrow();
            var queued = pool.request(input,B).orElseThrow();
            assertTrue(pool.request(input,A).isEmpty());
            first.close();
            first.close();
            assertTrue(pool.request(input,C).isEmpty());
            assertEquals(1,pool.stats().queued());
            queued.close();
            assertEquals(1000,pool.stats().reservedBytes());
            resume.countDown();
            until(() -> pool.stats().ready()==1);
            assertEquals(500,pool.stats().reservedBytes());
            assertTrue(pool.claim(input,A).isPresent());
            assertTrue(pool.claim(input,A).isEmpty());
            other.close();
            assertEquals(1,calls.get());
            assertEquals(1,pool.stats().merged());
            assertEquals(2,pool.stats().rejected());
            assertEquals(0,pool.stats().subscriptions());
            assertEquals(0,pool.stats().reservedBytes());
        } finally { resume.countDown(); }
    }

    @Test void lastSubscriberCancelsRunningWorkAndKeepsTheReservationUntilExit() {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var observed = new CountDownLatch(1);
        try (var pool = new TerrainScheduler(new Limits(1,1,1,2,1000,2))) {
            var input = new Binding((chunk,check) -> {
                assertThrows(IllegalStateException.class,pool::stats);
                entered.countDown();
                await(resume);
                assertThrows(CancellationException.class,check::run);
                observed.countDown();
                return empty(chunk);
            },500,500);
            var first = pool.request(input,A).orElseThrow();
            var last = pool.request(input,A).orElseThrow();
            await(entered);
            first.close();
            assertEquals(0,pool.stats().cancelled());
            last.close();
            assertEquals(1,pool.stats().cancelled());
            assertEquals(1000,pool.stats().reservedBytes());
            resume.countDown();
            await(observed);
            until(() -> pool.stats().slots()==0);
            assertTrue(pool.claim(input,A).isEmpty());
            assertEquals(0,pool.stats().reservedBytes());
        } finally { resume.countDown(); }
    }

    @Test void takeoverCannotReleaseOrPublishOverReplacement() {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var fresh = empty(A);
        var input = new Binding((chunk,check) -> {
            if (calls.incrementAndGet()>1) return fresh;
            entered.countDown();
            await(resume);
            return empty(chunk);
        },500,500);
        try (var pool = new TerrainScheduler(new Limits(2,2,3,3,2000,2))) {
            var old = pool.request(input,A).orElseThrow();
            await(entered);
            assertTrue(pool.claim(input,A).isEmpty());
            assertEquals(1000,pool.stats().reservedBytes());
            pool.request(input,A).orElseThrow();
            old.close();
            until(() -> pool.stats().ready()==1);
            assertTrue(pool.request(input,B).isEmpty());
            resume.countDown();
            until(() -> pool.stats().slots()==1);
            assertSame(fresh,pool.claim(input,A).orElseThrow());
            assertEquals(1,pool.stats().takenOver());
            assertEquals(0,pool.stats().reservedBytes());
        } finally { resume.countDown(); }
    }

    @Test void slotLimitExpiryFailureAndBindingIsolation() {
        var cause = new IllegalArgumentException("injected");
        Work work = (c,check) -> {
            if (c.equals(B)) throw cause;
            return empty(c);
        };
        var input = new Binding(work,500,500);
        var reopened = new Binding(work,500,500);
        try (var pool = new TerrainScheduler(new Limits(1,2,1,2,3000,2))) {
            pool.request(input,A).orElseThrow();
            until(() -> pool.stats().ready()==1);
            assertTrue(pool.claim(reopened,A).isEmpty());
            assertTrue(pool.request(reopened,A).isEmpty());
            pool.tick();
            assertEquals(1,pool.stats().slots());
            pool.tick();
            assertEquals(1,pool.stats().expired());
            pool.request(reopened,A).orElseThrow();
            pool.invalidate(reopened,A);
            until(() -> pool.stats().slots()==0);
            assertTrue(pool.claim(reopened,A).isEmpty());
            pool.request(input,B).orElseThrow();
            until(() -> pool.stats().ready()==1);
            assertSame(cause,assertThrows(CompletionException.class,() -> pool.claim(input,B)).getCause());
            var small = new Binding(work,500,1);
            pool.request(small,A).orElseThrow();
            until(() -> pool.stats().ready()==1);
            assertThrows(CompletionException.class,() -> pool.claim(small,A));
            assertEquals(2,pool.stats().failed());
            assertEquals(0,pool.stats().reservedBytes());
        }
    }

    @Test void closeCancelsQueuedRunningAndReadyWithoutOwnerCallbacks() {
        var entered = new CountDownLatch(1);
        var input = new Binding((c,check) -> {
            if (c.equals(A)) return empty(c);
            entered.countDown();
            long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime()-deadline<0) check.run();
            throw new AssertionError("Cancellation never observed");
        },500,500);
        var pool = new TerrainScheduler(new Limits(1,2,3,3,3000,2));
        try (pool) {
            pool.request(input,A).orElseThrow();
            until(() -> pool.stats().ready()==1);
            pool.request(input,B).orElseThrow();
            await(entered);
            pool.request(input,C).orElseThrow();
        }
        assertEquals(0,pool.stats().slots());
        assertEquals(0,pool.stats().subscriptions());
        assertEquals(0,pool.stats().reservedBytes());
        assertThrows(IllegalStateException.class,() -> pool.request(input,A));
    }
}
