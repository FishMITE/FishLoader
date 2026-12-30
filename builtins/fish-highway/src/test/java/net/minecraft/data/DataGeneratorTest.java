package net.minecraft.data;

import java.util.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import static org.junit.jupiter.api.Assertions.*;

class DataGeneratorTest {
    @TempDir Path dir;

    private static void write(CachedOutput output, Path path, byte[] bytes) throws java.io.IOException {
        output.writeIfNeeded(path, bytes, com.google.common.hash.Hashing.sha1().hashBytes(bytes));
    }

    @Test void stableOutputSortsNestedFieldsAndHashesExactlyWhatItWrites() {
        var input = com.google.gson.JsonParser.parseString("""
                {"z":null,"parent":"test","a":{"b":1,"type":"x"},"neoforge:conditions":[]}
                """);
        var written = new java.util.concurrent.atomic.AtomicReference<String>();
        DataProvider.saveStable((path, bytes, hash) -> {
            assertEquals(com.google.common.hash.Hashing.sha1().hashBytes(bytes), hash);
            written.set(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        }, input, dir.resolve("stable.json")).join();
        assertEquals("""
                {
                  "neoforge:conditions": [],
                  "parent": "test",
                  "a": {
                    "type": "x",
                    "b": 1
                  }
                }""", written.get());
    }

    @Test void failedBatchWriteFailsTheReturnedFuture() {
        var result = DataProvider.saveAll((path, bytes, hash) -> {
            throw new java.io.IOException("write failed");
        }, com.mojang.serialization.Codec.INT, dir::resolve, Map.of("a", 1, "b", 2));
        var failure = assertThrows(java.util.concurrent.CompletionException.class, result::join);
        assertInstanceOf(java.io.UncheckedIOException.class, failure.getCause());
    }

    private static final net.minecraft.WorldVersion VERSION = new net.minecraft.WorldVersion.Simple(
            "fixture", "test", new net.minecraft.world.level.storage.DataVersion(1, "main"), 1,
            net.minecraft.server.packs.metadata.pack.PackFormat.of(104),
            net.minecraft.server.packs.metadata.pack.PackFormat.of(129), new Date(0), false);

    private static DataProvider.Factory<DataProvider> file(String name, byte value) {
        return output -> new DataProvider() {
            public String getName() { return name; }
            public java.util.concurrent.CompletableFuture<?> run(CachedOutput cache) {
                return java.util.concurrent.CompletableFuture.runAsync(() -> {
                    try {
                        write(cache, output.getOutputFolder().resolve(output.getModIdOrThrow() + ".bin"), new byte[]{value});
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
            }
        };
    }

    @Test void cachedGenerationMergesOwnersSkipsSameVersionAndPurgesStaleEntries() throws Exception {
        var first = new DataGenerator.Cached(dir, VERSION, false, "first");
        var second = new DataGenerator.Cached(dir, VERSION, false, "second");
        first.getPackGenerator(true, "one").addProvider(file("a", (byte)1));
        second.getPackGenerator(true, "two").addProvider(file("b", (byte)2));
        first.merge(second);
        assertTrue(second.getProvidersView().isEmpty());
        assertEquals(List.of("one/a", "two/b"), List.copyOf(first.getProvidersView().keySet()));
        first.run();
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(dir.resolve("first.bin")));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(dir.resolve("second.bin")));
        var next = new DataGenerator.Cached(dir, VERSION, false, "first");
        next.getPackGenerator(true, "one").addProvider(file("a", (byte)3));
        next.run();
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(dir.resolve("first.bin")));
        assertFalse(Files.exists(dir.resolve("second.bin")));
        var forced = new DataGenerator.Cached(dir, VERSION, true, "first");
        forced.getPackGenerator(true, "one").addProvider(file("a", (byte)3));
        forced.run();
        assertArrayEquals(new byte[]{3}, Files.readAllBytes(dir.resolve("first.bin")));
        try (var files = Files.list(dir.resolve(".cache"))) {
            var cache = files.toList();
            assertEquals(1, cache.size());
            assertTrue(Files.readString(cache.getFirst()).startsWith("// fixture\t"));
        }
    }

    @Test void cachedRunRepairsFilesChangedByUncachedGeneration() throws Exception {
        var cached = new DataGenerator.Cached(dir, VERSION, true, "demo");
        cached.getPackGenerator(true, "demo-global").addProvider(file("a", (byte)1));
        cached.run();
        var uncached = new DataGenerator.Uncached(dir, "demo");
        uncached.getPackGenerator(true, "demo-global").addProvider(file("a", (byte)2));
        uncached.run();
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(dir.resolve("demo.bin")));
        cached.run();
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(dir.resolve("demo.bin")));
    }

    @Test void disabledProvidersReserveNamesAndUncachedLeavesOtherFilesAlone() throws Exception {
        var gen = new DataGenerator.Uncached(dir, "demo");
        gen.getVanillaPack(false).addProvider(file("skip", (byte)0));
        assertThrows(IllegalStateException.class, () -> gen.getVanillaPack(true).addProvider(file("skip", (byte)1)));
        gen.getBuiltinDatapack(true, "demo", "extra").addProvider(file("data", (byte)7));
        var other = new DataGenerator.Uncached(dir, "other");
        other.getPackGenerator(true, "demo_extra").addProvider(file("data", (byte)2));
        assertThrows(IllegalStateException.class, () -> gen.merge(other));
        Files.writeString(dir.resolve("handwritten"), "untouched");
        gen.run();
        assertEquals("untouched", Files.readString(dir.resolve("handwritten")));
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(dir.resolve("data/demo/datapacks/extra/demo.bin")));
        assertFalse(Files.exists(dir.resolve(".cache")));
        assertFalse(Files.exists(dir.resolve("demo.bin")));
    }

    @Test void cacheClosesAfterProviderCompletionAndSkipsUnchangedBytes() throws Exception {
        var path = dir.resolve("a.json");
        var late = new java.util.concurrent.atomic.AtomicReference<CachedOutput>();
        for (int attempt = 0; attempt < 2; attempt++) {
            var cache = new HashCache(dir, Set.of("example"), VERSION);
            var update = cache.generateUpdate("example", sink -> {
                late.set(sink);
                return DataProvider.saveStable(sink, com.mojang.serialization.Codec.INT, 42, path);
            }).join();
            assertEquals(attempt == 0 ? 1 : 0, update.writes());
            assertThrows(IllegalStateException.class, () -> write(late.get(), path, new byte[]{0}));
            cache.applyUpdate(update);
            cache.purgeStaleAndWrite();
        }
        assertEquals("42", Files.readString(path));
    }

    @Test void forwardBindingAndIsolation() {
        ResourceKey<Registry<String>> type = ResourceKey.createRegistryKey(Identifier.parse("example:test"));
        var key = ResourceKey.create(type,Identifier.parse("example:a"));
        var builder = new RegistrySetBuilder().add(type,ctx -> {
            var pending = ctx.lookup(type).getOrThrow(key);
            assertFalse(pending.isBound());
            assertThrows(IllegalStateException.class,pending::value);
            assertSame(pending,ctx.register(key,"a"));
        });
        var one = builder.build(HolderLookup.Provider.EMPTY);
        var ref = one.lookupOrThrow(type).getOrThrow(key);
        assertEquals("a",ref.value());
        assertNotSame(ref,builder.build(HolderLookup.Provider.EMPTY).lookupOrThrow(type).getOrThrow(key));
        assertThrows(IllegalStateException.class,() -> new RegistrySetBuilder()
                .add(type,ctx -> ctx.lookup(type).getOrThrow(key)).build(HolderLookup.Provider.EMPTY));
    }
}
