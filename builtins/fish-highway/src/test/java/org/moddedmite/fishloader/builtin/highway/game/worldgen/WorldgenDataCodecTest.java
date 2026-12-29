package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.feature.Feature;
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
        assertEquals(value, decoded);
    }

    @Test
    void roundTripsAllTypedWorldgenDataCodecs() {
        roundTrip(BlockStateData.CODEC, STONE);
        roundTrip(BlockStateData.CODEC, PILLAR);

        roundTrip(HeightProviderData.CODEC, HeightProviderData.constant(VerticalAnchor.absolute(10)));
        roundTrip(HeightProviderData.CODEC, HeightProviderData.uniform(VerticalAnchor.aboveBottom(0), VerticalAnchor.belowTop(5)));
        roundTrip(HeightProviderData.CODEC, HeightProviderData.trapezoid(VerticalAnchor.absolute(0), VerticalAnchor.absolute(64), 8));
        roundTrip(HeightProviderData.CODEC, HeightProviderData.weightedList(List.of(
                new HeightProviderData.Entry(2, HeightProviderData.constant(VerticalAnchor.absolute(4))))));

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

        roundTrip(FeatureData.CODEC, FeatureData.sequence(
                FeatureData.noOp(),
                FeatureData.scatteredOre(BlockPredicateData.solid(), PILLAR, 6, 0.25f),
                FeatureData.disk(BlockStateProviderData.simple(STONE), BlockPredicateData.solid(), 1, 3, 1),
                FeatureData.blockColumn(List.of(new FeatureData.ColumnLayer(2, BlockStateProviderData.simple(PILLAR))),
                        "up", BlockPredicateData.replaceable(), true),
                FeatureData.template(ID, ID, "none"),
                FeatureData.ref(ID)));

        roundTrip(PlacementModifierData.CODEC, PlacementModifierData.biome());
        roundTrip(PlacementModifierData.CODEC, PlacementModifierData.surfaceRelativeThresholdFilter(
                Heightmap.Types.OCEAN_FLOOR_WG, -2, 2));
        roundTrip(PlacementModifierData.CODEC, PlacementModifierData.fixedPlacement(new Feature.Pos(1, 2, 3)));

        roundTrip(CarverData.CODEC, CarverData.cave(0.5f, HeightProviderData.constant(VerticalAnchor.absolute(2)), 3, 1f, -0.7f));
        roundTrip(CarverData.CODEC, CarverData.canyon(0.2f, HeightProviderData.constant(VerticalAnchor.absolute(4)), 3f, 2f, 0.6f, 3));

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
                .attribute("minecraft:visual/sky_color", "#112233")
                .timeline(ID)
                .defaultClock(ID)
                .build();
        roundTrip(DimensionType.DIRECT_CODEC, dt);
    }

    @Test
    void rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> BlockPredicateData.solid().withOffset(17, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new MaterialConditionData.StoneDepth(0, false, 0, "side"));
        assertThrows(IllegalArgumentException.class, () -> ClimateParameterListData.Span.of(1f, -1f));
        assertThrows(IllegalArgumentException.class, () -> StructurePlacementData.origin().excluding(ID, 17));
        assertThrows(IllegalArgumentException.class, () -> new FeatureData.Template(ID, Optional.empty(), "spin"));
    }
}
