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

    @Test void incrementalAndScopedCleanup() throws Exception {
        var out = new PackOutput(dir.resolve("out"));
        var path = out.root().resolve("a.json");
        var cache = new HashCache(out);
        cache.forProvider("a").writeIfNeeded(path,new byte[]{1});
        cache.finish(Set.of("a"),false);
        var time = Files.getLastModifiedTime(path);
        cache.finish(Set.of("a"),false);
        assertEquals(time,Files.getLastModifiedTime(path));
        var empty = new HashCache(out);
        empty.finish(Set.of("b"),false);
        assertTrue(Files.exists(path));
        assertThrows(java.io.IOException.class,() -> empty.finish(Set.of("a"),true));
        empty.finish(Set.of("a"),false);
        assertFalse(Files.exists(path));
    }

    @Test void conflictAndRollback() throws Exception {
        var out = new PackOutput(dir.resolve("out"));
        var cache = new HashCache(out);
        Path path = out.root().resolve("a");
        cache.forProvider("p").writeIfNeeded(path,new byte[]{1});
        assertThrows(IllegalStateException.class,() -> cache.forProvider("q").writeIfNeeded(path,new byte[0]));
        assertThrows(IllegalArgumentException.class,() -> cache.forProvider("q").writeIfNeeded(dir,new byte[0]));
        cache.finish(Set.of("p"),false);
        var next = new HashCache(out);
        next.forProvider("p").writeIfNeeded(path,new byte[]{2});
        next.forProvider("p").writeIfNeeded(path.resolve("child"),new byte[]{3});
        assertThrows(java.io.IOException.class,() -> next.finish(Set.of("p"),false));
        assertArrayEquals(new byte[]{1},Files.readAllBytes(path));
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
        var one = builder.build();
        var ref = one.lookupOrThrow(type).getOrThrow(key);
        assertEquals("a",ref.value());
        assertNotSame(ref,builder.build().lookupOrThrow(type).getOrThrow(key));
        assertThrows(IllegalStateException.class,() -> new RegistrySetBuilder()
                .add(type,ctx -> ctx.lookup(type).getOrThrow(key)).build());
    }
}
