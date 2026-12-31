package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.levelgen.carver.*;
import net.minecraft.world.level.levelgen.placement.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import com.google.gson.JsonParser;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.*;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.feature.SequenceFeature;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldgenDataCodecTest {
    private static final Identifier ID = Identifier.parse("test:item");
    private static final BlockStateData STONE = BlockStateData.of("minecraft:stone");
    private static final BlockStateData PILLAR = BlockStateData.of("test:pillar").with("axis", "y");

    private static <T> void roundTrip(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        var decoded = codec.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        if (value instanceof HeightProvider || value instanceof WorldCarver) {
            assertEquals(encoded, codec.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow());
        } else assertEquals(value, decoded);
    }

    @Test
    void worldgenFormatsRejectLegacyFields() {
        var stem = JsonParser.parseString("""
                {"type":"test:demo","generator":{"type":"minecraft:flat",
                "settings":{"layers":[{"height":2,"block":"minecraft:stone"}],"structure_overrides":[]}}}
                """).getAsJsonObject();
        roundTrip(LevelStem.CODEC, LevelStem.CODEC.parse(JsonOps.INSTANCE, stem).getOrThrow());
        for (String field : List.of("structure_sets", "fish:seed_override")) {
            var invalid = stem.deepCopy();
            invalid.add(field, JsonParser.parseString(field.equals("structure_sets") ? "[]" : "42"));
            assertTrue(LevelStem.CODEC.parse(JsonOps.INSTANCE, invalid).isError());
        }
        var generator = stem.getAsJsonObject("generator");
        generator.add("config", generator.remove("settings"));
        generator.addProperty("settings", "test:demo");
        generator.add("biome_source", JsonParser.parseString("""
                {"type":"minecraft:fixed","biome":"minecraft:plains"}
                """));
        assertTrue(LevelStem.CODEC.parse(JsonOps.INSTANCE, stem).isError());
        for (var json : List.of(
                """
                {"type":"minecraft:template","template":"test:hut","rotation":"none"}
                """,
                """
                {"type":"minecraft:ore","size":4,"target":{"type":"minecraft:true"},"state":"stone","air":{"type":"minecraft:true"}}
                """,
                """
                {"type":"minecraft:tree","foliage_placer":{"type":"fish:rounded"},"decorators":[{"type":"fish:offset_block"}]}
                """)) {
            assertTrue(FeatureData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError());
        }
    }

    @Test
    void placementDispatchAndDomain() {
        var selected = new RandomlySelectedPlacement(
                OffsetPlacement.horizontal(net.minecraft.util.valueproviders.UniformInt.of(-3, 4)),
                new net.minecraft.world.level.levelgen.feature.CuboidPlacement(ConstantInt.of(7), ConstantInt.of(1), true, true));
        roundTrip(PlacementModifier.CODEC, selected);
        assertEquals(new net.minecraft.util.InclusiveRange<>(-5, 7),
                selected.modifyXzDomain(new net.minecraft.util.InclusiveRange<>(-2, 1)));
        assertTrue(PlacementModifier.CODEC.encodeStart(JsonOps.INSTANCE, OffsetPlacement.of(17, 0, 0)).isError());
        assertTrue(PlacementModifier.CODEC.encodeStart(JsonOps.INSTANCE, CountPlacement.of(4097)).isError());
        assertTrue(PlacementModifier.CODEC.encodeStart(JsonOps.INSTANCE, new RandomlySelectedPlacement()).isError());
    }

    @Test
    void sampleRegisteredHeightProviders() {
        var anchors = new VerticalAnchor.Context(-64, 384, 62);
        var random = new net.minecraft.world.level.levelgen.LegacyRandomSource(42);
        var min = VerticalAnchor.relativeToSeaLevel(-2);
        var max = VerticalAnchor.relativeToSeaLevel(3);
        assertEquals(60, ConstantHeight.of(min).sample(random, anchors));
        for (var provider : List.of(UniformHeight.of(min, max), BiasedToBottomHeight.of(min, max, 1),
                VeryBiasedToBottomHeight.of(min, max, 1), TrapezoidHeight.of(min, max, 2))) {
            var json = HeightProvider.CODEC.encodeStart(JsonOps.INSTANCE, provider).getOrThrow();
            var decoded = HeightProvider.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            assertSame(provider.getType(), decoded.getType());
            for (int i = 0; i < 16; ++i) {
                int y = decoded.sample(random, anchors);
                assertTrue(y >= 60 && y <= 65);
            }
        }
    }

    @Test
    void roundTripsAllTypedWorldgenDataCodecs() {
        roundTrip(BlockStateData.CODEC, STONE);
        roundTrip(BlockStateData.CODEC, PILLAR);
        var pillar = PILLAR.toJson().getAsJsonObject();
        assertEquals("test:pillar", pillar.get("id").getAsString());
        assertEquals("y", pillar.getAsJsonObject("properties").get("axis").getAsString());
        var oldState = com.google.gson.JsonParser.parseString("""
                {"Name":"test:pillar","Properties":{"axis":"y"}}
                """);
        assertTrue(BlockStateData.CODEC.parse(JsonOps.INSTANCE, oldState).error().isPresent());

        roundTrip(HeightProvider.CODEC, ConstantHeight.of(VerticalAnchor.absolute(10)));
        roundTrip(HeightProvider.CODEC, UniformHeight.of(VerticalAnchor.aboveBottom(0), VerticalAnchor.belowTop(5)));
        roundTrip(HeightProvider.CODEC, TrapezoidHeight.of(VerticalAnchor.absolute(0), VerticalAnchor.absolute(64), 8));
        roundTrip(HeightProvider.CODEC, new WeightedListHeight(net.minecraft.util.random.WeightedList.<HeightProvider>builder()
                .add(ConstantHeight.of(VerticalAnchor.absolute(4)), 2).build()));

        roundTrip(BlockPredicateData.CODEC, BlockPredicateData.allOf(
                BlockPredicateData.solid(),
                BlockPredicateData.matchingBlocks(PILLAR).withOffset(0, -1, 0),
                BlockPredicateData.matchingTag(ID),
                BlockPredicateData.belowHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)));

        var noiseDef = NormalNoise.builder().setBaseOctave(-5).setOctaveCount(2).build();
        roundTrip(BlockStateProviderData.CODEC, BlockStateProviderData.ruleBased(
                BlockStateProviderData.simple(STONE),
                List.of(new BlockStateProviderData.Rule(BlockPredicateData.replaceable(),
                        BlockStateProviderData.noise(42L, noiseDef, 0.25f, List.of(PILLAR))))));

        var df = DensityFunctionData.clamp(
                DensityFunctionData.add(
                        DensityFunctionData.noise(ID, 1.0, 0.5),
                        DensityFunctionData.gradient(DensityFunctions.Axis.Y, 0, 16, 1f, -1f)),
                -1f, 1f);
        roundTrip(DensityFunctionData.CODEC, df);
        roundTrip(NoiseRouterData.CODEC, NoiseRouterData.builder().chunkSurfaceLevel(12).finalDensity(df).build());
        roundTrip(AquiferConfigData.CODEC, new AquiferConfigData(df, df, df, df, df, df));

        roundTrip(MaterialConditionData.CODEC, MaterialConditionData.not(
                MaterialConditionData.stoneDepthCheck(1, true, 2, "floor")));
        roundTrip(MaterialRuleData.CODEC, MaterialRuleData.sequence(
                MaterialRuleData.ifTrue(MaterialConditionData.abovePreliminarySurface(),
                        MaterialRuleData.bandlands(List.of(STONE, PILLAR))),
                MaterialRuleData.state(STONE)));

        var climate = ClimateParameterListData.of(new ClimateParameterListData.Entry(ID,
                ClimateParameterListData.ParameterPointData.of(
                        ClimateParameterListData.Span.of(-1f, 0.5f),
                        ClimateParameterListData.Span.point(0f),
                        ClimateParameterListData.Span.point(0f),
                        ClimateParameterListData.Span.point(0f),
                        ClimateParameterListData.Span.point(0f),
                        ClimateParameterListData.Span.point(0f),
                        0.1f)));
        roundTrip(ClimateParameterListData.CODEC, climate);
        roundTrip(BiomeSourceData.CODEC, BiomeSourceData.fixed(ID));
        roundTrip(BiomeSourceData.CODEC, BiomeSourceData.multiNoise(ID));
        roundTrip(BiomeSourceData.CODEC, BiomeSourceData.multiNoise(climate.biomes()));
        roundTrip(BiomeSourceData.CODEC, BiomeSourceData.checkerboard(List.of(ID), 3));
        roundTrip(BiomeSourceData.CODEC, BiomeSourceData.theEnd());

        var children = List.<FeatureData>of(
                FeatureData.noOp(),
                new FeatureData.Ore(List.of(FeatureData.Replacement.block(STONE.name(), PILLAR),
                        FeatureData.Replacement.block(PILLAR.name(), STONE)), 6, 0.25f, true),
                new FeatureData.Tree(BlockStateProviderData.simple(PILLAR), new FeatureData.StraightTrunk(4, 2, 1),
                        BlockStateProviderData.simple(STONE), new FeatureData.BlobFoliage(2, 0, 3),
                        new FeatureData.TwoLayers(1, 0, 1), true, BlockStateProviderData.simple(STONE)),
                FeatureData.disk(BlockStateProviderData.simple(STONE), BlockPredicateData.solid(), 1, 3, 1),
                FeatureData.blockColumn(List.of(new FeatureData.ColumnLayer(2, BlockStateProviderData.simple(PILLAR))),
                        "up", BlockPredicateData.replaceable(), true),
                new FeatureData.Template(List.of(
                        new FeatureData.WeightedTemplate(new FeatureData.TemplateEntry(ID, List.of("none")), 1),
                        new FeatureData.WeightedTemplate(new FeatureData.TemplateEntry(ID, List.of("180", "clockwise_90")), 3)),
                        Optional.of(ID)));
        var placed = net.minecraft.core.HolderSet.direct(child -> net.minecraft.core.Holder.direct(
                new PlacedFeature(net.minecraft.core.Holder.direct(child), List.of())), children);
        roundTrip(FeatureData.CODEC, new SequenceFeature(placed));

        roundTrip(PlacementModifier.CODEC, BiomeFilter.biome());
        roundTrip(PlacementModifier.CODEC, SurfaceRelativeThresholdFilter.of(
                Heightmap.Types.OCEAN_FLOOR_WG, -2, 2));
        roundTrip(PlacementModifier.CODEC, FixedPlacement.of(new net.minecraft.core.BlockPos(1, 2, 3)));

        roundTrip(WorldCarver.DIRECT_CODEC, new CaveWorldCarver(0.5f, ConstantHeight.of(VerticalAnchor.absolute(2)), ConstantInt.of(3),
                            ConstantFloat.of(2f), false, ConstantFloat.of(1f), ConstantFloat.of(1f),
                            ConstantFloat.of(1f), ConstantFloat.of(1f), ConstantFloat.of(-0.7f)));
        roundTrip(WorldCarver.DIRECT_CODEC, new CanyonWorldCarver(0.2f, ConstantHeight.of(VerticalAnchor.absolute(4)), ConstantFloat.of(0f),
                            new CanyonWorldCarver.Shape(ConstantFloat.of(0.6f), ConstantFloat.of(3f), 3,
                                    ConstantFloat.of(1f), 1f, 0f, ConstantFloat.of(2f))));

        roundTrip(FishTemplateData.CODEC, FishTemplateData.builder()
                .block(0, 0, 0, PILLAR)
                .connector(0, 1, 0, 2, "entry", "exit", ID)
                .build());

        roundTrip(StructureProcessorData.CODEC, StructureProcessorData.rule(new StructureProcessorData.RuleEntry(
                new StructureProcessorData.RuleTestData.BlockMatch(STONE),
                Optional.of(new StructureProcessorData.RuleTestData.AlwaysTrue()),
                PILLAR)));
        roundTrip(StructureProcessorData.CODEC, StructureProcessorData.protectedTag(ID));
        roundTrip(StructureProcessorData.CODEC, StructureProcessorData.gravity(Heightmap.Types.WORLD_SURFACE_WG, -1));

        roundTrip(StructurePlacementData.CODEC,
                StructurePlacementData.randomSpread(16, 4, 123, "triangular").excluding(ID, 2));
        roundTrip(StructurePlacementData.CODEC, StructurePlacementData.dimensionOrigin());

        var dt = DimensionType.builder(0, 256)
                .skybox(DimensionType.Skybox.END)
                .ambientLight(0.2f)
                .attributes(net.minecraft.world.attribute.EnvironmentAttributeMap.builder()
                        .set(net.minecraft.world.attribute.EnvironmentAttributes.SKY_COLOR,
                                net.minecraft.util.ARGB.vector3fFromRGB24(0x112233)).build())
                .timeline(ID)
                .defaultClock(ID)
                .build();
        roundTrip(DimensionType.DIRECT_CODEC, dt);
    }

    @Test
    void rejectsInvalidInputs() {
        var unsupported = com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:has_sturdy_face","direction":"up"}
                """);
        assertTrue(BlockPredicateData.CODEC.parse(JsonOps.INSTANCE, unsupported).error().orElseThrow()
                .message().contains("Unsupported block predicate minecraft:has_sturdy_face"));
        assertThrows(IllegalArgumentException.class, () -> BlockPredicateData.solid().withOffset(17, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new MaterialConditionData.StoneDepth(0, false, 0, "side"));
        assertThrows(IllegalArgumentException.class, () -> ClimateParameterListData.Span.of(1f, -1f));
        assertThrows(IllegalArgumentException.class, () -> StructurePlacementData.dimensionOrigin().excluding(ID, 17));
        assertThrows(IllegalArgumentException.class, () -> new FeatureData.TemplateEntry(ID, List.of("spin")));
    }
}
