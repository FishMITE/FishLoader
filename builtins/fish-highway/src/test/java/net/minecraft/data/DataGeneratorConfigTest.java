package net.minecraft.data;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.DataGeneratorConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DataGeneratorConfigTest {
    @TempDir Path root;

    private DataGeneratorConfig config(DataGenerator generator, Consumer<Consumer<PackResources>> assets) {
        return new DataGeneratorConfig(Set.of("demo"), root, List.of(),
                CompletableFuture.completedFuture(HolderLookup.Provider.create()),
                false, false, false, true, generator, List.of(), assets);
    }

    @Test void resourceReferencesRespectPackFilters() throws Exception {
        var lower = root.resolve("lower");
        var filter = Files.createDirectory(root.resolve("filter"));
        var hidden = Path.of("data/demo/recipe/hidden.json");
        var visible = Path.of("data/demo/recipe/visible.json");
        Files.createDirectories(lower.resolve(hidden).getParent());
        Files.writeString(lower.resolve(hidden), "{}");
        Files.writeString(lower.resolve(visible), "{}");
        Files.writeString(filter.resolve("pack.mcmeta"), """
                {"filter":{"block":[{"namespace":"demo","path":"recipe/hidden.json"}]}}
                """);
        var roots = List.of(lower, filter);
        var files = new ExistingFileHelper(roots);
        var output = root.resolve("out");
        var generator = new DataGenerator.Uncached(output, "demo");
        try (var config = new DataGeneratorConfig(Set.of("demo"), output, List.of(),
                CompletableFuture.completedFuture(HolderLookup.Provider.create()),
                false, false, false, true, generator, roots, sink -> {})) {
            files.useResourceManager(config::getResourceManager);
            files.require(visible);
            files.validate(new PackOutput(output), Set.of());
            files.require(hidden);
            var error = assertThrows(IllegalStateException.class, () -> files.validate(new PackOutput(output), Set.of()));
            assertTrue(error.getMessage().contains(hidden.toString()));
            files.validate(new PackOutput(output), Set.of(output.resolve(hidden)));
        }
    }

    @Test void mergedProvidersKeepTheirOwnPackEvenWithTheSamePrefix() throws Exception {
        var generator = new DataGenerator.Uncached(root, "demo");
        var second = new DataGenerator.Uncached(root, "demo");
        for (String name : List.of("first", "second")) {
            DataGenerator owner = name.equals("first") ? generator : second;
            owner.getPackGenerator(true, "demo/server", name).addProvider(pack -> new DataProvider() {
                public String getName() { return name; }
                public CompletableFuture<?> run(CachedOutput cache) {
                    var path = Path.of("data/demo/recipe/" + name + ".json");
                    cache.file(net.minecraft.resources.Identifier.parse("demo:entry"), "recipe", path);
                    return DataProvider.saveStable(cache, new com.google.gson.JsonObject(), pack.getOutputFolder().resolve(path));
                }
            });
        }
        generator.merge(second);
        org.moddedmite.fishloader.builtin.highway.game.datagen.WorkerOutput.runValidated(generator, new ExistingFileHelper(List.of()));
        assertTrue(Files.exists(root.resolve("first/data/demo/recipe/first.json")));
        assertTrue(Files.exists(root.resolve("second/data/demo/recipe/second.json")));
    }

    @Test void closeAllPacksOnConstructionAndProviderFailure() {
        for (boolean duringSetup : List.of(true, false)) {
            var generator = new DataGenerator.Uncached(root, "demo");
            var closed = new java.util.ArrayList<String>();
            var primary = new IllegalStateException("generation");
            var cleanup = new IllegalStateException("close");
            var first = new PathPackResources("first", Optional.empty(), root) {
                @Override public void close() {
                    closed.add(packId());
                    throw cleanup;
                }
            };
            var last = new PathPackResources("last", Optional.empty(), root) {
                @Override public void close() { closed.add(packId()); }
            };
            var error = assertThrows(RuntimeException.class, () -> {
                try (var config = config(generator, sink -> {
                    sink.accept(first);
                    sink.accept(last);
                    if (duringSetup) throw primary;
                })) {
                    generator.getVanillaPack(true).addProvider(output -> new DataProvider() {
                        @Override public String getName() { return "failure"; }
                        @Override public CompletableFuture<?> run(CachedOutput cache) {
                            assertTrue(closed.isEmpty());
                            return CompletableFuture.failedFuture(primary);
                        }
                    });
                    generator.run();
                }
            });
            if (duringSetup) assertSame(primary, error);
            else assertSame(primary, assertInstanceOf(CompletionException.class, error).getCause());
            assertArrayEquals(new Throwable[]{cleanup}, error.getSuppressed());
            assertEquals(List.of("first", "last"), closed);
        }
    }
}
