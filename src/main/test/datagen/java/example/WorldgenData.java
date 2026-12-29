package example;

import java.util.*;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.resources.*;
import net.minecraft.world.level.dimension.*;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;
import net.neoforged.neoforge.common.data.ModifierData;
import net.neoforged.neoforge.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

final class WorldgenData {
    static Identifier id(String path) { return Identifier.parse("example:" + path); }
    private static BlockStateData block(String path) { return BlockStateData.of(id(path)); }

    private static <T> void add(RegistrySetBuilder builder, Type<T> type, String path, T value) {
        builder.add(type.key(), ctx -> ctx.register(ResourceKey.create(type.key(), id(path)), value));
    }

    static void bootstrap(RegistrySetBuilder builder) {
        builder.add(ModifierData.BIOME, ctx -> ctx.register(ResourceKey.create(ModifierData.BIOME, id("plain_ore")),
                ModifierData.features("example:plain", id("ore"), "raw_generation", true)));
        builder.add(ModifierData.STRUCTURE, ctx -> ctx.register(ResourceKey.create(ModifierData.STRUCTURE, id("post_pigs")),
                ModifierData.addSpawn(ModifierData.STRUCTURE, "example:post", Identifier.parse("pig"), 5, 1, 2)));

        builder.add(TEMPLATE.key(), ctx -> {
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

        builder.add(POOL.key(), ctx -> {
            ctx.register(ResourceKey.create(POOL.key(), id("start")), new Pool(List.of(id("post")), Optional.empty()));
            ctx.register(ResourceKey.create(POOL.key(), id("caps")), new Pool(List.of(id("cap")), Optional.empty()));
        });

        add(builder, PROCESSORS, "paint", List.of(
                StructureProcessorData.replace(id("rock"), id("log")),
                StructureProcessorData.custom(id("paint_above"), PaintAbove.types().freeze(),
                        new PaintAbove(id("log"), id("marker"), 4)),
                StructureProcessorData.blockIgnore(block("air"))));

        add(builder, STRUCTURE, "post", new Structure(id("start"), id("paint"), 1, 0));
        add(builder, SET, "posts", new SetDefinition(
                List.of(new Weighted(id("post"), 1)),
                StructurePlacementData.origin()));

        add(builder, NOISE, "climate", NormalNoise.builder().setBaseOctave(-4).setOctaveCount(2).build());

        add(builder, DENSITY, "terrain/base",
                DensityFunctionData.gradient(DensityFunctions.Axis.Y, 0, 8, 1f, -1f));

        var router = NoiseRouterData.builder()
                .temperature(DensityFunctionData.noise(id("climate"), 1, 1))
                .chunkSurfaceLevel(4)
                .finalDensity(DensityFunctionData.ref(id("terrain/base")))
                .build();

        var noise = new NoiseSettings(0, 16);

        builder.add(DIMENSION_TYPE.key(), ctx -> {
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(), id("sky")),
                    DimensionType.builder(0, 256).build());
            ctx.register(ResourceKey.create(DIMENSION_TYPE.key(), id("midnight")),
                    DimensionType.builder(0, 256)
                            .coordinateScale(2.0)
                            .ambientLight(0.35f)
                            .skybox(DimensionType.Skybox.OVERWORLD)
                            .hasFixedTime(true)
                            .attribute("minecraft:visual/sun_angle", 180f)
                            .attribute("minecraft:visual/sky_color", "#305080")
                            .attribute("minecraft:visual/fog_color", "#203040")
                            .build());
        });

        builder.add(LEVEL_STEM.key(), ctx -> {
            var generator = LevelStem.Generator.noise(id("ridge"), BiomeSourceData.fixed(id("plain")));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(), id("basin")), new LevelStem(id("midnight"), generator));
            ctx.register(ResourceKey.create(LEVEL_STEM.key(), id("ridge")),
                    new LevelStem(id("sky"), generator, List.of(id("posts"))));
        });

        builder.add(SETTINGS.key(), ctx -> {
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
                                    DensityFunctionData.constant(0)))));
        });

        builder.add(FEATURE.key(), ctx -> {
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

        builder.add(PLACED.key(), ctx -> {
            ctx.register(ResourceKey.create(PLACED.key(), id("pillar")), new Placement(id("pillar"), List.of(
                    PlacementModifierData.offset(5, 12, 6),
                    PlacementModifierData.custom(id("symmetric_pair"), SymmetricPair.types().freeze(), new SymmetricPair(2)),
                    PlacementModifierData.blockPredicateFilter(BlockPredicateData.allOf(
                            BlockPredicateData.matchingBlocks(block("air")),
                            BlockPredicateData.not(BlockPredicateData.matchingBlocks(block("rock"))),
                            BlockPredicateData.heightRange(VerticalAnchor.absolute(12), VerticalAnchor.absolute(14)))))));

            ctx.register(ResourceKey.create(PLACED.key(), id("marker")), new Placement(id("marker"), List.of(
                    PlacementModifierData.offset(2, 5, 2))));

            ctx.register(ResourceKey.create(PLACED.key(), id("tree")), new Placement(id("tree"), List.of(
                    PlacementModifierData.offset(12, 0, 12),
                    PlacementModifierData.heightRange(HeightProviderData.constant(VerticalAnchor.aboveBottom(4))),
                    PlacementModifierData.blockPredicateFilter(BlockPredicateData.matchingBlocks(block("air"))))));

            ctx.register(ResourceKey.create(PLACED.key(), id("ore")), new Placement(id("ore"), List.of(
                    PlacementModifierData.offset(5, 0, 11),
                    PlacementModifierData.heightRange(HeightProviderData.uniform(
                            VerticalAnchor.absolute(2), VerticalAnchor.absolute(3))))));
        });

        builder.add(CARVER.key(), ctx -> {
            ctx.register(ResourceKey.create(CARVER.key(), id("cave")),
                    CarverData.cave(1f, HeightProviderData.constant(VerticalAnchor.absolute(2)), 2, 1f, -1f));
            ctx.register(ResourceKey.create(CARVER.key(), id("canyon")),
                    CarverData.canyon(1f, HeightProviderData.constant(VerticalAnchor.absolute(2)), 3f, 2f, 0.6f, 3));
        });

        builder.add(BIOME.key(), ctx -> {
            ctx.register(ResourceKey.create(BIOME.key(), id("plain")),
                    new Biome(List.of(List.of(id("marker"), id("tree"), id("ore")))));
            ctx.register(ResourceKey.create(BIOME.key(), id("karst")),
                    new Biome(List.of(List.of(), List.of(id("pillar"))), List.of(id("cave"), id("canyon"))));
        });

        add(builder, PARAMETERS, "test", ClimateParameterListData.of(
                new ClimateParameterListData.Entry(id("plain"), ClimateParameterListData.ParameterPointData.zero())));
    }

    static void gather(GatherDataEvent.Server event) {
        var provider = event.createProvider(out -> new DatapackBuiltinEntriesProvider(out,
                event.getLookupProvider().join(), Set.of("example")));
        MarketData.generate(provider);
        provider.add(ModifierData.BIOME, ModifierData.CODEC).add(ModifierData.STRUCTURE, ModifierData.CODEC);
        event.createProvider(out -> new GlobalLootModifierProvider(out, event.getLookupProvider()) {
            protected void start() {
                add(id("zombie_bonus"), ModifierData.addItem(Identifier.parse("stick"), 1)
                        .entity(Identifier.parse("zombie")).priority(500),
                        NeoForgeConditions.always());
            }
        });
        for (var type : WorldgenRegistries.TYPES) register(provider, type);
        provider.withConditions(ResourceKey.create(LEVEL_STEM.key(), id("ridge")),
                NeoForgeConditions.always());
    }

    private static <T> void register(DatapackBuiltinEntriesProvider provider, Type<T> type) {
        provider.add(type.key(), type.codec());
    }
}
