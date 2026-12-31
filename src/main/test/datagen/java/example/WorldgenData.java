package example;

import net.minecraft.world.level.levelgen.feature.SequenceFeature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.core.Vec3i;

import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.levelgen.carver.*;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.common.world.StructureModifiers;

import java.util.*;
import net.minecraft.resources.*;
import net.minecraft.world.level.dimension.*;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep.Decoration;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.*;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.biome.Biome.TemperatureModifier;
import net.neoforged.neoforge.common.world.ClimateSettingsBuilder;
import net.neoforged.neoforge.common.world.BiomeSpecialEffectsBuilder;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.modifier.MobSpawnSettingsModifier;
import net.minecraft.util.valueproviders.UniformInt;
import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

final class WorldgenData {
    static Identifier id(String path) { return Identifier.parse("example:" + path); }
    private static BlockStateData block(String path) { return BlockStateData.of(id(path)); }

    private static <T> void add(GatherDataRegistryEntriesEvent event, Type<T> type, String path, T value) {
        event.add(type.key(), ctx -> ctx.register(ResourceKey.create(type.key(), id(path)), value));
    }

    static void gatherRegistryEntries(GatherDataRegistryEntriesEvent event) {
        event.add(NeoForgeRegistries.Keys.BIOME_MODIFIERS, ctx -> {
            var biomes = ctx.lookup(Registries.BIOME);
            var placed = ctx.lookup(Registries.PLACED_FEATURE);
            ctx.register(ResourceKey.create(NeoForgeRegistries.Keys.BIOME_MODIFIERS, id("plain_ore")),
                    new BiomeModifiers.AddFeaturesBiomeModifier(
                            HolderSet.direct(biomes.getOrThrow(ResourceKey.create(Registries.BIOME, id("plain")))),
                            HolderSet.direct(placed.getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, id("ore")))),
                            Decoration.RAW_GENERATION));
        });
        event.add(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, ctx -> {
            var post = ctx.lookup(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, id("post")));
            var pig = ctx.lookup(Registries.ENTITY_TYPE).getOrThrow(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse("pig")));
            ctx.register(ResourceKey.create(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS, id("post_pigs")),
                    StructureModifiers.AddSpawnsStructureModifier.singleSpawn(HolderSet.direct(post),
                            new net.minecraft.util.random.Weighted<>(new SpawnerData(pig.value(), UniformInt.of(1, 2)), 5)));
        });

        event.add(TEMPLATE.key(), ctx -> {
            ctx.register(ResourceKey.create(TEMPLATE.key(), id("post")), FishTemplateData.builder()
                    .block(0, 0, 0, block("rock"))
                    .block(0, -1, 0, block("air"))
                    .connector(0, 0, 0, 4, "base", "cap", id("caps"))
                    .build());
            ctx.register(ResourceKey.create(TEMPLATE.key(), id("cap")), FishTemplateData.builder()
                    .block(0, 0, 0, block("rock"))
                    .connector(0, 0, 0, 5, "cap")
                    .build());
        });

        event.add(POOL.key(), ctx -> {
            ctx.register(ResourceKey.create(POOL.key(), id("start")), new Pool(List.of(id("post")), Optional.empty()));
            ctx.register(ResourceKey.create(POOL.key(), id("caps")), new Pool(List.of(id("cap")), Optional.empty()));
        });

        add(event, PROCESSORS, "paint", List.of(
                StructureProcessorData.replace(id("rock"), id("log")),
                StructureProcessorData.custom(id("paint_above"), PaintAbove.types().freeze(),
                        new PaintAbove(id("log"), id("marker"), 4)),
                StructureProcessorData.blockIgnore(block("air"))));

        add(event, STRUCTURE, "post", new Structure(id("start"), id("paint"), 1, 0));
        add(event, SET, "posts", new SetDefinition(
                List.of(new Weighted(id("post"), 1)),
                StructurePlacementData.origin()));

        add(event, NOISE, "climate", NormalNoise.builder().setBaseOctave(-4).setOctaveCount(2).build());

        add(event, DENSITY, "terrain/base",
                DensityFunctionData.gradient(DensityFunctions.Axis.Y, 0, 8, 1f, -1f));

        var router = NoiseRouterData.builder()
                .temperature(DensityFunctionData.noise(id("climate"), 1, 1))
                .chunkSurfaceLevel(4)
                .finalDensity(DensityFunctionData.ref(id("terrain/base")))
                .build();

        var noise = new NoiseSettings(0, 16);

        event.add(DIMENSION_TYPE.key(), ctx -> {
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(), id("sky")),
                    DimensionType.builder(0, 256).build());
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(), id("midnight")),
                    DimensionType.builder(0, 256)
                            .coordinateScale(2.0)
                            .ambientLight(0.35f)
                            .skybox(DimensionType.Skybox.OVERWORLD)
                            .hasFixedTime(true)
                            .attributes(EnvironmentAttributeMap.builder()
                                    .set(EnvironmentAttributes.SUN_ANGLE, 180f)
                                    .set(EnvironmentAttributes.SKY_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x305080))
                                    .set(EnvironmentAttributes.FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x203040)).build())
                            .build());
        });

        event.add(LEVEL_STEM.key(), ctx -> {
            var generator = LevelStem.Generator.noise(id("ridge"), BiomeSourceData.fixed(id("plain")));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(), id("basin")), new LevelStem(id("midnight"), generator));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(), id("ridge")),
                    new LevelStem(id("sky"), generator, List.of(id("posts"))), NeoForgeConditions.always());
        });

        event.add(SETTINGS.key(), ctx -> {
            ctx.register(ResourceKey.create(SETTINGS.key(), id("ridge")),
                    new Settings(new NoiseSettings(0, 256), 0, router));
            ctx.register(ResourceKey.create(SETTINGS.key(), id("test")),
                    new Settings(noise, 0, router));
            ctx.register(ResourceKey.create(SETTINGS.key(), id("wet")),
                    new Settings(noise, 7, router,
                            Optional.of(block("water")),
                            Optional.of(MaterialRuleData.sequence(
                                    MaterialRuleData.ifTrue(
                                            MaterialConditionData.verticalGradient(id("base"),
                                                    VerticalAnchor.absolute(0), VerticalAnchor.absolute(1)),
                                            MaterialRuleData.state(block("marker"))),
                                    MaterialRuleData.ifTrue(
                                            MaterialConditionData.custom(id("at_height"), AtHeight.types().freeze(), new AtHeight(1)),
                                            MaterialRuleData.state(block("marker"))),
                                    MaterialRuleData.ifTrue(
                                            MaterialConditionData.isBiome(id("plain")),
                                            MaterialRuleData.oreVein(block("ore"), block("marker"), block("rock"),
                                                    0f, DensityFunctionData.constant(1), DensityFunctionData.constant(1),
                                                    DensityFunctionData.constant(-1))),
                                    MaterialRuleData.state(block("rock")))),
                            Optional.of(new AquiferConfigData(
                                    DensityFunctionData.constant(4),
                                    DensityFunctionData.constant(0),
                                    DensityFunctionData.constant(1),
                                    DensityFunctionData.constant(0),
                                    DensityFunctionData.constant(0),
                                    DensityFunctionData.constant(0))), false));
        });

        event.add(FEATURE.key(), ctx -> {
            var marker = ctx.lookup(PLACED.key()).getOrThrow(ResourceKey.create(PLACED.key(), id("marker")));
            ctx.register(ResourceKey.create(FEATURE.key(), id("marker_sequence")),
                    new SequenceFeature(HolderSet.direct(marker)));
            ctx.register(ResourceKey.create(FEATURE.key(), id("pillar")),
                    FeatureData.custom(id("pillar"), Pillar.types().freeze(), new Pillar(id("log"), 3)));

            ctx.register(ResourceKey.create(FEATURE.key(), id("marker")),
                    FeatureData.simpleBlock(BlockStateProviderData.ruleBased(
                            BlockStateProviderData.simple(block("rock")),
                            List.of(
                                    new BlockStateProviderData.Rule(
                                            BlockPredicateData.alwaysTrue(),
                                            BlockStateProviderData.ruleBased(List.of())),
                                    new BlockStateProviderData.Rule(
                                            BlockPredicateData.matchingBlocks(block("rock")).withOffset(0, -2, 0),
                                            BlockStateProviderData.simple(block("marker")))))));

            ctx.register(ResourceKey.create(FEATURE.key(), id("tree")),
                    FeatureData.Tree.builder(
                                    BlockStateProviderData.ruleBased(
                                            BlockStateProviderData.simple(block("log")),
                                            List.of(new BlockStateProviderData.Rule(
                                                    BlockPredicateData.heightRange(VerticalAnchor.absolute(4), VerticalAnchor.absolute(4)),
                                                    BlockStateProviderData.simple(block("leaf"))))),
                                    BlockStateProviderData.weighted(List.of(
                                            new BlockStateProviderData.Entry(block("leaf"), 1))),
                                    BlockPredicateData.matchingBlocks(block("rock")),
                                    BlockPredicateData.matchingBlocks(block("air")))
                            .trunk(3, 0, 0)
                            .foliage(1, 2)
                            .roots(BlockStateProviderData.simple(block("rock")))
                            .decorator(0, 0, 0,
                                    BlockPredicateData.matchingBlocks(block("leaf")),
                                    BlockStateProviderData.simple(block("log")))
                            .build());

            ctx.register(ResourceKey.create(FEATURE.key(), id("ore")),
                    FeatureData.ore(
                            BlockPredicateData.matchingBlocks(block("rock")),
                            block("ore"),
                            16,
                            BlockPredicateData.matchingBlocks(block("air"))));
        });

        event.add(PLACED.key(), ctx -> {
            var features = ctx.lookup(FEATURE.key());
            ctx.register(ResourceKey.create(PLACED.key(), id("pillar")), new PlacedFeature(features.getOrThrow(ResourceKey.create(FEATURE.key(), id("pillar"))), List.of(
                    OffsetPlacement.of(5, 12, 6),
                    new SymmetricPair(2),
                    BlockPredicateFilter.forPredicate(BlockPredicateData.allOf(
                            BlockPredicateData.matchingBlocks(block("air")),
                            BlockPredicateData.not(BlockPredicateData.matchingBlocks(block("rock"))),
                            BlockPredicateData.heightRange(VerticalAnchor.absolute(12), VerticalAnchor.absolute(14)))))));

            ctx.register(ResourceKey.create(PLACED.key(), id("marker")), new PlacedFeature(features.getOrThrow(ResourceKey.create(FEATURE.key(), id("marker"))), List.of(
                    OffsetPlacement.of(2, 5, 2))));

            ctx.register(ResourceKey.create(PLACED.key(), id("tree")), new PlacedFeature(features.getOrThrow(ResourceKey.create(FEATURE.key(), id("tree"))), List.of(
                    OffsetPlacement.of(12, 0, 12),
                    HeightRangePlacement.of(ConstantHeight.of(VerticalAnchor.aboveBottom(4))),
                    BlockPredicateFilter.forPredicate(BlockPredicateData.matchingBlocks(block("air"))))));

            ctx.register(ResourceKey.create(PLACED.key(), id("ore")), new PlacedFeature(features.getOrThrow(ResourceKey.create(FEATURE.key(), id("ore"))), List.of(
                    OffsetPlacement.of(5, 0, 11),
                    HeightRangePlacement.of(UniformHeight.of(
                            VerticalAnchor.absolute(2), VerticalAnchor.absolute(3))))));
        });

        event.add(Registries.BLOCK_STATE_PROVIDER, ctx -> {
            var stone = ResourceKey.create(Registries.BLOCK_STATE_PROVIDER, id("stone"));
            ctx.register(stone, BlockStateProvider.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getValueOrThrow(Identifier.parse("minecraft:stone"))));
            ctx.register(ResourceKey.create(Registries.BLOCK_STATE_PROVIDER, id("copy_stone")),
                    new CopyPropertiesProvider(ctx.lookup(Registries.BLOCK_STATE_PROVIDER).getOrThrow(stone)));
            var air = BlockPredicate.matchesBlocks(net.minecraft.Blocks.AIR);
            var clear = BlockPredicate.volumeMatch(Vec3i.ZERO, new Vec3i(0, 1, 0),
                    BlockPredicate.allOf(air, BlockPredicate.not(BlockPredicate.solid())));
            ctx.register(ResourceKey.create(Registries.BLOCK_STATE_PROVIDER, id("clear_column")),
                    new RuleBasedStateProvider(null, List.of(new RuleBasedStateProvider.Rule(clear,
                            ctx.lookup(Registries.BLOCK_STATE_PROVIDER).getOrThrow(stone)))));
        });
        event.add(Registries.CARVER, ctx -> {
            ctx.register(ResourceKey.create(Registries.CARVER, id("cave")),
                    new CaveWorldCarver(1f, ConstantHeight.of(VerticalAnchor.absolute(2)), ConstantInt.of(2),
                            ConstantFloat.of(2f), false, ConstantFloat.of(1f), ConstantFloat.of(1f),
                            ConstantFloat.of(1f), ConstantFloat.of(1f), ConstantFloat.of(-1f)));
            ctx.register(ResourceKey.create(Registries.CARVER, id("canyon")),
                    new CanyonWorldCarver(1f, ConstantHeight.of(VerticalAnchor.absolute(2)), ConstantFloat.of(0f),
                            new CanyonWorldCarver.Shape(ConstantFloat.of(0.6f), ConstantFloat.of(3f), 3,
                                    ConstantFloat.of(1f), 1f, 0f, ConstantFloat.of(2f))));
        });

        event.add(BIOME.key(), ctx -> {
            var placements = ctx.lookup(PLACED.key());
            var carvers = ctx.lookup(CARVER.key());
            ctx.register(ResourceKey.create(BIOME.key(), id("plain")),
                    new Biome(
                            ClimateSettingsBuilder.create(true, 0.8F, TemperatureModifier.NONE, 0.4F).build(),
                            EnvironmentAttributeMap.EMPTY, BiomeSpecialEffectsBuilder.create(0xff3f76e4).build(),
                            new BiomeGenerationSettings.Builder(placements, carvers)
                                    .addFeature(Decoration.RAW_GENERATION, ResourceKey.create(PLACED.key(), id("marker")))
                                    .addFeature(Decoration.RAW_GENERATION, ResourceKey.create(PLACED.key(), id("tree")))
                                    .addFeature(Decoration.RAW_GENERATION, ResourceKey.create(PLACED.key(), id("ore")))
                                    .build()));
            var pig = ctx.lookup(Registries.ENTITY_TYPE).getOrThrow(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse("pig")));
            var attributes = EnvironmentAttributeMap.builder()
                    .set(EnvironmentAttributes.FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x92a6ac))
                    .modify(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettingsModifier.overlay(),
                            new MobSpawnSettings.Builder().addSpawn(pig.value(), 5, 1, 2).build())
                    .build();
            ctx.register(ResourceKey.create(BIOME.key(), id("karst")),
                    new Biome(
                            ClimateSettingsBuilder.create(true, 0.1F, TemperatureModifier.FROZEN, 0.6F).build(),
                            attributes, BiomeSpecialEffectsBuilder.create(0xff356c89).grassColorOverride(0xff76a66a).build(),
                            new BiomeGenerationSettings.Builder(placements, carvers)
                                    .addFeature(Decoration.LAKES, ResourceKey.create(PLACED.key(), id("pillar")))
                                    .addCarver(ResourceKey.create(CARVER.key(), id("cave")))
                                    .addCarver(ResourceKey.create(CARVER.key(), id("canyon")))
                                    .build()));
        });

        add(event, PARAMETERS, "test", ClimateParameterListData.of(
                new ClimateParameterListData.Entry(id("plain"), ClimateParameterListData.ParameterPointData.zero())));
    }

    static void gather(GatherDataEvent.Server event) {
        event.addProvider((out, lookup) -> new GlobalLootModifierProvider(out, lookup) {
            protected void start() {
                add("zombie_bonus", new net.neoforged.neoforge.common.loot.AddTableLootModifier(
                        java.util.Optional.of(net.minecraft.core.Holder.direct(
                                net.neoforged.neoforge.common.loot.LootTableIdCondition.builder(
                                        Identifier.parse("example:entities/zombie")).build())),
                        net.neoforged.neoforge.common.loot.IGlobalLootModifier.DEFAULT_PRIORITY,
                        ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Identifier.parse("example:copper"))),
                        NeoForgeConditions.always());
            }
        });
    }
}
