package org.moddedmite.fishloader.builtin;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Exact class families, shared by the index checker, Knot and distribution checks. */
public record BuiltinExports(String module, boolean parent) {
    private static final String LEVEL = "net.minecraft.world.level.";
    private static final String GEN = LEVEL + "levelgen.";
    private static final String DF = GEN + "densityfunction.";
    private static final String SYNTH = GEN + "synth.";
    private static final Map<String, BuiltinExports> OWNERS = owners();

    private static Map<String, BuiltinExports> owners() {
        var owners = new HashMap<String, BuiltinExports>();
        add(owners, "fish-highway", false, Set.of(
                "net.neoforged.neoforge.event.level.BlockEvent",
                "net.neoforged.neoforge.event.level.block.BreakBlockEvent",
                "net.neoforged.neoforge.event.level.block.CropGrowEvent",
                "net.neoforged.neoforge.event.level.PistonEvent"));
        add(owners, "fish-events", false, Set.of(
                "net.neoforged.neoforge.client.event.ClientTickEvent",
                "net.neoforged.neoforge.client.event.RenderHudEvent",
                "net.neoforged.neoforge.client.event.RenderHudLayerEvent",
                "net.neoforged.neoforge.client.event.RegisterHudLayersEvent",
                "net.neoforged.neoforge.client.event.ScreenEvent",
                "net.neoforged.neoforge.event.entity.player.ItemTooltipEvent",
                "net.neoforged.neoforge.event.CommandEvent",
                "net.neoforged.neoforge.event.level.LevelEvent",
                "net.neoforged.neoforge.event.level.ChunkDataEvent",
                "net.neoforged.neoforge.event.level.ChunkEvent",
                "net.neoforged.neoforge.event.level.ExplosionEvent",
                "net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent",
                "net.neoforged.neoforge.event.entity.player.PlayerInteractEvent"));
        add(owners, "fish-events", false, Set.of(
                "net.neoforged.neoforge.event.server.ServerLifecycleEvent",
                "net.neoforged.neoforge.event.server.ServerAboutToStartEvent",
                "net.neoforged.neoforge.event.server.ServerStartingEvent",
                "net.neoforged.neoforge.event.server.ServerStartedEvent",
                "net.neoforged.neoforge.event.server.ServerStoppingEvent",
                "net.neoforged.neoforge.event.server.ServerStoppedEvent",
                "net.neoforged.neoforge.event.entity.EntityEvent",
                "net.neoforged.neoforge.event.entity.living.LivingEvent",
                "net.neoforged.neoforge.event.entity.player.PlayerEvent",
                "net.neoforged.neoforge.event.tick.ServerTickEvent",
                "net.neoforged.neoforge.event.tick.LevelTickEvent",
                "net.neoforged.neoforge.event.tick.PlayerTickEvent",
                "net.neoforged.neoforge.event.tick.EntityTickEvent",
                "net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent",
                "net.neoforged.neoforge.event.entity.EntityJoinLevelEvent",
                "net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent",
                "net.neoforged.neoforge.event.entity.player.AttackEntityEvent",
                "net.neoforged.neoforge.event.entity.living.LivingDeathEvent",
                "net.neoforged.neoforge.event.entity.living.LivingHealEvent",
                "net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent",
                "net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent",
                "net.neoforged.neoforge.event.entity.living.LivingDamageEvent",
                "net.neoforged.neoforge.event.entity.living.LivingDropsEvent"));
        add(owners, "fish-events", true, Set.of(
                "net.neoforged.fml.event.IModBusEvent",
                "net.neoforged.fml.common.EventBusSubscriber",
                "net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLClientSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent",
                "net.neoforged.neoforge.common.NeoForge",
                "org.moddedmite.fishloader.api.event.ModEvents"));
        add(owners, "fish-highway", false, Set.of("net.neoforged.neoforge.registries.RegisterEvent"));
        add(owners, "fish-highway", true, HighwayExports.PARENT);
        add(owners, "fish-highway", false, HighwayExports.KNOT);
        add(owners, "fish-datagen", false, Set.of(
                "net.minecraft.client.data.models.ModelProvider",
                "net.minecraft.client.data.models.BlockModelGenerators",
                "net.minecraft.client.data.models.ItemModelGenerators",
                "net.minecraft.data.loot.LootTableProvider", "net.minecraft.data.loot.LootTableSubProvider",
                "net.minecraft.data.loot.BlockLootSubProvider", "net.minecraft.data.loot.EntityLootSubProvider",
                "net.minecraft.data.recipes.RecipeBuilder", "net.minecraft.data.recipes.RecipeOutput",
                "net.minecraft.data.recipes.ShapedRecipeBuilder", "net.minecraft.data.recipes.ShapelessRecipeBuilder",
                "net.minecraft.data.recipes.RecipeProvider", "net.minecraft.data.recipes.SimpleCookingRecipeBuilder",
                "net.minecraft.data.tags.TagAppender", "net.minecraft.data.tags.TagsProvider",
                "net.minecraft.data.tags.BlockItemTagsProvider",
                "net.neoforged.neoforge.common.data.LanguageProvider",
                "net.neoforged.neoforge.common.data.SoundDefinitionsProvider",
                "net.minecraft.data.advancements.AdvancementProvider", "net.minecraft.data.advancements.AdvancementSubProvider",
                "net.neoforged.neoforge.common.data.BlockTagsProvider",
                "net.neoforged.neoforge.common.data.ItemTagsProvider",
                "net.minecraft.data.DataProvider", "net.minecraft.data.DataGenerator",
                "net.minecraft.data.PackOutput", "net.minecraft.data.CachedOutput", "net.minecraft.data.HashCache",
                "net.neoforged.neoforge.common.data.ExistingFileHelper",
                "net.neoforged.neoforge.data.DatapackBuiltinEntriesProvider",
                "net.neoforged.neoforge.data.event.GatherDataEvent"));
        add(owners, "fish-worldgen", true, Set.of(DF + "DensitySampler", DF + "DensityVolume"));
        add(owners, "fish-worldgen", false, Set.of(
                "net.minecraft.util.RandomSource",
                LEVEL + "biome.BiomeManager",
                LEVEL + "biome.CachedChunkBiomeResolver",
                LEVEL + "biome.CheckerboardColumnBiomeSource",
                LEVEL + "biome.Climate",
                LEVEL + "biome.FeatureSorter",
                LEVEL + "biome.FixedBiomeSource",
                LEVEL + "biome.MultiNoiseBiomeSource",
                LEVEL + "biome.NoiseBiomeResolver",
                LEVEL + "biome.TheEndBiomeSource",
                GEN + "Aquifer",
                GEN + "Beardifier",
                GEN + "ChunkTerrainBuilder",
                GEN + "Heightmap",
                GEN + "LegacyRandomSource",
                GEN + "MarsagliaPolarGaussian",
                GEN + "NoiseColumn",
                GEN + "NoiseRouter",
                LEVEL + "dimension.DimensionType",
                LEVEL + "dimension.LevelStem",
                GEN + "NoiseBasedChunkGenerator",
                GEN + "NoiseSettings",
                GEN + "PositionalRandomFactory",
                GEN + "RandomState",
                GEN + "VerticalAnchor",
                GEN + "WorldgenRandom",
                GEN + "XoroshiroRandomSource",
                GEN + "blockpredicates.BlockPredicate",
                GEN + "carver.CanyonWorldCarver",
                GEN + "carver.CaveWorldCarver",
                GEN + "carver.WorldCarver",
                DF + "DensityFunction",
                DF + "DensityFunctionCompiler",
                DF + "DensityFunctions",
                DF + "DistanceMetric",
                DF + "SamplerContext",
                DF + "generator.NoiseFunction",
                DF + "op.BinaryFunction",
                DF + "op.RoundFunction",
                DF + "op.SplineFunction",
                DF + "op.UnaryFunction",
                DF + "op.upscale.UpscaleFunction",
                GEN + "feature.Feature",
                GEN + "feature.OreFeature",
                GEN + "feature.TreeFeature",
                GEN + "feature.stateproviders.BlockStateProvider",
                GEN + "feature.stateproviders.RuleBasedStateProvider",
                GEN + "heightproviders.HeightProvider",
                GEN + "material.MaterialRules",
                GEN + "material.condition.MaterialCondition",
                GEN + "material.rule.OreVeinRule",
                GEN + "placement.FeaturePlacer",
                GEN + "placement.PlacedFeature",
                GEN + "placement.PlacementModifier",
                GEN + "structure.BoundingBox",
                GEN + "structure.StructureSet",
                GEN + "structure.StructureStart",
                GEN + "structure.placement.StructurePlacement",
                GEN + "structure.pools.JigsawPlacement",
                GEN + "structure.templatesystem.StructureTemplate",
                SYNTH + "BlendedNoise",
                SYNTH + "GradientNoise",
                SYNTH + "Noise",
                SYNTH + "NoiseStack",
                SYNTH + "NormalNoise",
                SYNTH + "PerlinNoise",
                SYNTH + "SimplexNoise"));
        return Map.copyOf(owners);
    }

    private static void add(Map<String, BuiltinExports> owners, String module, boolean parent, Set<String> names) {
        var entry = new BuiltinExports(module, parent);
        for (String name : names) {
            if (owners.putIfAbsent(name, entry) != null) throw new IllegalStateException("Duplicate export " + name);
        }
    }

    public static Set<String> names() { return OWNERS.keySet(); }

    public static BuiltinExports owner(String name) {
        return OWNERS.get(HighwayExports.family(name));
    }

    public static boolean isParent(String name) {
        var export = owner(name);
        return export != null && export.parent;
    }
}
