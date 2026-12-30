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

    private final net.neoforged.neoforge.common.data.ExistingFileHelper files =
            new net.neoforged.neoforge.common.data.ExistingFileHelper(List.of());

    static HolderLookup.Provider itemAndBlockLookup(Identifier... ids) {
        var builder = new RegistrySetBuilder();
        for (String name : List.of("item", "block")) {
            var key = ResourceKey.<String>createRegistryKey(Identifier.parse(name));
            builder.add(key, context -> {
                for (var id : ids) context.register(ResourceKey.create(key, id), id.toString());
            });
        }
        return builder.build(HolderLookup.Provider.EMPTY);
    }

    private DataGenerator generator() {
        files.useRegistration(itemAndBlockLookup(item), "test"::equals);
        return new org.moddedmite.fishloader.builtin.highway.game.datagen.DataMain(root.resolve("gen"), files, false);
    }

    @Test void scopedRecipesRestoreParentAndKeepExplicitIds() throws IOException {
        var gen = generator();
        gen.getPackGenerator(true, "test/server").addProvider(pack -> new RecipeProvider(pack) {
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
        gen.run();
        assertEquals(List.of(always(), modLoaded("optional"), itemRegistered(item)), conditions("example/recipe/nested"));
        assertEquals(List.of(always(), modLoaded("optional")), conditions("other/recipe/explicit"));
        assertEquals(List.of(always()), conditions("example/recipe/item"));
        assertEquals(List.of(), conditions("test/recipe/plain"));
    }

    @Test void optionalOnlyWhenGuaranteedByTheCondition() throws IOException {
        var foreign = Identifier.parse("peer:token");
        for (var guard : List.of(modLoaded("other"), not(modLoaded("peer")),
                or(modLoaded("peer"), always()), itemRegistered("peer:other"))) {
            var gen = generator();
            gen.getPackGenerator(true, "test/server").addProvider(pack -> new RecipeProvider(pack) {
                @Override protected void buildRecipes(RecipeOutput output) {
                    ShapelessRecipeBuilder.shapeless(item).requires(foreign).save(output.withConditions(guard));
                }
            });
            var error = assertThrows(IllegalStateException.class, () -> gen.run());
            assertTrue(error.getMessage().contains("peer:token"));
        }
        var gen = generator();
        gen.getPackGenerator(true, "test/server").addProvider(pack -> new RecipeProvider(pack) {
            @Override protected void buildRecipes(RecipeOutput output) {
                ShapelessRecipeBuilder.shapeless(item).requires(foreign).save(output.withConditions(modLoaded("peer")));
            }
        });
        gen.run();
        assertTrue(files.diagnostics().getFirst().contains("Optional missing"));
        files.useRegistration(itemAndBlockLookup(item), Set.of("test", "peer")::contains);
        assertThrows(IllegalStateException.class, () -> gen.run());
    }

    @Test void pairedTagsUsePlainTagFiles() throws IOException {
        var gen = generator();
        var lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create(
                new MappedRegistry<>(Registries.BLOCK).freeze(), new MappedRegistry<>(Registries.ITEM).freeze()));
        var pair = BlockItemTagId.create(item, item);
        class Shared extends BlockItemTagsProvider {
            Shared(java.util.function.Function<BlockItemTagId, CombinedAppender> tags) { super(tags); }
            protected void run() {
                tag(pair).replace(true).add(BlockItemId.create(item, item));
            }
        }
        gen.getPackGenerator(true, "server").addProvider(pack -> new BlockTagsProvider(pack, lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForBlocks(tag(id.block()))).run();
            }
        });
        gen.getPackGenerator(true, "server").addProvider(pack -> new ItemTagsProvider(pack, lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForItems(tag(id.item()))).run();
            }
        });
        gen.run();
        for (String type : List.of("item", "block"))
            assertEquals(List.of(), conditions("test/tags/" + type + "/item"));
    }

    @Test void registryScalarUsesValueEnvelopeAndRejectsUnknownKeys() throws IOException {
        ResourceKey<Registry<Integer>> type = ResourceKey.createRegistryKey(Identifier.parse("worldgen/test"));
        var key = ResourceKey.create(type, item);
        var lookup = new RegistrySetBuilder().add(type, ctx -> ctx.register(key, 3)).build(HolderLookup.Provider.EMPTY);
        var gen = generator();
        var entries = gen.getPackGenerator(true, "test/server").addProvider(pack -> new DatapackBuiltinEntriesProvider(pack, lookup, Set.of("test"))
                .add(type, Codec.INT).withConditions(key, never()));
        gen.run();
        assertEquals(List.of(never()), conditions("test/worldgen/test/item"));
        var json = Files.readString(root.resolve("gen/data/test/worldgen/test/item.json"));
        assertEquals(3, JsonParser.parseString(json).getAsJsonObject().get("fish:value").getAsInt());
        entries.withConditions(ResourceKey.create(type, Identifier.parse("test:unknown")), always());
        assertInstanceOf(IllegalArgumentException.class, assertThrows(java.util.concurrent.CompletionException.class, gen::run).getCause());
    }
}
