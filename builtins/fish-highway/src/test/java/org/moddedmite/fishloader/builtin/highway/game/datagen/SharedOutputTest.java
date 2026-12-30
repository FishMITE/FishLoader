package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.google.common.hash.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.data.event.DataGeneratorConfig;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.minecraft.data.PackOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SharedOutputTest {
    @TempDir Path dir;

    private WorkerOutput worker(Path root, String side) {
        return new WorkerOutput(root, new ExistingFileHelper(List.of()), side);
    }

    private void write(WorkerOutput worker, String owner, Path path, byte value) throws IOException {
        var pack = new PackOutput(path.getParent()).withModId("demo");
        byte[] bytes = {value};
        worker.wrap(owner, pack, CachedOutput.NO_CACHE).writeIfNeeded(path, bytes, Hashing.sha1().hashBytes(bytes));
    }

    @Test void mergedCacheHitsStillValidateDependenciesAndKeepBothOwners() throws IOException {
        var root = dir.resolve("worker");
        var input = dir.resolve("existing");
        var dependency = Path.of("data/demo/recipe/required.json");
        Files.createDirectories(input.resolve(dependency).getParent());
        Files.writeString(input.resolve(dependency), "{}");
        var mods = Set.of("one", "two");
        for (int pass = 0; pass < 2; pass++) {
            var worker = new WorkerOutput(root, new ExistingFileHelper(List.of(input)), "server");
            try (var config = new DataGeneratorConfig(mods, root, List.of(),
                    CompletableFuture.completedFuture(HolderLookup.Provider.EMPTY),
                    false, false, false, true, null, List.of(), sink -> {})) {
                for (var mod : mods) {
                    var gen = config.makeGenerator(path -> path, false, mod);
                    gen.setOutputDecorator(worker);
                    gen.getPackGenerator(true, mod + "-global").addProvider(pack -> new DataProvider() {
                        public String getName() { return "fixture"; }
                        public CompletableFuture<?> run(CachedOutput cache) {
                            cache.file(Identifier.parse("demo:entry"), "recipe", dependency);
                            return DataProvider.saveStable(cache, new com.google.gson.JsonObject(),
                                    pack.getOutputFolder().resolve(pack.getModIdOrThrow() + ".json"));
                        }
                    });
                }
                config.runAll();
                assertEquals(Set.of("one/server/one-global/fixture", "two/server/two-global/fixture"),
                        worker.entries().stream().map(SharedOutput.Entry::owner).collect(java.util.stream.Collectors.toSet()));
                if (pass == 0) {
                    worker.validate();
                    Files.delete(input.resolve(dependency));
                } else {
                    assertThrows(IllegalStateException.class, worker::validate);
                }
            }
        }
    }

    @Test void singleSideCleanupPreservesHandwrittenResources() throws IOException {
        var out = dir.resolve("out");
        SharedOutput.main(new String[]{"--server", stage("server", 1).toString(), "--output", out.toString()});
        var note = Files.writeString(out.resolve("note"), "keep");
        var empty = stage("server", -1).toString();
        assertThrows(IOException.class, () -> SharedOutput.main(new String[]{"--server", empty, "--output", out.toString(), "--validate"}));
        assertTrue(Files.exists(out.resolve("data/shared.json")));
        SharedOutput.main(new String[]{"--server", empty, "--output", out.toString()});
        assertFalse(Files.exists(out.resolve("data/shared.json")));
        assertEquals("keep", Files.readString(note));
    }

    private Path stage(String side, int value) throws IOException {
        Path root = dir.resolve(side);
        var batch = worker(root, side);
        if (value >= 0) write(batch, "shared", root.resolve("data/shared.json"), (byte)value);
        new SharedOutput(new PackOutput(root)).writeManifest(batch.entries());
        return root;
    }

    @Test void bothSidesRetainOwnershipUntilLastOneDropsTheFile() throws IOException {
        Path target = dir.resolve("combined");
        Path file = target.resolve("data/shared.json");
        SharedOutput.main(new String[]{"--server", stage("server", 1).toString(),
                "--client", stage("client", 1).toString(), "--output", target.toString()});
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(file));
        SharedOutput.main(new String[]{"--server", stage("server", -1).toString(), "--output", target.toString()});
        assertTrue(Files.exists(file));
        SharedOutput.main(new String[]{"--client", stage("client", -1).toString(), "--output", target.toString()});
        assertFalse(Files.exists(file));
    }

    @Test void conflictingOutputsAndValidationNeverPartiallyPublish() throws IOException {
        Path target = dir.resolve("combined");
        Path file = target.resolve("data/shared.json");
        var client = stage("client", 1).toString();
        SharedOutput.main(new String[]{"--client", client, "--output", target.toString()});
        var manifest = dir.resolve(".combined.datagen-cache");
        var original = Files.readAllBytes(manifest);
        var server = stage("server", 2).toString();
        var error = assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--server", server, "--client", client, "--output", target.toString()}));
        assertTrue(error.getMessage().contains("demo/server/shared"));
        assertTrue(error.getMessage().contains("demo/client/shared"));
        assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--server", server, "--output", target.toString()}));
        var changed = stage("client", 3).toString();
        assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--client", changed, "--validate", "--output", target.toString()}));
        assertArrayEquals(original, Files.readAllBytes(manifest));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(file));
    }

    @Test void conflictAndRollback() throws IOException {
        var output = new PackOutput(dir.resolve("out"));
        var source = dir.resolve("first");
        var batch = worker(source, "server");
        var path = output.getOutputFolder().resolve("a");
        write(batch, "p", source.resolve("a"), (byte)1);
        assertThrows(IllegalStateException.class, () -> write(batch, "q", source.resolve("a"), (byte)0));
        assertThrows(IllegalArgumentException.class, () -> write(batch, "q", dir, (byte)0));
        var stale = output.getOutputFolder().resolve("obsolete");
        write(batch, "p", source.resolve("obsolete"), (byte)4);
        new SharedOutput(new PackOutput(source)).writeManifest(batch.entries());
        SharedOutput.main(new String[]{"--server", source.toString(), "--output", output.getOutputFolder().toString()});
        var manifest = dir.resolve(".out.datagen-cache");
        var index = Files.readAllBytes(manifest);
        var blocker = Files.writeString(output.getOutputFolder().resolve("z"), "handwritten");
        var second = dir.resolve("second");
        var next = worker(second, "server");
        write(next, "p", second.resolve("a"), (byte)2);
        write(next, "p", second.resolve("obsolete/nested/child"), (byte)3);
        write(next, "p", second.resolve("z/child"), (byte)5);
        new SharedOutput(new PackOutput(second)).writeManifest(next.entries());
        var failure = assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--server", second.toString(), "--output", output.getOutputFolder().toString()}));
        assertTrue(failure.getMessage().contains(blocker.toString()), failure.toString());
        assertEquals(0, failure.getSuppressed().length);
        assertArrayEquals(index, Files.readAllBytes(manifest));
        assertEquals("handwritten", Files.readString(blocker));
        assertArrayEquals(new byte[]{4}, Files.readAllBytes(stale));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(path));
    }
}
