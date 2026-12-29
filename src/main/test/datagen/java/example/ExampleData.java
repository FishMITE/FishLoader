package example;

import net.minecraft.core.registries.codec.RegistryFixedCodec;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;
import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import net.minecraft.data.advancements.AdvancementProvider;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Criterion;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Display;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Frame;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition.Sound;
import net.minecraft.data.loot.*;
import net.minecraft.client.data.models.*;
import net.minecraft.client.data.models.BlockModelGenerators.Variant;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.recipes.*;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.common.data.ItemTagsProvider;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.moddedmite.fishloader.builtin.highway.game.datagen.DataEntrypoint;

public final class ExampleData implements DataEntrypoint {
    private record Alias(Holder<String> target) {}
    private static final ResourceKey<Registry<String>> VALUES = ResourceKey.createRegistryKey(Identifier.parse("example:values"));
    private static final ResourceKey<Registry<Alias>> LINKS = ResourceKey.createRegistryKey(Identifier.parse("example:links"));
    private static final ResourceKey<String> VALUE = ResourceKey.create(VALUES,Identifier.parse("example:base"));
    private static final ResourceKey<Alias> LINK = ResourceKey.create(LINKS,Identifier.parse("example:alias"));

    public String modId() { return "example"; }
    @Override public void registerConditions(Registry<MapCodec<? extends ICondition>> registry) {
        Registry.register(registry, SpellRegistered.ID, SpellRegistered.CODEC);
    }

    public void bootstrap(RegistrySetBuilder builder) {
        WorldgenData.bootstrap(builder);
        MarketData.bootstrap(builder);
        builder.add(LINKS,ctx -> ctx.register(LINK,new Alias(ctx.lookup(VALUES).getOrThrow(VALUE))))
                .add(VALUES,ctx -> ctx.register(VALUE,"base"));
    }
    public void gatherData(GatherDataEvent.Server event) {
        WorldgenData.gather(event);
        event.createProvider(output -> new net.neoforged.neoforge.common.data.DataMapProvider(output, event.getLookupProvider()) {
            protected void gather(HolderLookup.Provider lookup) {
                var type = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                        Identifier.parse("example:weight"), VALUES, com.mojang.serialization.Codec.INT).build();
                builder(PackCheck.RAIN).add(Identifier.parse("example:plain"), 8, false);
                builder(type).conditions(always()).add(VALUE, 7, false).add(Identifier.parse("event_peer:extra"),
                        3, true, modLoaded("event_peer"));
            }
        });
        var peer = Identifier.parse("example:peer");
        var token = Identifier.parse("event_peer:token");
        var installed = modLoaded("event_peer");
        var spell = new SpellRegistered(Identifier.parse("event_peer:ice"));
        var loot = Identifier.parse("example:copper");
        var copperDrop = Entry.item(Identifier.parse("mite:copper_nugget"), 1, 2);
        event.createProvider(out -> new LootTableProvider(out,
                tables -> {
                    tables.accept(loot, new LootDefinition(List.of(new Pool(1, List.of(copperDrop), List.of()))));
                    tables.accept(Identifier.parse("example:chests/sample"),
                            new LootDefinition(List.of(new Pool(2, List.of(Entry.table(loot, 1)), List.of()))));
                },
                new BlockLootSubProvider() {
                    protected void generate() {
                        add(ExampleContent.ORE, new LootDefinition(List.of(
                                new Pool(1, List.of(Entry.table(loot, 1)), List.of(Condition.metadata(0),
                                        Condition.tool(Identifier.parse("stick")), Condition.exploded(false))))));
                    }
                },
                new EntityLootSubProvider() {
                    protected void generate() {
                        add(peer, new LootDefinition(List.of(new Pool(1, List.of(Entry.item(token, 1, 1)), List.of()))),
                                itemRegistered(token));
                        add(Identifier.parse("example:zombie"), new LootDefinition(List.of(
                                new Pool(1, List.of(copperDrop, Entry.empty(1)), List.of(Condition.playerKill())))));
                    }
                }));
        event.createProvider(out -> new ItemTagsProvider<Object>(out, event.getLookupProvider()) {
            protected void addTags(HolderLookup.Provider lookup) {
                tag(peer).withConditions(installed, spell).add(token);
                tag(ExampleContent.COPPER).addTag(net.minecraft.tags.TagKey.create(
                        ResourceKey.createRegistryKey(Identifier.parse("item")), Identifier.parse("mite:ingots/copper")));
            }
        });
        event.createProvider(out -> new RecipeProvider(out) {
            protected void buildRecipes(RecipeOutput recipes) {
                recipes.accept(Identifier.parse("workshop:cut_copper"), Identifier.parse("workshop:cut"),
                        com.mojang.serialization.Codec.mapPair(Identifier.CODEC.fieldOf("offer"),
                                com.mojang.serialization.Codec.mapPair(
                                        Identifier.CODEC.fieldOf("neoforge:ingredient_type"),
                                        com.mojang.serialization.Codec.INT.fieldOf("minimum")).codec().fieldOf("ingredient")),
                        com.mojang.datafixers.util.Pair.of(Identifier.parse("example:copper"),
                                com.mojang.datafixers.util.Pair.of(Identifier.parse("workshop:batch"), 2)));
                var copper = TagKey.create(ResourceKey.createRegistryKey(Identifier.parse("item")), ExampleContent.COPPER);
                var result = Identifier.parse("mite:copper_nugget");
                var tokens = TagKey.create(ResourceKey.createRegistryKey(Identifier.parse("item")), peer);
                try (var scope = recipes.withContext(builder -> builder.forMod("example").withConditions(installed))) {
                    SimpleCookingRecipeBuilder.smelting(tokens, result)
                            .save(scope.withConditions(not(tagEmpty(tokens))), "peer");
                }
                SimpleCookingRecipeBuilder.smelting(copper, result).heatLevel(2).count(2)
                        .save(recipes, Identifier.parse("example:smelt_copper"));
                ShapedRecipeBuilder.shaped(result, 2).pattern("CS").define('C', copper)
                        .define('S', Identifier.parse("stick")).save(recipes, Identifier.parse("example:shaped"));
                ShapelessRecipeBuilder.shapeless(result, 3).requires(copper).requires(Identifier.parse("mite:copper_ingot"))
                        .save(recipes, Identifier.parse("example:shapeless"));
            }
        });
        event.createProvider(out -> new AdvancementProvider(out, event.getGenerator().getExistingFileHelper(), entries -> {
            var root = Identifier.parse("example:copper");
            var shaped = Identifier.parse("example:shaped");
            ConditionalOutput.withConditions(entries, installed, spell).accept(peer,
                    new AdvancementDefinition(Optional.of(root),
                            new Display("Peer token", "Find a token", Optional.empty(), Optional.empty(),
                                    Frame.TASK, true, true, true),
                            Map.of("token", Criterion.inventory(token)), List.of(List.of("token")), List.of(peer)));
            entries.accept(root, new AdvancementDefinition(Optional.empty(),
                    new Display("Copper", "Obtain a copper ingot", Optional.of(Identifier.parse("minecraft:iron_ingot")),
                            Optional.of(Identifier.parse("example:block/copper_ore")), Frame.GOAL, true, false, false),
                    Map.of("custom", Criterion.inventory(ExampleContent.INGOT),
                            "native", Criterion.inventory(Identifier.parse("mite:copper_ingot"))),
                    List.of(List.of("custom", "native")), List.of(shaped)));
            entries.accept(Identifier.parse("example:craft"), new AdvancementDefinition(Optional.of(root),
                    new Display("Copper work", "Craft both copper recipes", Optional.of(Identifier.parse("minecraft:diamond")),
                            Optional.empty(), Frame.CHALLENGE, false, true, true),
                    Map.of("first", Criterion.crafted(shaped), "second", Criterion.crafted(Identifier.parse("example:shapeless"))),
                    List.of(List.of("first"), List.of("second")), List.of()));
        }));
        var lookup = event.getLookupProvider().join();
        var target = lookup.lookupOrThrow(LINKS).getOrThrow(LINK).value().target();
        var json = new JsonObject();
        json.add("target",RegistryFixedCodec.create(VALUES).encodeStart(lookup.jsonOps(),target).getOrThrow());
        event.createProvider(out -> new FileProvider(out.createPathProvider(PackOutput.Target.DATA_PACK,"links")
                .json(LINK.identifier()),json));
    }
    public void gatherData(GatherDataEvent.Client event) {
        event.createProvider(out -> new SoundDefinitionsProvider(out, modId(), event.getGenerator().getExistingFileHelper()) {
            protected void registerSounds() {
                var id = Identifier.parse("example:copper");
                add("copper", new SoundDefinition(Optional.of("subtitles.example.copper"),
                        List.of(new Sound(id, "file", 2, 0.8f, 1f), new Sound(id, "file", 1, 0.8f, 1.1f))));
                add("tap", new SoundDefinition(Optional.empty(), List.of(new Sound(id, "event", 1, 0.5f, 1f))));
            }
        });
        event.createProvider(out -> new ModelProvider(out, modId()) {
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                var ore = ExampleContent.ORE;
                var model = ore.withPrefix("block/");
                var active = model.withSuffix("_active");
                blocks.cube(model, model);
                blocks.cube(active, active);
                blocks.variants(ore, java.util.Map.of("lit=false", new Variant(model, 0),
                        "lit=true", new Variant(active, 0)), model);
                items.generateFlatItem(ExampleContent.INGOT);
            }
        });
        for (String locale : new String[]{"en_us", "zh_cn"}) {
            event.createProvider(out -> new LanguageProvider(out, modId(), locale) {
                protected void addTranslations() {
                    add("subtitles.example.copper", locale.equals("en_us") ? "Copper clinks" : "铜锭碰撞");
                    add("example.base", locale.equals("en_us") ? "Base" : "基础");
                }
                // Preserve ownership of the original example output on upgrade.
                public String getName() { return locale.equals("en_us") ? "example" : super.getName(); }
            });
        }
    }
    private record FileProvider(Path path, JsonObject json) implements DataProvider {
        public String getName() { return "example"; }
        public CompletableFuture<?> run(CachedOutput output) { return DataProvider.saveStable(output,json,path); }
    }
}
