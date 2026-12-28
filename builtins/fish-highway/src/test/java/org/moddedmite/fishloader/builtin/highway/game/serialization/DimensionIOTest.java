package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DimensionIOTest {
    @TempDir Path dir;

    private RegionStorage.Session session(long token) throws IOException {
        Files.write(dir.resolve("session.lock"),ByteBuffer.allocate(8).putLong(token).array());
        return RegionStorage.Session.open(dir);
    }

    private static byte[] bytes(int value) { return new byte[]{(byte)value}; }

    @Test void coalescesBeforeDispatchAndReadsInFlightAndQueuedEdits() throws IOException {
        var io = new DimensionIO(16,1024,session(1));
        var a = io.storage(dir.resolve("a"));
        var b = io.storage(dir.resolve("b"));
        try (io) {
            io.enqueue(a,-1,-1,null,bytes(1),() -> fail());
            assertThrows(RegistrySerializationException.class,() -> io.enqueue(a,-1,-1,null,bytes(2),() -> fail()));
            io.enqueue(a,-1,-1,RegionStorage.stamp(bytes(1)),bytes(2),() -> fail());
            io.enqueue(a,-2,-1,null,bytes(3),() -> fail());
            io.enqueue(b,-1,-1,null,bytes(4),() -> fail());
            assertTrue(a.read(-1,-1).isEmpty());
            assertArrayEquals(bytes(2),io.read(a,-1,-1).orElseThrow());
            io.tick();
            assertArrayEquals(bytes(2),io.read(a,-1,-1).orElseThrow());
            io.enqueue(a,-1,-1,RegionStorage.stamp(bytes(2)),bytes(5),() -> fail());
            assertArrayEquals(bytes(5),io.read(a,-1,-1).orElseThrow());
            io.flush();
            assertArrayEquals(bytes(5),a.read(-1,-1).orElseThrow());
            assertArrayEquals(bytes(3),a.read(-2,-1).orElseThrow());
            assertArrayEquals(bytes(4),b.read(-1,-1).orElseThrow());
            io.enqueue(a,32,33,null,bytes(6),() -> fail());
        }
        assertThrows(IllegalStateException.class,io::tick);
        try (var cache = new RegionStorage.Cache(1)) {
            assertArrayEquals(bytes(6),new RegionStorage(dir.resolve("a"),cache).read(32,33).orElseThrow());
        }
    }

    @Test void sessionLossRetainsNewestEditAndMarksDirtyOnOwner() throws IOException {
        var owner = Thread.currentThread();
        var dirty = new ArrayList<Integer>();
        try (var io = new DimensionIO(16,1024,session(1))) {
            var store = io.storage(dir.resolve("region"));
            store.write(1,0,bytes(1));
            var file = dir.resolve("region/r.0.0.mca");
            var original = Files.readAllBytes(file);
            session(2);
            io.enqueue(store,1,0,RegionStorage.stamp(bytes(1)),bytes(2),() -> {
                assertSame(owner,Thread.currentThread());
                dirty.add(1);
            });
            io.enqueue(store,2,0,null,bytes(4),() -> dirty.add(2));
            io.tick();
            io.enqueue(store,1,0,RegionStorage.stamp(bytes(2)),bytes(3),() -> dirty.add(3));
            assertThrows(RegistrySerializationException.class,io::flush);
            assertEquals(Set.of(1,2,3),Set.copyOf(dirty));
            assertArrayEquals(original,Files.readAllBytes(file));
            assertArrayEquals(bytes(3),io.read(store,1,0).orElseThrow());
            session(1);
            io.flush();
            assertArrayEquals(bytes(3),store.read(1,0).orElseThrow());
            assertArrayEquals(bytes(4),store.read(2,0).orElseThrow());
        }
    }

    @Test void staleRecordAbortsTheWholeRegionButNotOtherRegions() throws IOException {
        try (var io = new DimensionIO(16,1024,session(1))) {
            var store = io.storage(dir.resolve("region"));
            store.write(1,0,bytes(8));
            io.enqueue(store,0,0,null,bytes(1),() -> {});
            io.enqueue(store,1,0,RegionStorage.stamp(bytes(7)),bytes(2),() -> {});
            io.enqueue(store,32,0,null,bytes(3),() -> fail());
            assertThrows(RegistrySerializationException.class,io::flush);
            assertTrue(store.read(0,0).isEmpty());
            assertArrayEquals(bytes(8),store.read(1,0).orElseThrow());
            assertArrayEquals(bytes(3),store.read(32,0).orElseThrow());
            store.write(1,0,bytes(7));
            io.flush();
            assertArrayEquals(bytes(1),store.read(0,0).orElseThrow());
            assertArrayEquals(bytes(2),store.read(1,0).orElseThrow());
        }
    }

    @Test void backpressureAndCacheEviction() throws IOException {
        try (var io = new DimensionIO(2,4,session(1))) {
            var store = io.storage(dir);
            for (int i=0;i<3;i++) io.enqueue(store,i,0,null,bytes(i),() -> fail());
            assertArrayEquals(bytes(0),store.read(0,0).orElseThrow());
            assertTrue(store.read(2,0).isEmpty());
            io.enqueue(store,32,0,null,new byte[4],() -> fail());
            assertArrayEquals(bytes(2),store.read(2,0).orElseThrow());
        }
        try (var cache = new RegionStorage.Cache(1)) {
            var store = new RegionStorage(dir,cache);
            assertArrayEquals(bytes(0),store.read(0,0).orElseThrow());
            assertEquals(1,cache.size());
            assertArrayEquals(new byte[4],store.read(32,0).orElseThrow());
            assertEquals(1,cache.size());
            Files.copy(dir.resolve("r.0.0.mca"),dir.resolve("replacement.mca"));
            Files.move(dir.resolve("replacement.mca"),dir.resolve("r.1.0.mca"),StandardCopyOption.REPLACE_EXISTING);
            assertArrayEquals(bytes(0),store.read(32,0).orElseThrow());
        }
    }

    @Test void prepareIsDurableOrInvisible() throws IOException {
        try (var io = new DimensionIO(16,1024,session(1))) {
            var store = io.storage(dir.resolve("region"));
            session(2);
            assertThrows(RegistrySerializationException.class,() -> io.prepare(store,0,0,bytes(1)));
            assertTrue(io.read(store,0,0).isEmpty());
            session(1);
            io.flush();
            assertTrue(store.read(0,0).isEmpty());
            io.prepare(store,0,0,bytes(2));
            assertArrayEquals(bytes(2),store.read(0,0).orElseThrow());
            assertThrows(RegistrySerializationException.class,() -> io.prepare(store,0,0,bytes(3)));
            assertArrayEquals(bytes(2),store.read(0,0).orElseThrow());
        }
    }
}
