package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.*;
import net.minecraft.data.recipes.*;
import net.minecraft.data.tags.BlockItemTagsProvider;
import net.minecraft.tags.BlockItemTagId;
import net.minecraft.references.BlockItemId;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ItemTagsProvider;
import net.minecraft.resources.*;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;
import static org.junit.jupiter.api.Assertions.*;

class ConditionalDataTest {
    @TempDir Path root;
    private final Identifier item = Identifier.parse("test:item");

    private List<ICondition> conditions(String path) throws IOException {
        var json = JsonParser.parseString(Files.readString(root.resolve("gen/data/" + path + ".json"))).getAsJsonObject();
        if (!json.has("fish:conditions")) return List.of();
        return ICondition.LIST_CODEC.parse(JsonOps.INSTANCE, json.get("fish:conditions")).getOrThrow();
    }

    private DataGenerator generator(String inventory) throws IOException {
        var gen = new DataGenerator(new PackOutput(root.resolve("gen")));
        gen.getExistingFileHelper().dependencyList(Files.writeString(root.resolve("inventory"), inventory));
        return gen;
    }

    @Test void scopedRecipesRestoreParentAndKeepExplicitIds() throws IOException {
        var gen = generator("item test:item\n");
        gen.addProvider("test/server", new RecipeProvider(gen.getPackOutput()) {
            @Override protected void buildRecipes(RecipeOutput output) {
                var recipe = ShapelessRecipeBuilder.shapeless(item).requires(item);
                try (var outer = output.withContext(b -> b.forMod("example").withConditions(always()))) {
                    try (var inner = outer.withContext(b -> b.withConditions(modLoaded("optional")))) {
                        recipe.save(output.withConditions(itemRegistered(item)), "nested");
                        assertThrows(IllegalStateException.class, outer::close);
                        recipe.save(inner, Identifier.parse("other:explicit"));
                    }
                    recipe.save(output);
                }
                recipe.save(output, "test:plain");
            }
        });
        gen.run(false);
        gen.run(true);
        assertEquals(List.of(always(), modLoaded("optional"), itemRegistered(item)), conditions("example/recipe/nested"));
        assertEquals(List.of(always(), modLoaded("optional")), conditions("other/recipe/explicit"));
        assertEquals(List.of(always()), conditions("example/recipe/item"));
        assertEquals(List.of(), conditions("test/recipe/plain"));
    }

    @Test void optionalOnlyWhenGuaranteedByTheCondition() throws IOException {
        var foreign = Identifier.parse("peer:token");
        for (var guard : List.of(modLoaded("other"), not(modLoaded("peer")),
                or(modLoaded("peer"), always()), itemRegistered("peer:other"))) {
            var gen = generator("item test:item\n");
            gen.addProvider("test/server", new RecipeProvider(gen.getPackOutput()) {
                @Override protected void buildRecipes(RecipeOutput output) {
                    ShapelessRecipeBuilder.shapeless(item).requires(foreign).save(output.withConditions(guard));
                }
            });
            var error = assertThrows(IllegalStateException.class, () -> gen.run(false));
            assertTrue(error.getMessage().contains("peer:token"));
        }
        var gen = generator("item test:item\n");
        gen.addProvider("test/server", new RecipeProvider(gen.getPackOutput()) {
            @Override protected void buildRecipes(RecipeOutput output) {
                ShapelessRecipeBuilder.shapeless(item).requires(foreign).save(output.withConditions(modLoaded("peer")));
            }
        });
        gen.run(false);
        assertTrue(gen.getExistingFileHelper().diagnostics().getFirst().contains("Optional missing"));
        gen.getExistingFileHelper().dependencyList(Files.writeString(root.resolve("inventory"), "item test:item\nitem peer:other\n"));
        assertThrows(IllegalStateException.class, () -> gen.run(true));
    }

    @Test void pairedTagsUsePlainTagFiles() throws IOException {
        var gen = generator("item test:item\nblock test:item\n");
        var lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create(
                new MappedRegistry<>(Registries.BLOCK).freeze(), new MappedRegistry<>(Registries.ITEM).freeze()));
        var pair = BlockItemTagId.create(item, item);
        class Shared extends BlockItemTagsProvider {
            Shared(java.util.function.Function<BlockItemTagId, CombinedAppender> tags) { super(tags); }
            protected void run() {
                tag(pair).replace(true).add(BlockItemId.create(item, item));
            }
        }
        gen.addProvider("server", new BlockTagsProvider(gen.getPackOutput(), lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForBlocks(tag(id.block()))).run();
            }
        });
        gen.addProvider("server", new ItemTagsProvider(gen.getPackOutput(), lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForItems(tag(id.item()))).run();
            }
        });
        gen.run(false);
        for (String type : List.of("item", "block"))
            assertEquals(List.of(), conditions("test/tags/" + type + "/item"));
    }

    @Test void registryScalarUsesValueEnvelopeAndRejectsUnknownKeys() throws IOException {
        ResourceKey<Registry<Integer>> type = ResourceKey.createRegistryKey(Identifier.parse("worldgen/test"));
        var key = ResourceKey.create(type, item);
        var lookup = new RegistrySetBuilder().add(type, ctx -> ctx.register(key, 3)).build();
        var gen = generator("");
        var entries = gen.addProvider("test/server", new DatapackBuiltinEntriesProvider(gen.getPackOutput(), lookup, Set.of("test"))
                .add(type, Codec.INT).withConditions(key, never()));
        gen.run(false);
        assertEquals(List.of(never()), conditions("test/worldgen/test/item"));
        var json = Files.readString(root.resolve("gen/data/test/worldgen/test/item.json"));
        assertEquals(3, JsonParser.parseString(json).getAsJsonObject().get("fish:value").getAsInt());
        entries.withConditions(ResourceKey.create(type, Identifier.parse("test:unknown")), always());
        assertThrows(IllegalArgumentException.class, () -> gen.run(true));
    }
}
