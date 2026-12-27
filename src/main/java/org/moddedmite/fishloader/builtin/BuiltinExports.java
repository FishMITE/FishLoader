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
                "net.neoforged.fml.ModContainer",
                "net.neoforged.fml.config.ModConfig",
                "net.neoforged.fml.event.config.ModConfigEvent",
                "net.neoforged.fml.event.IModBusEvent",
                "net.neoforged.fml.common.EventBusSubscriber",
                "net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLClientSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent",
                "net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent",
                "net.neoforged.neoforge.common.NeoForge",
                "org.moddedmite.fishloader.api.event.ModEvents"));
        add(owners, "fish-highway", false, Set.of("net.neoforged.neoforge.registries.RegisterEvent",
                "net.neoforged.neoforge.registries.NewDatapackRegistryEvent",
                "net.neoforged.neoforge.registries.NewRegistryEvent",
                "net.neoforged.neoforge.registries.RegistryManager",
                "net.neoforged.neoforge.registries.datamaps.builtin.Flammable",
                "net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps",
                "net.neoforged.neoforge.registries.DataMapLoader",
                "net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent",
                "net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent",
                "net.neoforged.neoforge.registries.RegistryBuilder",
                "net.neoforged.neoforge.registries.DatapackRegistryBuilder",
                "net.neoforged.neoforge.registries.DeferredRegister",
                "net.neoforged.neoforge.registries.DeferredBlock",
                "net.neoforged.neoforge.registries.DeferredItem",
                "net.neoforged.neoforge.registries.DeferredHolder"));
        add(owners, "fish-highway", true, HighwayExports.PARENT);
        add(owners, "fish-highway", false, HighwayExports.KNOT);
        add(owners, "fish-commands", false, Set.of(
                "net.minecraft.server.permissions.Permission",
                "net.minecraft.server.permissions.Permissions",
                "net.minecraft.server.permissions.PermissionSet",
                "net.minecraft.server.permissions.PermissionSetSupplier",
                "net.minecraft.server.permissions.PermissionCheck",
                "net.minecraft.server.permissions.PermissionProviderCheck",
                "net.minecraft.commands.CommandPermissionLevels",
                "net.minecraft.commands.CommandSource",
                "net.minecraft.commands.CommandSourceStack",
                "net.minecraft.commands.CommandBuildContext",
                "net.minecraft.commands.ParseContext",
                "net.minecraft.commands.ServerPlayerSuggestionContext",
                "net.minecraft.commands.CommandBox",
                "net.minecraft.commands.ParseBox",
                "net.minecraft.commands.SuggestionBox",
                "net.minecraft.commands.Commands",
                "net.minecraft.commands.arguments.SerializableArgument",
                "net.minecraft.commands.arguments.BooleanArgument",
                "net.minecraft.commands.arguments.PrimitiveArguments",
                "net.minecraft.commands.arguments.IdentifierArgument",
                "net.minecraft.commands.arguments.RangeArgument",
                "net.minecraft.commands.arguments.GameModeArgument",
                "net.minecraft.commands.arguments.DimensionArgument",
                "net.minecraft.commands.arguments.EntityArgument",
                "net.minecraft.commands.arguments.ResourceArgument",
                "net.minecraft.commands.arguments.ResourceOrTagArgument",
                "net.minecraft.commands.arguments.SerializableArgumentTypes",
                "net.minecraft.commands.arguments.coordinates.WorldCoordinate",
                "net.minecraft.commands.arguments.coordinates.Coordinates",
                "net.minecraft.commands.arguments.coordinates.WorldCoordinates",
                "net.minecraft.commands.arguments.coordinates.LocalCoordinates",
                "net.minecraft.commands.arguments.coordinates.BlockPosArgument",
                "net.minecraft.commands.arguments.coordinates.Vec3Argument",
                "net.minecraft.commands.arguments.coordinates.Vec2Argument",
                "net.minecraft.commands.arguments.coordinates.RotationArgument",
                "net.minecraft.commands.arguments.selector.EntitySelector",
                "net.minecraft.commands.arguments.selector.EntitySelectorParser",
                "net.minecraft.commands.arguments.item.ItemInput",
                "net.minecraft.commands.arguments.item.ItemArgument",
                "net.minecraft.commands.arguments.blocks.BlockInput",
                "net.minecraft.commands.arguments.blocks.BlockStateArgument",
                "net.minecraft.commands.suggestions.SuggestionContext",
                "net.minecraft.commands.suggestions.CustomSuggestion",
                "net.minecraft.commands.suggestions.SerializableCustomSuggestion",
                "net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion",
                "net.minecraft.commands.suggestions.AskServer",
                "net.minecraft.commands.suggestions.SuggestLiteralString",
                "net.minecraft.commands.suggestions.SerializableSuggestionTypes",
                "net.minecraft.network.protocol.game.ClientboundCommandsPacket",
                "net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket",
                "net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket",
                "net.minecraft.client.multiplayer.ClientSuggestionContext",
                "net.minecraft.client.gui.components.CommandSuggestions",
                "net.neoforged.neoforge.client.ClientCommandSourceStack",
                "net.neoforged.neoforge.client.ClientCommandHandler",
                "net.neoforged.neoforge.client.event.RegisterClientCommandsEvent",
                "net.neoforged.neoforge.event.RegisterCommandsEvent",
                "net.neoforged.neoforge.server.command.CommandHelper",
                "net.neoforged.neoforge.server.console.ConsoleCommandCompleter",
                "net.minecraft.server.commands.EffectCommands",
                "net.minecraft.server.commands.EnchantCommand",
                "net.minecraft.server.commands.GameModeCommand",
                "net.minecraft.server.commands.GiveCommand",
                "net.minecraft.server.commands.HelpCommand",
                "net.minecraft.server.commands.KillCommand",
                "net.minecraft.server.commands.SetBlockCommand",
                "net.minecraft.server.commands.SummonCommand",
                "net.minecraft.server.commands.TeleportCommand",
                "net.minecraft.server.commands.TimeCommand"));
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
                "net.neoforged.neoforge.common.data.RecipeOutputWrapper",
                "net.neoforged.neoforge.common.data.RecipeContextBuilder",
                "net.neoforged.neoforge.common.data.ScopedRecipeOutput",
                "net.neoforged.neoforge.common.data.ConditionalOutput",
                "net.neoforged.neoforge.common.data.DataMapProvider",
                "net.neoforged.neoforge.common.data.ModifierData",
                "net.neoforged.neoforge.common.data.GlobalLootModifierProvider",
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
        add(owners, "conditional-mixin", true, Set.of(
                "me.fallenbreath.conditionalmixin.ConditionalMixinMod",
                "me.fallenbreath.conditionalmixin.api.annotation.Condition",
                "me.fallenbreath.conditionalmixin.api.annotation.Restriction",
                "me.fallenbreath.conditionalmixin.api.checker.RestrictionChecker",
                "me.fallenbreath.conditionalmixin.api.checker.RestrictionCheckers",
                "me.fallenbreath.conditionalmixin.api.mixin.AnnotationCleaner",
                "me.fallenbreath.conditionalmixin.api.mixin.ConditionTester",
                "me.fallenbreath.conditionalmixin.api.mixin.RestrictionCheckFailureCallback",
                "me.fallenbreath.conditionalmixin.api.mixin.RestrictiveMixinConfigPlugin",
                "me.fallenbreath.conditionalmixin.api.util.VersionChecker",
                "me.fallenbreath.conditionalmixin.impl.AnnotationCleanerImpl",
                "me.fallenbreath.conditionalmixin.impl.MemorizedRestrictionChecker",
                "me.fallenbreath.conditionalmixin.impl.SimpleRestrictionChecker"));
        add(owners, "mixinextras", false, MixinExtrasExports.KNOT);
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
