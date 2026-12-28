package example;

import com.google.gson.JsonParser;
import java.util.*;
import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;
import net.neoforged.neoforge.common.data.ModifierData;
import net.minecraft.world.level.dimension.*;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.resources.*;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

final class WorldgenData {
    static Identifier id(String path) { return Identifier.parse("example:"+path); }
    private static Node node(String json) { return new Node(JsonParser.parseString(json)); }

    private static <T> void add(RegistrySetBuilder builder, Type<T> type, String path, T value) {
        builder.add(type.key(),ctx -> ctx.register(ResourceKey.create(type.key(),id(path)),value));
    }

    static void bootstrap(RegistrySetBuilder builder) {
        builder.add(ModifierData.BIOME, ctx -> ctx.register(ResourceKey.create(ModifierData.BIOME,id("plain_ore")),
                ModifierData.features("example:plain",id("ore"),"raw_generation",true)));
        builder.add(ModifierData.STRUCTURE, ctx -> ctx.register(ResourceKey.create(ModifierData.STRUCTURE,id("post_pigs")),
                ModifierData.addSpawn(ModifierData.STRUCTURE,"example:post",Identifier.parse("pig"),5,1,2)));
        builder.add(TEMPLATE.key(),ctx -> {
            ctx.register(ResourceKey.create(TEMPLATE.key(),id("post")),node("""
                    {"blocks":[{"x":0,"y":0,"z":0,"state":"example:rock"},
                               {"x":0,"y":-1,"z":0,"state":"example:air"}],
                     "connectors":[{"x":0,"y":0,"z":0,"face":4,"name":"base","target":"cap","pool":"example:caps"}]}
                    """));
            ctx.register(ResourceKey.create(TEMPLATE.key(),id("cap")),node("""
                    {"blocks":[{"x":0,"y":0,"z":0,"state":"example:rock"}],
                     "connectors":[{"x":0,"y":0,"z":0,"face":5,"name":"cap"}]}
                    """));
        });
        builder.add(POOL.key(),ctx -> {
            ctx.register(ResourceKey.create(POOL.key(),id("start")),new Pool(List.of(id("post")),Optional.empty()));
            ctx.register(ResourceKey.create(POOL.key(),id("caps")),new Pool(List.of(id("cap")),Optional.empty()));
        });
        add(builder,PROCESSORS,"paint",List.of(new Replacement(id("rock"),id("log")),
                new CustomProcessor(new Node(PaintAbove.types().freeze().encodeStart(
                        com.mojang.serialization.JsonOps.INSTANCE,new PaintAbove(id("log"),id("marker"),4)).getOrThrow())),
                new CustomProcessor(node("""
                        {"processor_type":"block_ignore","blocks":["example:air"]}
                        """))));
        add(builder,STRUCTURE,"post",new Structure(id("start"),id("paint"),1,0));
        add(builder,SET,"posts",new SetDefinition(List.of(new Weighted(id("post"),1)),node("{\"type\":\"origin\"}")));
        add(builder,NOISE,"climate",NormalNoise.builder().setBaseOctave(-4).setOctaveCount(2).build());
        add(builder,DENSITY,"terrain/base",node("""
                {"type":"gradient","axis":"y","from_coordinate":0,"to_coordinate":8,"from_value":1,"to_value":-1}
                """));
        var router = node("""
                {"temperature":{"type":"noise","noise":"example:climate","xz_scale":1,"y_scale":1},
                 "vegetation":0,"continents":0,"erosion":0,"depth":0,"ridges":0,
                 "chunk_surface_level":4,"final_density":"example:terrain/base"}
                """);
        var layer = AtHeight.types().freeze().encodeStart(com.mojang.serialization.JsonOps.INSTANCE,
                new AtHeight(1)).getOrThrow();
        var noise = new NoiseSettings(0,16);
        builder.add(DIMENSION_TYPE.key(),ctx -> {
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(),id("sky")),new DimensionType(0,256,256,true,false,1,0));
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(),id("midnight")),
                    new DimensionType(0,256,256,true,false,2,0.35f,"overworld",true,Map.of(
                            "minecraft:visual/sun_angle",com.mojang.datafixers.util.Either.right(180f),
                            "minecraft:visual/sky_color",com.mojang.datafixers.util.Either.left("#305080"),
                            "minecraft:visual/fog_color",com.mojang.datafixers.util.Either.left("#203040"))));
        });
        builder.add(LEVEL_STEM.key(),ctx -> {
            var generator = new LevelStem.Generator(Identifier.parse("minecraft:noise"),id("ridge"),node("""
                    {"type":"minecraft:fixed","biome":"example:plain"}
                    """));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(),id("basin")),new LevelStem(id("midnight"),generator));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(),id("ridge")),new LevelStem(id("sky"),generator,List.of(id("posts"))));
        });
        builder.add(SETTINGS.key(),ctx -> {
            ctx.register(ResourceKey.create(SETTINGS.key(),id("ridge")),new Settings(new NoiseSettings(0,256),0,router));
            ctx.register(ResourceKey.create(SETTINGS.key(),id("test")),new Settings(noise,0,router));
            ctx.register(ResourceKey.create(SETTINGS.key(),id("wet")),new Settings(noise,7,router,
                    Optional.of(node("""
                            {"Name":"example:water"}
                            """)),
                    Optional.of(node("""
                            {"type":"sequence","sequence":[
                              {"type":"condition","if_true":{"type":"vertical_gradient","random_name":"example:base",
                                "true_at_and_below":{"absolute":0},"false_at_and_above":{"absolute":1}},
                                "then_run":{"type":"block","result_state":{"Name":"example:marker"}}},
                              {"type":"condition","if_true":%s,
                                "then_run":{"type":"block","result_state":"example:marker"}},
                              {"type":"condition","if_true":{"type":"biome","biome_is":["example:plain"]},
                                "then_run":{"type":"ore_vein","ore_block":"example:ore","raw_ore_block":"example:marker",
                                "filler_block":"example:rock","raw_ore_chance":0,"density":1,"richness":1,"filler_gap":-1}},
                              {"type":"block","result_state":"example:rock"}]}
                            """.formatted(layer))),
                    Optional.of(node("""
                            {"surface_level":4,"barrier":0,"fluid_level_floodedness":1,
                             "fluid_level_spread":0,"lava":0,"exclusion":0}
                            """))));
        });
        builder.add(FEATURE.key(),ctx -> {
            ctx.register(ResourceKey.create(FEATURE.key(),id("pillar")),new Node(Pillar.types().freeze()
                    .encodeStart(com.mojang.serialization.JsonOps.INSTANCE,new Pillar(id("log"),3)).getOrThrow()));
            ctx.register(ResourceKey.create(FEATURE.key(),id("marker")),node("""
                    {"type":"simple_block","state":{"type":"rule_based","fallback":"example:rock","rules":[
                      {"if_true":{"type":"true"},"then":{"type":"rule_based","rules":[]}},
                      {"if_true":{"type":"matching_blocks","blocks":["example:rock"],"offset":[0,-2,0]},
                       "then":{"type":"simple","state":{"Name":"example:marker"}}}]}}
                    """));
            ctx.register(ResourceKey.create(FEATURE.key(),id("tree")),node("""
                    {"type":"tree","trunk_placer":{"type":"straight_trunk_placer","base_height":3,"height_rand_a":0,"height_rand_b":0},
                     "foliage_placer":{"type":"fish:rounded","height":2,"radius":1},
                     "roots":"example:rock","decorators":[{"type":"fish:offset_block","x":0,"y":0,"z":0,
                       "predicate":"example:leaf","state":"example:log"}],"ground":"example:rock",
                     "replaceable":"example:air","trunk_provider":{"type":"rule_based","fallback":"example:log","rules":[
                       {"if_true":{"type":"height_range","min_inclusive":{"absolute":4},"max_inclusive":{"absolute":4}},"then":"example:leaf"}]},"foliage":{"type":"weighted","entries":[{"data":{"Name":"example:leaf"},"weight":1}]}}
                    """));
            ctx.register(ResourceKey.create(FEATURE.key(),id("ore")),node("""
                    {"type":"ore","target":"example:rock","air":"example:air","state":"example:ore","size":16}
                    """));
        });
        builder.add(PLACED.key(),ctx -> {
            ctx.register(ResourceKey.create(PLACED.key(),id("pillar")),new Placement(id("pillar"),List.of(node("""
                    {"type":"fish:offset","x":5,"y":12,"z":6}
                    """),new Node(SymmetricPair.types().freeze().encodeStart(com.mojang.serialization.JsonOps.INSTANCE,
                            new SymmetricPair(2)).getOrThrow()),node("""
                    {"type":"block_predicate_filter","predicate":{"type":"all_of","predicates":[
                      {"type":"matching_blocks","blocks":"example:air"},
                      {"type":"not","predicate":{"type":"matching_blocks","blocks":"example:rock"}},
                      {"type":"height_range","min_inclusive":{"absolute":12},"max_inclusive":{"absolute":14}}]}}
                    """))));
            ctx.register(ResourceKey.create(PLACED.key(),id("marker")),new Placement(id("marker"),List.of(node("""
                    {"type":"fish:offset","x":2,"y":5,"z":2}
                    """))));
            ctx.register(ResourceKey.create(PLACED.key(),id("tree")),new Placement(id("tree"),List.of(node("""
                    {"type":"fish:offset","x":12,"y":0,"z":12}
                    """),node("""
                    {"type":"height_range","height":{"above_bottom":4}}
                    """),node("""
                    {"type":"block_predicate_filter","state":"example:air"}
                    """))));
            ctx.register(ResourceKey.create(PLACED.key(),id("ore")),new Placement(id("ore"),List.of(node("""
                    {"type":"fish:offset","x":5,"y":0,"z":11}
                    """),node("""
                    {"type":"height_range","height":{"type":"uniform","min_inclusive":{"absolute":2},"max_inclusive":{"absolute":3}}}
                    """))));
        });
        builder.add(CARVER.key(),ctx -> {
            ctx.register(ResourceKey.create(CARVER.key(),id("cave")),node("""
                    {"type":"cave","probability":1,"y":{"absolute":2},"count":2,
                     "vertical_radius_multiplier":1,"floor_level":-1}
                    """));
            ctx.register(ResourceKey.create(CARVER.key(),id("canyon")),node("""
                    {"type":"canyon","probability":1,"y":{"absolute":2},
                     "shape":{"thickness":3,"y_scale":2,"distance_factor":0.6,"width_smoothness":3}}
                    """));
        });
        builder.add(BIOME.key(),ctx -> {
            ctx.register(ResourceKey.create(BIOME.key(),id("plain")),
                    new Biome(List.of(List.of(id("marker"),id("tree"),id("ore")))));
            ctx.register(ResourceKey.create(BIOME.key(),id("karst")),
                    new Biome(List.of(List.of(),List.of(id("pillar"))),List.of(id("cave"),id("canyon"))));
        });
        add(builder,PARAMETERS,"test",node("""
                {"biomes":[{"biome":"example:plain","parameters":{"temperature":0,"humidity":0,
                "continentalness":0,"erosion":0,"depth":0,"weirdness":0,"offset":0}}]}
                """));
    }

    static void gather(GatherDataEvent.Server event) {
        var provider = event.createProvider(out -> new DatapackBuiltinEntriesProvider(out,
                event.getLookupProvider().join(),Set.of("example")));
        MarketData.generate(provider);
        provider.add(ModifierData.BIOME,ModifierData.CODEC).add(ModifierData.STRUCTURE,ModifierData.CODEC);
        event.createProvider(out -> new GlobalLootModifierProvider(out,event.getLookupProvider()) {
            protected void start() {
                add(id("zombie_bonus"), ModifierData.addItem(Identifier.parse("stick"),1)
                        .entity(Identifier.parse("zombie")).priority(500),
                        net.neoforged.neoforge.common.conditions.NeoForgeConditions.always());
            }
        });
        for (var type : WorldgenRegistries.TYPES) register(provider,type);
        provider.withConditions(ResourceKey.create(LEVEL_STEM.key(), id("ridge")),
                net.neoforged.neoforge.common.conditions.NeoForgeConditions.always());
    }

    private static <T> void register(DatapackBuiltinEntriesProvider provider, Type<T> type) {
        provider.add(type.key(),type.codec());
    }
}
