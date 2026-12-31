package net.minecraft.data;

import net.minecraft.advancements.criterion.DataComponentMatchers;
import net.minecraft.advancements.criterion.MinMaxBounds.Ints;
import net.minecraft.core.component.predicates.*;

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
        assertEquals(conditions, ICondition.LIST_CODEC.parse(JsonOps.INSTANCE, json.get("neoforge:conditions")).getOrThrow());
        assertFalse(ICondition.conditionsMatched(JsonOps.INSTANCE, json));
    }

    @Test void localesAndDuplicateKeys() throws Exception {
        var generator = new DataGenerator.Uncached(root.resolve("gen"), "test");
        for (var language : List.of("zh_CN", "en_US")) {
            generator.getPackGenerator(true, "client").addProvider(pack -> new LanguageProvider(pack, language) {
                protected void addTranslations() { add("key", "名称 %1$s"); }
            });
        }
        generator.run();
        assertTrue(Files.readString(root.resolve("gen/assets/test/lang/zh_CN.json")).contains("名称 %1$s"));
        try (var paths = Files.list(root.resolve("gen/assets/test/lang"))) {
            assertEquals(List.of("en_US.json", "zh_CN.json"), paths.map(path -> path.getFileName().toString()).sorted().toList());
        }
        var output = new PackOutput(root.resolve("gen")).withModId("test");
        var duplicate = new LanguageProvider(output, "fr_fr") {
            protected void addTranslations() { add("dup", "1"); add("dup", "2"); }
        };
        assertThrows(IllegalStateException.class, () -> duplicate.run(CachedOutput.NO_CACHE));
        new LanguageProvider(output, "fr_fr") {
            protected void addTranslations() {}
        }.run(CachedOutput.NO_CACHE).join();
        assertFalse(Files.exists(root.resolve("gen/assets/test/lang/fr_fr.json")));
        assertThrows(IllegalArgumentException.class, () -> new LanguageProvider(output, "../escape") {
            protected void addTranslations() {}
        });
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

    @Test void scopedComponentUsesLookup() {
        ResourceKey<Registry<String>> registry = ResourceKey.createRegistryKey(a);
        var lookup = new RegistrySetBuilder().add(registry, ctx -> ctx.register(ResourceKey.create(registry, b), "v")).build(HolderLookup.Provider.EMPTY);
        var codec = net.minecraft.core.registries.codec.RegistryFixedCodec.create(registry);
        var holder = lookup.lookupOrThrow(registry).getOrThrow(ResourceKey.create(registry, b));
        var data = new ComponentData(lookup).set(a, codec, holder);
        var ops = lookup.jsonOps();
        assertSame(holder, codec.parse(ops, data.entries().get(a.toString())).getOrThrow());
    }
}
