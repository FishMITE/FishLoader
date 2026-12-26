package net.minecraft.data;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ReleaseTest {
    @TempDir Path dir;

    @Test void removeOnlyOwnedUnchangedFilesInCompleteScope() throws IOException {
        var output = new PackOutput(dir.resolve("out"));
        var first = new HashCache(output);
        Path stale = output.root().resolve("a"), client = output.root().resolve("b"),
                other = output.root().resolve("c"), manual = output.root().resolve("d");
        Files.createDirectories(output.root());
        byte[] original = {1};
        Files.write(manual, original);
        var server = first.forProvider("a/server/Old");
        server.writeIfNeeded(stale, original);
        server.writeIfNeeded(manual, original);
        first.forProvider("a/client/Old").writeIfNeeded(client, original);
        first.forProvider("b/server/Old").writeIfNeeded(other, original);
        first.finish(Set.of("a/server/Old", "a/client/Old", "b/server/Old"), false);
        var next = new DataGenerator(output);
        next.completeScope("a/server");
        var index = dir.resolve(".out.datagen-cache");
        byte[] before = Files.readAllBytes(index);
        assertThrows(IOException.class, () -> next.run(true));
        assertArrayEquals(before, Files.readAllBytes(index));
        assertArrayEquals(original, Files.readAllBytes(stale));
        Files.writeString(stale, "edited");
        assertThrows(IOException.class, () -> next.run(false));
        assertEquals("edited", Files.readString(stale));
        Files.write(stale, original);
        next.run(false);
        next.run(true);
        assertFalse(Files.exists(stale));
        for (var path : List.of(client, other, manual)) assertArrayEquals(original, Files.readAllBytes(path));
    }

    @Test void strictInventoryAndCrossSideReferences() throws IOException {
        var gen = new DataGenerator(new PackOutput(dir.resolve("out")));
        var files = gen.getExistingFileHelper();
        var id = Identifier.parse("demo:root");
        var relative = Path.of("assets/demo/textures/bg.png");
        gen.addProvider("demo/server", new DataProvider() {
            public String getName() { return "Sample"; }
            public CompletableFuture<?> run(CachedOutput cache) {
                cache.item(id, "result.id", id);
                cache.registry(id, "values[0]", "item", id, true, false);
                cache.registry(id, "values[1]", "block", id, false, true);
                cache.file(id, "display.background", relative);
                cache.writeIfNeeded(dir.resolve("out/data/demo/tags/item/root.json"), new byte[]{1});
                return CompletableFuture.completedFuture(null);
            }
        });
        files.includeClient(false);
        gen.run(false);
        assertEquals(2, files.diagnostics().size());
        assertTrue(files.diagnostics().stream().allMatch(s -> s.startsWith("Unverified external")));
        files.includeClient(true);
        var list = Files.writeString(dir.resolve("dependencies"), "");
        files.dependencyList(list);
        String message = assertThrows(IllegalStateException.class, () -> gen.run(false)).getMessage();
        assertTrue(message.contains("demo/server/Sample demo:root result.id -> item demo:root"));
        assertTrue(message.contains("display.background"));
        assertFalse(message.contains("values[0]"));
        assertEquals(1, files.diagnostics().size());
        assertTrue(files.diagnostics().getFirst().startsWith("Optional missing"));
        files.dependencyList(Files.writeString(list, "item demo:root\n"));
        gen.addProvider("demo/client", new DataProvider() {
            public String getName() { return "Background"; }
            public CompletableFuture<?> run(CachedOutput cache) {
                cache.writeIfNeeded(gen.getPackOutput().root().resolve(relative), new byte[]{2});
                return CompletableFuture.completedFuture(null);
            }
        });
        gen.run(false);
        gen.run(true);
    }

    @Test void changedOutputLeavesOtherTimestampsAndManualFilesAlone() throws IOException {
        var output = new PackOutput(dir.resolve("out"));
        var same = output.root().resolve("same");
        var changed = output.root().resolve("changed");
        var manual = output.root().resolve("manual");
        for (int value = 1; value <= 2; value++) {
            var cache = new HashCache(output);
            var writer = cache.forProvider("p");
            writer.writeIfNeeded(same, new byte[]{1});
            writer.writeIfNeeded(changed, new byte[]{(byte)value});
            cache.finish(Set.of("p"), false);
            if (value == 1) Files.setLastModifiedTime(same, java.nio.file.attribute.FileTime.fromMillis(10000));
        }
        assertEquals(10000, Files.getLastModifiedTime(same).toMillis());
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(changed));
        Files.writeString(manual, "mine");
        var cache = new HashCache(output);
        cache.forProvider("p").writeIfNeeded(manual, new byte[0]);
        assertThrows(IOException.class, () -> cache.finish(Set.of("p"), false));
        assertEquals("mine", Files.readString(manual));
        assertTrue(Files.exists(same));
    }
}
