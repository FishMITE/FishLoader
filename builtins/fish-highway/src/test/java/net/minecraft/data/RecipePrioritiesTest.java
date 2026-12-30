package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.crafting.RecipePriorityManager;
import net.neoforged.neoforge.common.data.RecipePrioritiesProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecipePrioritiesTest {
    @TempDir Path root;

    @Test void generatedPacksReplaceThenMergeByRecipeKey() throws Exception {
        var lookup = new CompletableFuture<HolderLookup.Provider>();
        var base = root.resolve("base");
        var reset = root.resolve("reset");
        var overlay = root.resolve("overlay");
        var path = Path.of("data/neoforge/recipe_priorities.json");
        var provider = new RecipePrioritiesProvider(new PackOutput(base).withModId("demo"), lookup) {
            protected void start() {
                assertSame(lookup.join(), registries);
                add("removed", 9);
            }
        };
        var pending = provider.run(CachedOutput.NO_CACHE);
        assertFalse(pending.isDone());
        lookup.complete(HolderLookup.Provider.create());
        pending.join();
        assertFalse(JsonParser.parseString(Files.readString(base.resolve(path))).getAsJsonObject().has("replace"));
        new RecipePrioritiesProvider(new PackOutput(reset).withModId("demo"), lookup) {
            protected void start() {
                replacing();
                add("shared", 2);
                add(Identifier.parse("other:kept"), -1);
            }
        }.run(CachedOutput.NO_CACHE).join();
        new RecipePrioritiesProvider(new PackOutput(overlay).withModId("demo"), lookup) {
            protected void start() {
                add("shared", 4);
            }
        }.run(CachedOutput.NO_CACHE).join();

        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(
                new PathPackResources("base", Optional.empty(), base),
                new PathPackResources("reset", Optional.empty(), reset),
                new PathPackResources("overlay", Optional.empty(), overlay)))) {
            var priorities = RecipePriorityManager.load(resources);
            assertEquals(0, priorities.priority(Identifier.parse("demo:removed")));
            assertEquals(-1, priorities.priority(Identifier.parse("other:kept")));
            var key = ResourceKey.create(Registries.RECIPE, Identifier.parse("demo:shared"));
            assertEquals(key, Recipe.KEY_CODEC.parse(JsonOps.INSTANCE,
                    Recipe.KEY_CODEC.encodeStart(JsonOps.INSTANCE, key).getOrThrow()).getOrThrow());
            assertEquals(4, priorities.getRecipePriorities().getInt(key));
            assertThrows(UnsupportedOperationException.class, () -> priorities.getRecipePriorities().put(key, 0));
        }
    }
}
