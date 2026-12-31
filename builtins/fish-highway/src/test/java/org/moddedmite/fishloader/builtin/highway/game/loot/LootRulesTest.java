package org.moddedmite.fishloader.builtin.highway.game.loot;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.data.loot.LootTableProvider;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableRegistries;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.*;
import net.minecraft.world.level.storage.loot.providers.number.*;
import net.neoforged.neoforge.common.loot.*;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LootRulesTest {
    private static net.minecraft.resources.RegistryOps<com.google.gson.JsonElement> predicateOps() {
        var items = new MappedRegistry<>(Registries.ITEM);
        items.bindTags(Map.of(net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("pickaxes")), List.of()));
        items.freeze();
        var blocks = new MappedRegistry<>(Registries.BLOCK);
        blocks.bindTags(Map.of(net.minecraft.tags.TagKey.create(Registries.BLOCK, Identifier.parse("logs")), List.of()));
        blocks.freeze();
        var entities = new MappedRegistry<>(Registries.ENTITY_TYPE);
        entities.createRegistrationLookup().getOrThrow(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse("zombie")));
        var biomes = new MappedRegistry<>(Registries.BIOME);
        biomes.createRegistrationLookup().getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse("plains")));
        return HolderLookup.Provider.create(items, blocks, entities, biomes).jsonOps();
    }

    @Test void full264TableRoundTripWithDefaultsAllowed() {
        var predicateOps = predicateOps();
        LootRegistries.bootstrap();
        NeoForgeLootModifiers.bootstrap();

        String json = """
                {
                  "type": "minecraft:block",
                  "random_sequence": "test:blocks/ore",
                  "pools": [
                    {
                      "name": "main",
                      "rolls": { "type": "minecraft:uniform", "min": 1, "max": 3 },
                      "bonus_rolls": 0.5,
                      "conditions": [],
                      "entries": [
                        {
                          "type": "minecraft:alternatives",
                          "children": [
                            {
                              "type": "minecraft:item",
                              "name": "minecraft:diamond_ore",
                              "weight": 1,
                              "conditions": [
                                {
                                  "condition": "minecraft:match_tool",
                                  "predicate": {
                                    "items": "#minecraft:pickaxes",
                                    "count": { "min": 1 },
                                    "predicates": {
                                      "minecraft:enchantments": [
                                        { "enchantments": "minecraft:silk_touch", "levels": { "min": 1 } }
                                      ]
                                    }
                                  }
                                }
                              ]
                            },
                            {
                              "type": "minecraft:item",
                              "name": "minecraft:diamond",
                              "functions": [
                                {
                                  "function": "minecraft:apply_bonus",
                                  "enchantment": "minecraft:fortune",
                                  "formula": "minecraft:ore_drops"
                                },
                                {
                                  "function": "minecraft:set_count",
                                  "count": { "type": "minecraft:binomial", "n": 2, "p": 0.5 },
                                  "add": true
                                },
                                {
                                  "function": "minecraft:limit_count",
                                  "limit": { "min": 1, "max": 8 }
                                },
                                {
                                  "function": "minecraft:set_components",
                                  "components": {
                                    "minecraft:custom_name": "Shiny"
                                  }
                                },
                                { "function": "minecraft:explosion_decay" }
                              ]
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """;
        var parsed = LootTable.DIRECT_CODEC.parse(predicateOps, JsonParser.parseString(json)).getOrThrow();
        assertEquals(LootContextParamSets.BLOCK, parsed.getParamSet());
        assertEquals(Optional.of(Identifier.parse("test:blocks/ore")), parsed.getRandomSequence());
        assertEquals(1, parsed.getPools().size());
        assertEquals("main", parsed.getPool("main").getName());

        var encoded = LootTable.DIRECT_CODEC.encodeStart(predicateOps, parsed).getOrThrow();
        var reparsed = LootTable.DIRECT_CODEC.parse(predicateOps, encoded).getOrThrow();
        assertEquals(1, reparsed.getPools().size());
        assertEquals(parsed.getParamSet(), reparsed.getParamSet());
    }

    @Test void predicatesRoundTripAll264Fields() {
        var predicateOps = predicateOps();
        var locJson = JsonParser.parseString("""
                {
                  "position": { "x": { "min": 0.0, "max": 100.0 }, "y": 64.0 },
                  "biomes": "minecraft:plains",
                  "dimension": "minecraft:overworld",
                  "smokey": true,
                  "can_see_sky": true,
                  "light": { "light": { "min": 8, "max": 15 } },
                  "block": { "blocks": "#minecraft:logs", "state": { "axis": "y" } }
                }
                """);
        var loc = LocationPredicate.CODEC.parse(predicateOps, locJson).getOrThrow();
        assertTrue(loc.smokey().orElse(false));
        assertTrue(loc.canSeeSky().orElse(false));
        var locEncoded = LocationPredicate.CODEC.encodeStart(predicateOps, loc).getOrThrow();
        assertEquals(loc, LocationPredicate.CODEC.parse(predicateOps, locEncoded).getOrThrow());

        var entityJson = JsonParser.parseString("""
                {
                  "type": "minecraft:zombie",
                  "flags": { "is_on_fire": true, "is_baby": false, "is_in_water": false },
                  "distance": { "horizontal": { "max": 16.0 } },
                  "movement": { "fall_distance": { "min": 2.0 } },
                  "team": "red",
                  "periodic_tick": 20
                }
                """);
        var entity = EntityPredicate.CODEC.parse(predicateOps, entityJson).getOrThrow();
        assertEquals(Optional.of("red"), entity.team());
        assertEquals(Optional.of(20), entity.periodicTick());

        var dmgJson = JsonParser.parseString("""
                {
                  "tags": [{ "id": "#minecraft:is_fire", "expected": true }],
                  "is_direct": false
                }
                """);
        var types = new MappedRegistry<>(Registries.DAMAGE_TYPE);
        var key = net.minecraft.tags.DamageTypeTags.IS_FIRE;
        net.minecraft.core.Registry.register(types, "minecraft:in_fire", new net.minecraft.world.damagesource.DamageType("inFire", 0));
        var fire = types.get(Identifier.parse("minecraft:in_fire")).orElseThrow();
        types.bindTags(Map.of(key, List.of(fire)));
        types.freeze();
        var ops = net.minecraft.resources.RegistryOps.forLookup(HolderLookup.Provider.create(types));
        var dmg = DamageSourcePredicate.CODEC.parse(ops, dmgJson).getOrThrow();
        assertTrue(dmg.tags().getFirst().matches(fire));
        assertEquals(dmgJson, DamageSourcePredicate.CODEC.encodeStart(ops, dmg).getOrThrow());
        assertEquals(1, dmg.tags().size());
        assertEquals(Optional.of(false), dmg.isDirect());
    }

    @Test void inlineAndRecursiveValidation() {
        LootRegistries.bootstrap();
        var keyA = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:a"));
        var tableA = LootTable.lootTable()
                .withPool(LootPool.lootPool().add(NestedLootTable.lootTableReference(keyA)))
                .build();
        var ctx = new ValidationContext(LootContextParamSets.EMPTY, HolderLookup.Provider.EMPTY, Map.of(keyA.identifier(), tableA))
                .enterElement("{test:a}", keyA);
        tableA.validate(ctx);
        assertTrue(ctx.hasErrors());
        assertTrue(ctx.getReport().contains("recursively"));

        var inline = LootTable.lootTable().withPool(LootPool.lootPool()
                .add(NestedLootTable.inlineLootTable(LootTable.lootTable()
                        .withPool(LootPool.lootPool().add(EmptyLootItem.emptyItem())).build())))
                .build();
        var inlineJson = LootTable.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, inline).getOrThrow();
        assertDoesNotThrow(() -> LootTable.DIRECT_CODEC.parse(JsonOps.INSTANCE, inlineJson).getOrThrow());
    }

    @Test void neoForgeConditionsAndLootTableLoadEvent() {
        LootRegistries.bootstrap();
        NeoForgeLootModifiers.bootstrap();

        var tableId = Identifier.parse("test:blocks/demo");
        var mod = new AddTableLootModifier(
                java.util.Optional.of(net.minecraft.core.Holder.direct(LootTableIdCondition.builder(tableId).build())), IGlobalLootModifier.DEFAULT_PRIORITY,
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:extra")));
        var json = IGlobalLootModifier.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, mod).getOrThrow();
        var decoded = IGlobalLootModifier.DIRECT_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertInstanceOf(AddTableLootModifier.class, decoded);

        var table = LootTable.lootTable().withPool(LootPool.lootPool().name("base").add(EmptyLootItem.emptyItem())).build();
        var event = new LootTableLoadEvent(tableId, table);
        assertNotNull(event.getTable().getPool("base"));
        event.getTable().addPool(LootPool.lootPool().name("extra").add(EmptyLootItem.emptyItem()).build());
        assertNotNull(event.getTable().getPool("extra"));
        event.getTable().removePool("base");
        assertNull(event.getTable().getPool("base"));
        event.getTable().freeze();
        assertThrows(IllegalStateException.class, () -> event.getTable().addPool(LootPool.lootPool().build()));
    }

    @Test void reloadableRegistriesHolderAndReferenceCycles() {
        LootRegistries.bootstrap();

        var tableKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:chests/alpha"));
        var missingKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:chests/missing"));
        var selfPredId = Identifier.parse("test:self_pred");
        var okPredId = Identifier.parse("test:ok_pred");
        var wrapPredId = Identifier.parse("test:wrap_pred");
        var selfModId = Identifier.parse("test:self_mod");

        var tableReg = new MappedRegistry<LootTable>(Registries.LOOT_TABLE);
        var table = LootTable.lootTable().build();
        table.freeze();
        tableReg.register(tableKey, table, net.minecraft.core.RegistrationInfo.BUILT_IN);
        tableReg.freeze();

        var predReg = new MappedRegistry<LootItemCondition>(Registries.PREDICATE);
        var selfPred = new ConditionReference(selfPredId);
        var okPred = LootItemRandomChanceCondition.randomChance(1.0F).build();
        var wrapPred = new ConditionReference(okPredId);
        predReg.register(ResourceKey.create(Registries.PREDICATE, selfPredId), selfPred, net.minecraft.core.RegistrationInfo.BUILT_IN);
        predReg.register(ResourceKey.create(Registries.PREDICATE, okPredId), okPred, net.minecraft.core.RegistrationInfo.BUILT_IN);
        predReg.register(ResourceKey.create(Registries.PREDICATE, wrapPredId), wrapPred, net.minecraft.core.RegistrationInfo.BUILT_IN);
        predReg.freeze();

        var modReg = new MappedRegistry<LootItemFunction>(Registries.ITEM_MODIFIER);
        var selfMod = ReferenceFunction.reference(selfModId).build();
        modReg.register(ResourceKey.create(Registries.ITEM_MODIFIER, selfModId), selfMod, net.minecraft.core.RegistrationInfo.BUILT_IN);
        modReg.freeze();

        var holder = new ReloadableRegistries.Holder(HolderLookup.Provider.create(tableReg, predReg, modReg));
        assertSame(table, holder.getLootTable(tableKey));
        assertSame(LootTable.EMPTY, holder.getLootTable(missingKey));
        assertTrue(holder.getKeys(Registries.LOOT_TABLE).contains(tableKey.identifier()));
        assertTrue(holder.getKeys(Registries.PREDICATE).contains(selfPredId));
        assertTrue(holder.getKeys(Registries.ITEM_MODIFIER).contains(selfModId));

        var ctx = new LootContext.Builder(new LootParams.Builder(null).create(LootContextParamSets.EMPTY))
                .withOptionalRandomSeed(1L)
                .withRegistries(holder.lookup())
                .create(Optional.empty());
        assertFalse(selfPred.test(ctx));
        assertTrue(wrapPred.test(ctx));
        assertFalse(new ConditionReference(Identifier.parse("test:absent")).test(ctx));
        assertNull(selfMod.apply(null, ctx));
    }

    @Test void phase2CodecsRoundTrip() {
        LootRegistries.bootstrap();

        // ScoreboardValue (context & fixed)
        var scoreCtxJson = JsonParser.parseString("""
                { "type": "minecraft:score", "target": "this", "score": "kills", "scale": 2.0 }
                """);
        var scoreCtx = NumberProviders.CODEC.parse(JsonOps.INSTANCE, scoreCtxJson).getOrThrow();
        assertInstanceOf(ScoreboardValue.class, scoreCtx);
        var scoreCtxOut = NumberProviders.CODEC.encodeStart(JsonOps.INSTANCE, scoreCtx).getOrThrow();
        assertEquals(scoreCtx, NumberProviders.CODEC.parse(JsonOps.INSTANCE, scoreCtxOut).getOrThrow());

        var scoreFixedJson = JsonParser.parseString("""
                { "type": "minecraft:score", "target": { "type": "fixed", "name": "#global" }, "score": "pts" }
                """);
        var scoreFixed = NumberProviders.CODEC.parse(JsonOps.INSTANCE, scoreFixedJson).getOrThrow();
        assertInstanceOf(ScoreboardValue.class, scoreFixed);
        var scoreFixedOut = NumberProviders.CODEC.encodeStart(JsonOps.INSTANCE, scoreFixed).getOrThrow();
        assertEquals(scoreFixed, NumberProviders.CODEC.parse(JsonOps.INSTANCE, scoreFixedOut).getOrThrow());

        // EntityHasScoreCondition
        var entScoreJson = JsonParser.parseString("""
                { "condition": "minecraft:entity_scores", "entity": "this", "scores": { "kills": { "min": 1, "max": 5 } } }
                """);
        var entScore = LootItemCondition.DIRECT_CODEC.parse(JsonOps.INSTANCE, entScoreJson).getOrThrow();
        assertInstanceOf(EntityHasScoreCondition.class, entScore);
        assertDoesNotThrow(() -> LootItemCondition.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, entScore).getOrThrow());

        // SetLoreFunction (with offset and size)
        var loreJson = JsonParser.parseString("""
                { "function": "minecraft:set_lore", "mode": "replace_section", "offset": 1, "size": 2, "lore": ["a", "b"] }
                """);
        var lore = LootItemFunctions.ROOT_CODEC.parse(JsonOps.INSTANCE, loreJson).getOrThrow();
        assertInstanceOf(SetLoreFunction.class, lore);
        var loreOut = LootItemFunctions.ROOT_CODEC.encodeStart(JsonOps.INSTANCE, lore).getOrThrow();
        assertInstanceOf(SetLoreFunction.class, LootItemFunctions.ROOT_CODEC.parse(JsonOps.INSTANCE, loreOut).getOrThrow());

        // SetContainerContents
        var setContentsJson = JsonParser.parseString("""
                {
                  "function": "minecraft:set_contents",
                  "component": "minecraft:container",
                  "entries": [{ "type": "minecraft:item", "name": "minecraft:stick" }]
                }
                """);
        var setContents = LootItemFunctions.ROOT_CODEC.parse(JsonOps.INSTANCE, setContentsJson).getOrThrow();
        assertInstanceOf(SetContainerContents.class, setContents);
        assertDoesNotThrow(() -> LootItemFunctions.ROOT_CODEC.encodeStart(JsonOps.INSTANCE, setContents).getOrThrow());

        // ModifyContainerContents
        var modContentsJson = JsonParser.parseString("""
                {
                  "function": "minecraft:modify_contents",
                  "component": "minecraft:container",
                  "modifier": { "function": "minecraft:set_count", "count": 3 }
                }
                """);
        var modContents = LootItemFunctions.ROOT_CODEC.parse(JsonOps.INSTANCE, modContentsJson).getOrThrow();
        assertInstanceOf(ModifyContainerContents.class, modContents);
        assertDoesNotThrow(() -> LootItemFunctions.ROOT_CODEC.encodeStart(JsonOps.INSTANCE, modContents).getOrThrow());

        // SetContainerLootTable
        var setTableJson = JsonParser.parseString("""
                {
                  "function": "minecraft:set_loot_table",
                  "type": "minecraft:chest",
                  "name": "test:chests/secret",
                  "seed": 42
                }
                """);
        var setTable = LootItemFunctions.ROOT_CODEC.parse(JsonOps.INSTANCE, setTableJson).getOrThrow();
        assertInstanceOf(SetContainerLootTable.class, setTable);
        assertDoesNotThrow(() -> LootItemFunctions.ROOT_CODEC.encodeStart(JsonOps.INSTANCE, setTable).getOrThrow());
    }

    @Test void locationNullWorldAndZeroExplosionRadius() {
        LootRegistries.bootstrap();

        var posOnly = LocationPredicate.location()
                .setX(MinMaxBounds.Doubles.between(0.0, 10.0))
                .build();
        assertTrue(posOnly.matches(null, 5.0, 64.0, 0.0, HolderLookup.Provider.EMPTY));
        assertFalse(posOnly.matches(null, 20.0, 64.0, 0.0, HolderLookup.Provider.EMPTY));

        var withDim = LocationPredicate.location()
                .setDimension(Identifier.withDefaultNamespace("overworld"))
                .build();
        assertFalse(withDim.matches(null, 0.0, 64.0, 0.0, HolderLookup.Provider.EMPTY));

        var withSky = LocationPredicate.location()
                .setCanSeeSky(true)
                .build();
        assertFalse(withSky.matches(null, 0.0, 64.0, 0.0, HolderLookup.Provider.EMPTY));

        var zeroRadiusParams = new LootParams.Builder(null)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 0.0F)
                .create(LootContextParamSets.EMPTY);
        var ctx = new LootContext.Builder(zeroRadiusParams)
                .withOptionalRandomSeed(1L)
                .create(Optional.empty());
        assertTrue(ExplosionCondition.survivesExplosion().build().test(ctx));
    }

    @Test void lootTableProviderValidatesCompositeEntryChildren() {
        LootRegistries.bootstrap();
        var recorded = new ArrayList<String>();
        var tmp = java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "fish-loot-provider-test-" + System.nanoTime());
        var provider = new LootTableProvider(
                Set.of(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:blocks/ore"))),
                List.of(new LootTableProvider.SubProviderEntry(
                        lookup -> new net.minecraft.data.loot.BlockLootSubProvider(lookup) {
                            @Override
                            protected void generate() {
                                add(Identifier.parse("test:ore"),
                                        createOreDrop(Identifier.parse("test:ore"), Identifier.parse("test:gem")));
                            }
                        },
                        LootContextParamSets.BLOCK)));
        var lookup = new RegistrySetBuilder().add(Registries.LOOT_TABLE, provider)
                .build(HolderLookup.Provider.EMPTY);
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:blocks/ore"));
        var table = lookup.getOrThrow(key).value();
        assertEquals(Optional.of(key.identifier()), table.getRandomSequence());
        assertSame(LootContextParamSets.BLOCK, table.getParamSet());
        var sink = new net.minecraft.data.CachedOutput() {
            @Override public void writeIfNeeded(java.nio.file.Path path, byte[] bytes, com.google.common.hash.HashCode hash) {}
            @Override public void registry(Identifier source, String field, String registry,
                                           Identifier id, boolean tag, boolean optional) {
                recorded.add(field + "->" + id);
            }
        };
        new net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider(
                new net.minecraft.data.PackOutput(tmp), lookup, Set.of("test"))
                .add(Registries.LOOT_TABLE, LootTable.DIRECT_CODEC).run(sink).join();
        assertTrue(recorded.stream().anyMatch(s -> s.contains(".children[0].name->test:ore")),
                "Expected composite child 0 reference, got " + recorded);
        assertTrue(recorded.stream().anyMatch(s -> s.contains(".children[1].name->test:gem")),
                "Expected composite child 1 reference, got " + recorded);
    }

    @Test void missingRequiredTableFailsDuringRegistryBuild() {
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:missing"));
        var provider = new LootTableProvider(Set.of(key), List.of());
        var error = assertThrows(IllegalStateException.class, () -> new RegistrySetBuilder()
                .add(Registries.LOOT_TABLE, provider).build(HolderLookup.Provider.EMPTY));
        assertTrue(Arrays.stream(error.getSuppressed()).anyMatch(e -> e.getMessage().contains("test:missing")));
    }

    @Test void tableConditionsFollowBuilderAndNestedContexts() {
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:guarded"));
        var plain = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("test:plain"));
        var outer = NeoForgeConditions.modLoaded("outer");
        var inner = NeoForgeConditions.modLoaded("inner");
        var local = NeoForgeConditions.always();
        var entry = new LootTableProvider.SubProviderEntry(output -> () -> {
            var scoped = output.withConditions(List.of(outer)).withConditions(List.of(inner));
            var ref = scoped.accept(key, LootTable.lootTable().withCondition(local));
            assertSame(ref, output.lookup(Registries.LOOT_TABLE).getOrThrow(key));
            output.accept(plain, LootTable.lootTable());
        }, LootContextParamSets.CHEST);
        var registries = new RegistrySetBuilder().add(Registries.LOOT_TABLE,
                new LootTableProvider(Set.of(key), List.of(entry))).buildPatch(
                HolderLookup.Provider.EMPTY, HolderLookup.Provider.EMPTY,
                new net.minecraft.core.Cloner.Factory().addCodec(Registries.LOOT_TABLE, LootTable.DIRECT_CODEC));
        assertEquals(Map.of(key, List.of(local, inner, outer)), registries.conditionsByRegistry().get(Registries.LOOT_TABLE));
        var copy = registries.full().getOrThrow(key).value();
        assertSame(LootContextParamSets.CHEST, copy.getParamSet());
        assertEquals(Optional.of(key.identifier()), copy.getRandomSequence());
    }
}
