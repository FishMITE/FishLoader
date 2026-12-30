package net.minecraft.data;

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
import org.moddedmite.fishloader.builtin.highway.game.datagen.DataMain;
import static org.junit.jupiter.api.Assertions.*;

class DataGeneratorConfigTest {
    @TempDir Path root;

    private DataGeneratorConfig config(DataGenerator generator, Consumer<Consumer<PackResources>> assets) {
        return new DataGeneratorConfig(Set.of("demo"), root, List.of(),
                CompletableFuture.completedFuture(HolderLookup.Provider.create()),
                false, false, false, true, generator, List.of(), assets);
    }

    @Test void closeAllPacksOnConstructionAndProviderFailure() {
        for (boolean duringSetup : List.of(true, false)) {
            var generator = new DataMain(root, new ExistingFileHelper(List.of()), false);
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
