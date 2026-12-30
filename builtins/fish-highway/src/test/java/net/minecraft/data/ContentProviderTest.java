package net.minecraft.data;

import net.minecraft.advancements.criterion.DataComponentMatchers;
import net.minecraft.advancements.criterion.MinMaxBounds.Ints;
import net.minecraft.core.component.predicates.*;
import net.minecraft.world.item.component.UseCooldown;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.recipes.*;
import net.minecraft.data.tags.BlockItemTagsProvider;
import net.minecraft.tags.BlockItemTagId;
import net.minecraft.references.BlockItemId;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ItemTagsProvider;
import net.minecraft.resources.*;
import net.minecraft.tags.*;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;
import static org.junit.jupiter.api.Assertions.*;

class ContentProviderTest {
    @TempDir Path root;
    private final Identifier a = Identifier.parse("test:a");
    private final Identifier b = Identifier.parse("test:b");

    @Test void optionalModConditionsSerializeWithoutLoadingGameClasses() {
        var json = new com.google.gson.JsonObject();
        var conditions = List.of(NeoForgeConditions.modLoaded("absent"),
                NeoForgeConditions.itemRegistered("absent:copper"));
        ICondition.writeConditions(new RegistrySetBuilder().build(HolderLookup.Provider.EMPTY), json, conditions);
        assertEquals(conditions, ICondition.LIST_CODEC.parse(JsonOps.INSTANCE, json.get("fish:conditions")).getOrThrow());
        assertFalse(ICondition.conditionsMatched(JsonOps.INSTANCE, json));
    }

    @Test void localesAndDuplicateKeys() throws Exception {
        var generator = new DataGenerator.Uncached(root.resolve("gen"), "test");
        for (var language : List.of("zh_CN", "en_US")) {
            generator.getPackGenerator(true, "client").addProvider(pack -> new LanguageProvider(pack, "test", language) {
                protected void addTranslations() { add("key", "名称 %1$s"); }
            });
        }
        generator.run();
        assertTrue(Files.readString(root.resolve("gen/assets/test/lang/zh_cn.json")).contains("名称 %1$s"));
        generator.getPackGenerator(true, "client").addProvider(pack -> new LanguageProvider(pack, "test", "fr_fr") {
            protected void addTranslations() { add("dup", "1"); add("dup", "2"); }
        });
        assertThrows(IllegalArgumentException.class, () -> generator.run());
        assertFalse(Files.exists(root.resolve("gen/assets/test/lang/fr_fr.json")));
    }

    @Test void pairedTags() throws Exception {
        var generator = new DataGenerator.Uncached(root.resolve("gen"), "test");
        var blocks = new MappedRegistry<>(Registries.BLOCK);
        var items = new MappedRegistry<>(Registries.ITEM);
        blocks.createRegistrationLookup().getOrThrow(ResourceKey.create(Registries.BLOCK, a));
        items.createRegistrationLookup().getOrThrow(ResourceKey.create(Registries.ITEM, b));
        var lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create(blocks, items));
        var pair = BlockItemTagId.create(a, b);
        class Shared extends BlockItemTagsProvider {
            Shared(java.util.function.Function<BlockItemTagId, CombinedAppender> tags) { super(tags); }
            protected void run() {
                tag(pair).replace(true).add(BlockItemId.create(a, b)).addOptionalTag(BlockItemTagId.create(b, a));
            }
        }
        generator.getPackGenerator(true, "server").addProvider(pack -> new BlockTagsProvider(pack, lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForBlocks(tag(id.block()))).run();
            }
        });
        generator.getPackGenerator(true, "server").addProvider(pack -> new ItemTagsProvider(pack, lookup) {
            protected void addTags(HolderLookup.Provider registries) {
                new Shared(id -> BlockItemTagsProvider.wrapForItems(tag(id.item()))).run();
            }
        });
        generator.run();
        var tags = root.resolve("gen/data/test/tags");
        var item = TagFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(tags.resolve("item/b.json")))).getOrThrow();
        assertEquals(List.of(b.toString(), "#" + a + "?"), item.entries().stream().map(TagEntry::toString).toList());
        assertTrue(Files.readString(tags.resolve("block/a.json")).contains("\"replace\": true"));
    }

    @Test void tierRoundTrip() {
        for (var recipe : List.of(ShapedRecipeBuilder.shaped(b).pattern("A").define('A', a).workbenchTier(a).build(),
                ShapelessRecipeBuilder.shapeless(b).requires(a).workbenchTier(a).build())) {
            var json = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
            assertEquals(a.toString(), json.getAsJsonObject().get("fish:workbench_tier").getAsString());
            assertEquals(recipe, RecipeDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
        assertEquals(127, SimpleCookingRecipeBuilder.smelting(a, b).heatLevel(127).build().heatLevel());
    }

    @Test void smeltingRoundTripAndValidation() {
        var builder = SimpleCookingRecipeBuilder.smelting(CraftingDefinition.Ingredient.of(a,b), b);
        var basic = builder.build();
        assertEquals(1, basic.count());
        assertEquals(1, basic.heatLevel());
        var recipe = builder.heatLevel(4).count(3).build();
        var json = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow().getAsJsonObject();
        assertEquals("minecraft:smelting", json.get("type").getAsString());
        assertEquals(4, json.get("fish:heat_level").getAsInt());
        assertEquals(recipe, RecipeDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertFalse(CraftingDefinition.CODEC.parse(JsonOps.INSTANCE, json).isSuccess());
        assertThrows(IllegalArgumentException.class, () -> builder.heatLevel(0).build());
        assertThrows(IllegalArgumentException.class, () -> builder.heatLevel(128).build());
        assertThrows(IllegalArgumentException.class, () -> builder.heatLevel(1).count(65).build());
        var large = builder.component(Identifier.parse("minecraft:max_stack_size"), com.mojang.serialization.Codec.INT, 80)
                .removeComponent(Identifier.parse("minecraft:lore")).build();
        var encoded = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, large).getOrThrow();
        assertEquals(large, RecipeDefinition.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        var generator = new DataGenerator.Uncached(root.resolve("gen"), "test");
        generator.getPackGenerator(true, "server").addProvider(pack -> new RecipeProvider(pack) {
            protected void buildRecipes(RecipeOutput output) {
                SimpleCookingRecipeBuilder.smelting(a,b).save(output, a);
                ShapelessRecipeBuilder.shapeless(b).requires(a).save(output, a);
            }
        });
        assertThrows(IllegalArgumentException.class, () -> generator.run());
        assertFalse(Files.exists(root.resolve("gen/data/test/recipe/a.json")));
    }

    @Test void recipeRoundTripAndValidation() {
        var recipe = ShapedRecipeBuilder.shaped(a).pattern("C C").define('C', CraftingDefinition.Ingredient.of(a,b)).build();
        var json = CraftingDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
        assertEquals(recipe, CraftingDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertThrows(IllegalArgumentException.class, () -> ShapedRecipeBuilder.shaped(a).pattern("X").build());
        assertThrows(IllegalArgumentException.class, () -> ShapedRecipeBuilder.shaped(a).define('X', b).define('X', a));
        assertThrows(IllegalArgumentException.class, () -> ShapelessRecipeBuilder.shapeless(b,0).requires(a).build());
        var generator = new DataGenerator.Uncached(root.resolve("gen"), "test");
        generator.getPackGenerator(true, "server").addProvider(pack -> new RecipeProvider(pack) {
            protected void buildRecipes(RecipeOutput output) {
                output.accept(a, recipe);
                output.accept(a, recipe);
            }
        });
        assertThrows(IllegalArgumentException.class, () -> generator.run());
        assertFalse(Files.exists(root.resolve("gen/data/test/recipe/a.json")));
    }

    @Test void componentRecipeWithoutGameBootstrap() {
        var key = new ComponentData.Key<>(Identifier.parse("minecraft:use_cooldown"), UseCooldown.CODEC);
        var matcher = DataComponentMatchers.builder().partial(DataComponentPredicates.USE_COOLDOWN,
                new UseCooldownPredicate(Ints.atLeast(10), java.util.Optional.of(b))).build();
        var input = new ComponentData().remove(a).ingredient(b, matcher);
        var recipe = ShapelessRecipeBuilder.shapeless(a).requires(input).component(key, new UseCooldown(25)).build();
        var json = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow().getAsJsonObject();
        var ingredient = json.getAsJsonArray("ingredients").get(0).getAsJsonObject();
        assertTrue(ingredient.getAsJsonObject("components").has("!" + a));
        assertEquals(matcher, DataComponentMatchers.PREDICATES.parse(JsonOps.INSTANCE, ingredient.get("predicates")).getOrThrow());
        assertEquals(recipe, RecipeDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test void componentConditionsWithoutGameBootstrap() {
        var rules = DataComponentMatchers.builder()
                .matching(DataComponentPredicates.HARVEST_LEVEL, Ints.atLeast(2))
                .matching(DataComponentPredicates.LORE, CollectionPredicate.containing("Forged")).build();
        var targets = net.minecraft.advancements.criterion.PredicateTargets.ofId(a);
        var data = new ComponentData();
        var item = data.itemPredicate(targets, Ints.exactly(2), rules);
        var fluid = data.fluidIngredient(targets, rules, true);
        assertEquals(item.get("predicates"), fluid.get("predicates"));
        assertEquals(rules, DataComponentMatchers.PREDICATES.parse(JsonOps.INSTANCE, item.get("predicates")).getOrThrow());
        assertThrows(IllegalArgumentException.class, () -> data.remove(b).itemPredicate(targets, Ints.ANY, rules));
    }

    @Test void namedComponentMatchersWithoutBootstrap() {
        var key = new ComponentData.Key<>(a, com.mojang.serialization.Codec.INT);
        var type = key.type(builder -> builder);
        var rule = DataComponentMatchers.builder().any(type).exact(type, 7).build();
        var json = new ComponentData().itemPredicate(net.minecraft.advancements.criterion.PredicateTargets.EMPTY, Ints.ANY, rule);
        assertEquals(7, json.getAsJsonObject("components").get(a.toString()).getAsInt());
        assertTrue(json.getAsJsonObject("predicates").has("?" + a));
        assertThrows(IllegalArgumentException.class, () -> DataComponentMatchers.builder()
                .partial(DataComponentPredicates.REPAIR_COST, DataComponentPredicates.MAX_DAMAGE.matching(Ints.atLeast(1))));
        assertTrue(net.minecraft.advancements.criterion.MinMaxBounds.Doubles.exactly(0.1).matches(0.1f));
        assertTrue(DataComponentMatchers.PREDICATES.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"minecraft:use_remainder\":{\"coutn\":2}}")).error().isPresent());
    }

    @Test void scopedComponentResultRetainsLookup() {
        ResourceKey<Registry<String>> registry = ResourceKey.createRegistryKey(a);
        var lookup = new RegistrySetBuilder().add(registry, ctx -> ctx.register(ResourceKey.create(registry, b), "v")).build(HolderLookup.Provider.EMPTY);
        var codec = net.minecraft.core.registries.codec.RegistryFixedCodec.create(registry);
        var holder = lookup.lookupOrThrow(registry).getOrThrow(ResourceKey.create(registry, b));
        var data = new ComponentData(lookup).set(a, codec, holder);
        var result = ShapelessRecipeBuilder.shapeless(b).requires(a).components(data).build().output();
        assertSame(holder, result.components().get(a.toString()).read(codec).getOrThrow());
    }
}
