package example;

import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.IntersectionIngredient;
import net.neoforged.neoforge.common.data.JsonCodecProvider;
import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import net.minecraft.data.advancements.AdvancementSubProvider;
import net.minecraft.client.renderer.texture.atlas.sources.SingleFile;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.client.data.SpriteSourceProvider;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import net.minecraft.advancements.*;
import net.minecraft.advancements.triggers.*;
import net.minecraft.network.chat.Component;
import net.minecraft.core.HolderSet;
import net.neoforged.neoforge.common.data.SoundDefinition;
import net.minecraft.data.loot.*;
import java.util.stream.Stream;
import net.minecraft.client.data.models.*;
import net.minecraft.client.data.models.blockstates.PropertyValueList;
import net.minecraft.client.data.models.BlockModelGenerators.Variant;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.BlockMetadataCondition;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemKilledByPlayerCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.core.*;
import net.minecraft.data.recipes.*;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.common.data.ItemTagsProvider;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;
import org.moddedmite.fishloader.builtin.highway.game.datagen.DataEntrypoint;

public final class ExampleData implements DataEntrypoint {
    private record Alias(Holder<String> target) {}
    private static final ResourceKey<Registry<String>> VALUES = ResourceKey.createRegistryKey(Identifier.parse("example:values"));
    private static final ResourceKey<Registry<Alias>> LINKS = ResourceKey.createRegistryKey(Identifier.parse("example:links"));
    private static final ResourceKey<String> VALUE = ResourceKey.create(VALUES, Identifier.parse("example:base"));
    private static final ResourceKey<Alias> LINK = ResourceKey.create(LINKS, Identifier.parse("example:alias"));
    private static final Codec<Alias> ALIAS_CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryFixedCodec.create(VALUES).fieldOf("target").forGetter(Alias::target)).apply(i, Alias::new));

    @Override public String modContainerId() { return "highway_example"; }
    public String modId() { return "example"; }

    @Override public void registerDataListeners(net.neoforged.bus.api.IEventBus bus) {
        DataEntrypoint.super.registerDataListeners(bus);
        SymmetricPair.register(bus);
        WorkshopRecipes.register(bus);
        bus.addListener(net.neoforged.neoforge.registries.NewDatapackRegistryEvent.class, event -> {
            event.<Integer>reloadableRegistry(b -> b.key(WorkshopRecipes.PRICES).codec(Codec.INT));
            event.<Holder<Integer>>reloadableRegistry(b -> b.key(WorkshopRecipes.OFFERS).codec(RegistryFixedCodec.create(WorkshopRecipes.PRICES)));
            event.worldRegistry(VALUES, Codec.STRING);
            event.worldRegistry(LINKS, ALIAS_CODEC);
            event.worldRegistry(MarketData.MATERIAL, MarketData.MATERIAL_CODEC);
            event.worldRegistry(MarketData.OFFER, MarketData.OFFER_CODEC);
        });
    }

    @Override public void gatherRegistryEntries(GatherDataRegistryEntriesEvent event) {
        var copper = Identifier.parse("example:copper");
        var price = ResourceKey.create(WorkshopRecipes.PRICES, copper);
        var offer = ResourceKey.create(WorkshopRecipes.OFFERS, copper);
        event.add(WorkshopRecipes.PRICES, ctx -> ctx.register(price, 1));
        event.add(WorkshopRecipes.OFFERS, ctx -> ctx.register(offer, ctx.lookup(WorkshopRecipes.PRICES).getOrThrow(price)));
        event.gatherFor("example", "workshop").recipe(ExampleRecipes::new);
        gatherLootTables(event);
        event.advancement(ExampleAdvancements::new);
        WorldgenData.gatherRegistryEntries(event);
        MarketData.gatherRegistryEntries(event);
        event.add(VALUES, ctx -> ctx.register(VALUE, "base"));
        event.add(LINKS, ctx -> ctx.register(LINK, new Alias(ctx.lookup(VALUES).getOrThrow(VALUE))));
    }

    private static final class ExampleAdvancements extends AdvancementSubProvider {
        ExampleAdvancements(net.minecraft.data.worldgen.BootstrapContext<Advancement> output) {
            super(output);
        }

        @Override public void generate() {
            var peer = Identifier.parse("example:peer");
            var token = Identifier.parse("event_peer:token");
            var root = Identifier.parse("example:copper");
            var shaped = Identifier.parse("example:shaped");
            var items = output.lookup(Registries.ITEM);
            var recipes = output.lookup(Registries.RECIPE);
            var copper = Advancement.Builder.advancement()
                    .rootDisplay(new net.minecraft.world.item.ItemStackTemplate(items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("minecraft:iron_ingot")))),
                            Component.literal("Copper"), Component.literal("Obtain a copper ingot"), Identifier.parse("example:block/copper_ore"),
                            AdvancementType.GOAL, true, false, false)
                    .addCriterion("custom", InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item().of(
                            HolderSet.direct(items.getOrThrow(ResourceKey.create(Registries.ITEM, ExampleContent.INGOT))))))
                    .addCriterion("native", InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item().of(
                            HolderSet.direct(items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("mite:copper_ingot")))))))
                    .requirements(AdvancementRequirements.Strategy.OR).save(output, root);
            Advancement.Builder.advancement().parent(copper)
                    .display(new net.minecraft.world.item.ItemStackTemplate(items.getOrThrow(ResourceKey.create(Registries.ITEM, token))),
                            Component.literal("Peer token"), Component.literal("Find a token"), AdvancementType.TASK, true, true, true)
                    .addCriterion("token", InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item().of(
                            HolderSet.direct(items.getOrThrow(ResourceKey.create(Registries.ITEM, token))))))
                    .save(output, peer, modLoaded("event_peer"), new SpellRegistered(Identifier.parse("event_peer:ice")));
            Advancement.Builder.advancement().parent(copper)
                    .display(new net.minecraft.world.item.ItemStackTemplate(items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("minecraft:diamond")))),
                            Component.literal("Copper work"), Component.literal("Craft both copper recipes"), AdvancementType.CHALLENGE, false, true, true)
                    .addCriterion("first", RecipeCraftedTrigger.TriggerInstance.craftedItem(
                            HolderSet.direct(recipes.getOrThrow(ResourceKey.create(Registries.RECIPE, shaped)))))
                    .addCriterion("second", RecipeCraftedTrigger.TriggerInstance.craftedItem(
                            HolderSet.direct(recipes.getOrThrow(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:shapeless"))))))
                    .save(output, Identifier.parse("example:craft"));
        }
    }

    private static void gatherLootTables(GatherDataRegistryEntriesEvent event) {
        var peer = Identifier.parse("example:peer");
        var token = Identifier.parse("event_peer:token");
        var lootKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:copper"));
        var bonusKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:copper_bonus"));
        var chestKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:chests/sample"));
        var nugget = Identifier.parse("mite:copper_nugget");
        event.add(Registries.LOOT_TABLE, new LootTableProvider(
                java.util.Set.of(lootKey, chestKey),
                List.of(
                        new LootTableProvider.SubProviderEntry(tables -> () -> {
                            tables.accept(lootKey, LootTable.lootTable().withPool(LootPool.lootPool()
                                    .setRolls(ConstantValue.exactly(1.0F))
                                    .add(LootItem.lootTableItem(nugget).apply(SetItemCountFunction.setCount(ConstantValue.exactly(2.0F))))));
                            tables.accept(bonusKey, LootTable.lootTable().withPool(LootPool.lootPool()
                                    .setRolls(ConstantValue.exactly(1.0F))
                                    .add(LootItem.lootTableItem(nugget).apply(SetItemCountFunction.setCount(ConstantValue.exactly(3.0F))))));
                            tables.accept(chestKey, LootTable.lootTable().withPool(LootPool.lootPool()
                                    .setRolls(ConstantValue.exactly(2.0F))
                                    .add(NestedLootTable.lootTableReference(lootKey))));
                        }, LootContextParamSets.CHEST),
                        new LootTableProvider.SubProviderEntry(provider -> new BlockLootSubProvider(provider) {
                            protected void generate() {
                                add(ExampleContent.ORE, LootTable.lootTable().withPool(LootPool.lootPool()
                                        .setRolls(ConstantValue.exactly(1.0F))
                                        .add(NestedLootTable.lootTableReference(lootKey))
                                        .when(BlockMetadataCondition.hasMetadata(0))
                                        .when(MatchTool.toolMatches(ItemPredicate.Builder.item().of(net.minecraft.core.HolderSet.direct(
                                                provider.lookup(Registries.ITEM).getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("stick")))))))
                                        .when(ExplosionCondition.survivesExplosion())));
                            }
                        }, LootContextParamSets.BLOCK),
                        new LootTableProvider.SubProviderEntry(provider -> new EntityLootSubProvider(provider) {
                            public void generate() {
                                add(peer, LootTable.lootTable().withPool(LootPool.lootPool()
                                        .setRolls(ConstantValue.exactly(1.0F))
                                        .add(LootItem.lootTableItem(token))).withCondition(itemRegistered(token)));
                                add(Identifier.parse("example:zombie"), LootTable.lootTable().withPool(LootPool.lootPool()
                                        .setRolls(ConstantValue.exactly(1.0F))
                                        .add(LootItem.lootTableItem(nugget).apply(SetItemCountFunction.setCount(ConstantValue.exactly(2.0F))))
                                        .add(EmptyLootItem.emptyItem())
                                        .when(LootItemKilledByPlayerCondition.killedByPlayer())));
                            }
                        }, LootContextParamSets.ENTITY)
                )));
    }

    private static final class ExampleRecipes extends RecipeProvider {
        ExampleRecipes(net.minecraft.data.worldgen.BootstrapContext<Recipe<?>> context) {
            super(context, "example");
        }

        @Override protected void buildRecipes() {
            var copper = TagKey.create(Registries.ITEM, ExampleContent.COPPER);
            var tokens = TagKey.create(Registries.ITEM, Identifier.parse("example:peer"));
            var result = new ItemStackTemplate(items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("mite:copper_nugget"))));
            var stick = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("stick")));
            var ingot = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("mite:copper_ingot")));
            shaped(RecipeCategory.MISC, result.withCount(2)).define('C', copper).define('S', Ingredient.of(stick))
                    .pattern("CS").save(output, "shaped");
            shapeless(RecipeCategory.MISC, result.withCount(3)).requires(copper).requires(Ingredient.of(ingot))
                    .save(output, "shapeless");
            output.accept(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:smelt_copper")),
                    new SmeltingRecipe(Ingredient.of(items.getOrThrow(copper)), result.withCount(2), 2));
            try (var scope = output.withContext(builder -> builder.withConditions(modLoaded("event_peer")))) {
                output.withConditions(not(tagEmpty(tokens))).accept(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:peer")),
                        new SmeltingRecipe(Ingredient.of(items.getOrThrow(tokens)), result, 1));
            }
            var offer = output.lookup(WorkshopRecipes.OFFERS).getOrThrow(ResourceKey.create(WorkshopRecipes.OFFERS, Identifier.parse("example:copper")));
            var batch = new WorkshopRecipes.Batch(2).toVanilla();
            var iron = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("minecraft:iron_ingot")));
            SpecialRecipeBuilder.special(() -> new WorkshopRecipes.Cut(offer, batch, false))
                    .save(output, "workshop:cut_copper");
            SpecialRecipeBuilder.special(() -> new WorkshopRecipes.Cut(offer, IntersectionIngredient.of(batch,
                    CompoundIngredient.of(Ingredient.of(ingot), Ingredient.of(iron))), true))
                    .save(output, ResourceKey.create(Registries.RECIPE, Identifier.parse("workshop:trim_copper")));
        }
    }

    private static void verifyGeneration(GatherDataEvent event) {
        if (!Boolean.getBoolean("probe.datagen")) return;
        if (!event.getModContainer().getModId().equals("highway_example"))
            throw new AssertionError("Wrong generator owner");
        var lookup = event.registries().join();
        for (String registry : List.of("item", "block")) {
            var table = ResourceKey.<Object>createRegistryKey(Identifier.parse(registry));
            var key = ResourceKey.create(table, Identifier.parse("example:copper_ore"));
            if (lookup.getOrThrow(key).value() != HolderLookup.Provider.builtins().getOrThrow(key).value())
                throw new AssertionError("Generator did not receive the registered " + key);
        }
        var recipe = Identifier.parse("example:recipe/peer.json");
        var data = event.getResourceManager(PackType.SERVER_DATA);
        var assets = event.getResourceManager(PackType.CLIENT_RESOURCES);
        if (!data.listPacks().findFirst().orElseThrow().packId().equals("vanilla")
                || !assets.listPacks().findFirst().orElseThrow().packId().equals("vanilla")
                || !data.getResource(recipe).orElseThrow().sourcePackId().equals("mod/event_peer")
                || assets.getResource(recipe).isPresent()
                || assets.getResource(Identifier.parse("example:textures/item/copper_ingot.png")).isEmpty()
                || data.listPacks().anyMatch(pack -> pack.packId().equals("mod/highway_example")))
            throw new AssertionError("Wrong resource sources in gather event");
        if (!Boolean.getBoolean("probe.datagen.stacks")) return;
        var key = Identifier.parse("probe:tags/item/layers.json");
        var hidden = Identifier.parse("probe:tags/item/hidden.json");
        var listed = data.listResourceStacks("tags", id -> id.getNamespace().equals("probe"));
        if (data.getResource(hidden).isPresent() || !data.getResourceStack(hidden).isEmpty()
                || listed.containsKey(hidden) || data.listResources("tags", hidden::equals).containsKey(hidden))
            throw new AssertionError("Filter-only existing pack leaked " + hidden);
        try {
            for (var stack : List.of(data.getResourceStack(key), listed.getOrDefault(key, List.of()))) {
                if (stack.size() != 2 || !stack.getFirst().sourcePackId().equals("existing")
                        || !stack.getLast().sourcePackId().equals("mod/event_peer")
                        || !stack.getFirst().readAllAsString().contains("minecraft:stick")
                        || !stack.getLast().readAllAsString().contains("minecraft:diamond"))
                    throw new AssertionError("Wrong tag stack for " + key + " in " + stack);
            }
            if (!data.getResourceOrThrow(key).readAllAsString().contains("minecraft:diamond")
                    || !data.listResources("tags", key::equals).get(key).readAllAsString().contains("minecraft:diamond"))
                throw new AssertionError("NeoForge overlay did not win for " + key);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    public void gatherData(GatherDataEvent.Server event) {
        verifyGeneration(event);
        WorldgenData.gather(event);
        event.addProvider((output, lookup) -> new net.neoforged.neoforge.common.data.DataMapProvider(output, lookup) {
            protected void gather(HolderLookup.Provider provider) {
                var type = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                        Identifier.parse("example:weight"), VALUES, Codec.INT).build();
                builder(PackCheck.RAIN).add(Identifier.parse("example:plain"), 8, false);
                var extra = ResourceKey.create(VALUES, Identifier.parse("event_peer:extra"));
                builder(type).conditions(always()).add(VALUE, 7, false)
                        .add(extra, 3, true, modLoaded("event_peer"), registered(extra));
            }
        });
        var peer = Identifier.parse("example:peer");
        var token = Identifier.parse("event_peer:token");
        event.addProvider((out, lookup) -> new ItemTagsProvider(out, lookup) {
            protected void addTags(HolderLookup.Provider provider) {
                tag(TagKey.create(registryKey, peer)).addOptional(ResourceKey.create(registryKey, token));
                tag(TagKey.create(registryKey, ExampleContent.COPPER)).addTag(TagKey.create(
                        ResourceKey.createRegistryKey(Identifier.parse("item")), Identifier.parse("c:ingots/copper")));
            }
        });
        event.addProvider((out, lookup) -> new net.neoforged.neoforge.common.data.RecipePrioritiesProvider(out, lookup) {
            @Override
            protected void start() {
                add("trim_copper", 5);
                add("batch", 10);
            }
        });
        event.addProvider((out, lookup) -> new JsonCodecProvider<>(out, PackOutput.Target.DATA_PACK, "links", ALIAS_CODEC, lookup) {
            @Override
            protected void gather() {
                unconditional(LINK.identifier(), registries.lookupOrThrow(LINKS).getOrThrow(LINK).value());
            }
        });
    }

    private static void verifyModelCoverage(PackOutput output) {
        CachedOutput noWrites = (path, input, hash) -> { throw new AssertionError("Premature write " + path); };
        for (boolean checkBlocks : List.of(true, false)) {
            var incomplete = new ModelProvider(output) {
                @Override protected Stream<? extends Holder<net.minecraft.Block>> getKnownBlocks() {
                    return checkBlocks ? super.getKnownBlocks() : Stream.empty();
                }

                @Override protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {}
            };
            try {
                incomplete.run(noWrites).join();
                throw new AssertionError("Missing models accepted");
            } catch (IllegalStateException expected) {
                var missing = checkBlocks ? ExampleContent.ORE : ExampleContent.INGOT;
                if (!expected.getMessage().contains(missing.toString())) throw expected;
            }
        }
        var form = Identifier.parse("example:separate_form");
        var provider = new ModelProvider(output) {
            @Override protected Stream<? extends Holder<net.minecraft.Block>> getKnownBlocks() { return Stream.empty(); }
            @Override protected Stream<? extends Holder<net.minecraft.Item>> getKnownItems() {
                return Stream.of(BuiltInRegistries.ITEM.get(form).orElseThrow());
            }

            @Override protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {}
        };
        var files = new java.util.concurrent.ConcurrentHashMap<java.nio.file.Path, String>();
        provider.run((path, input, hash) -> files.put(path, new String(input, java.nio.charset.StandardCharsets.UTF_8))).join();
        var file = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "items").json(form);
        if (files.size() != 1 || !files.getOrDefault(file, "").contains("example:block/separate_source"))
            throw new AssertionError("Wrong ItemBlock model " + files);
    }

    public void gatherData(GatherDataEvent.Client event) {
        verifyGeneration(event);
        if (Boolean.getBoolean("probe.datagen"))
            verifyModelCoverage(new PackOutput(event.getGenerator().getOutputFolder()).withModId("example"));
        event.addProvider(out -> new net.neoforged.neoforge.client.data.ParticleDescriptionProvider(out) {
            protected void addDescriptions() {
                var id = Identifier.parse("example:copper_spark");
                spriteSet(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getValueOrThrow(id),
                        id, Identifier.parse("example:spark_alias"));
            }
        });
        event.addProvider((out, lookup) -> new SpriteSourceProvider(out, lookup) {
            protected void gather() {
                var spark = Identifier.parse("example:particle/copper_spark");
                atlas(AtlasIds.PARTICLES).addSource(new SingleFile(spark, Optional.of(Identifier.parse("example:disabled"))), never());
                atlas(AtlasIds.PARTICLES).addSource(new SingleFile(spark, Optional.of(Identifier.parse("example:spark_alias"))), always());
            }
        });
        event.addProvider(out -> new SoundDefinitionsProvider(out) {
            public void registerSounds() {
                var id = Identifier.parse("example:copper");
                add(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(id).orElseThrow(), definition()
                        .subtitle("subtitles.example.copper")
                        .with(sound(id).weight(2).volume(0.8f).pitch(1f),
                                sound(id).weight(1).volume(0.8f).pitch(1.1f)));
                add("tap", definition()
                        .with(sound(id, SoundDefinition.SoundType.EVENT).weight(1).volume(0.5f).pitch(1f)));
            }
        });
        event.addProvider(out -> new ModelProvider(out) {
            @Override
            protected Stream<? extends Holder<net.minecraft.Block>> getKnownBlocks() {
                return Stream.of(BuiltInRegistries.BLOCK.get(ExampleContent.ORE).orElseThrow());
            }

            @Override
            protected Stream<? extends Holder<net.minecraft.Item>> getKnownItems() {
                return Stream.of(BuiltInRegistries.ITEM.get(ExampleContent.ORE).orElseThrow(),
                        BuiltInRegistries.ITEM.get(ExampleContent.INGOT).orElseThrow());
            }

            @Override
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                var ore = ExampleContent.ORE;
                var block = BuiltInRegistries.BLOCK.getValueOrThrow(ore);
                var model = ModelTemplates.CUBE_ALL.create(block, TextureMapping.cube(block), blocks.modelOutput);
                var active = ModelTemplates.CUBE_ALL.createWithSuffix(block, "_active",
                        TextureMapping.cube(TextureMapping.getBlockTexture(block, "_active")), blocks.modelOutput);
                var lit = (BooleanProperty) StateDefinition.forBlock(block).getProperty("lit");
                blocks.variants(ore, Map.of(PropertyValueList.of(lit.value(false)).getKey(), new Variant(model, 0),
                        PropertyValueList.of(lit.value(true)).getKey(), new Variant(active, 0)));
                items.generateFlatItem(BuiltInRegistries.ITEM.getValueOrThrow(ExampleContent.INGOT), ModelTemplates.FLAT_ITEM);
            }
        });
        for (String locale : new String[]{"en_us", "zh_cn"}) {
            event.addProvider(out -> new LanguageProvider(out, locale) {
                protected void addTranslations() {
                    boolean english = locale.equals("en_us");
                    add(BuiltInRegistries.BLOCK.getValueOrThrow(ExampleContent.ORE), english ? "Copper Ore" : "铜矿石");
                    addItem(() -> BuiltInRegistries.ITEM.getValueOrThrow(ExampleContent.INGOT), english ? "Copper Ingot" : "铜锭");
                    addEntityType(() -> BuiltInRegistries.ENTITY_TYPE.getValueOrThrow(Identifier.parse("example:shared_type")),
                            english ? "Copper Shot" : "铜弹");
                    add("subtitles.example.copper", english ? "Copper clinks" : "铜锭碰撞");
                    add("example.base", english ? "Base" : "基础");
                }
            });
        }
    }
}
