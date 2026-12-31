package net.minecraft.core.registries;

import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType;

import net.minecraft.core.component.predicates.DataComponentPredicate;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.WorkbenchTier;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.Enchantment;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.Curse;
import net.minecraft.Material;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Type keys only. Accessing these constants must not initialize the game arrays. */
import net.minecraft.core.particles.ParticleType;

public final class Registries {
    public static final ResourceKey<Registry<net.minecraft.world.item.component.CookingFuel.Constant<Integer>>> CONTEXT_INT_PROVIDER =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("context_int_provider"));
    public static final ResourceKey<Registry<net.minecraft.world.item.component.CookingFuel.Constant<Float>>> CONTEXT_FLOAT_PROVIDER =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("context_float_provider"));
    public static final ResourceKey<Registry<net.minecraft.world.level.biome.Biome>> BIOME =
            ResourceKey.createRegistryKey(Identifier.parse("worldgen/biome"));
    public static final ResourceKey<Registry<net.minecraft.world.level.dimension.DimensionType>> DIMENSION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("dimension_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.levelgen.structure.Structure>> STRUCTURE =
            ResourceKey.createRegistryKey(Identifier.parse("worldgen/structure"));
    public static final ResourceKey<Registry<net.minecraft.world.attribute.EnvironmentAttribute<?>>> ENVIRONMENT_ATTRIBUTE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("environment_attribute"));
    public static final ResourceKey<Registry<net.minecraft.world.attribute.AttributeType<?>>> ATTRIBUTE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("attribute_type"));
    public static final ResourceKey<Registry<net.minecraft.world.timeline.Timeline>> TIMELINE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("timeline"));
    public static final ResourceKey<Registry<net.minecraft.world.clock.WorldClock>> WORLD_CLOCK =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("world_clock"));
    public static final ResourceKey<Registry<net.minecraft.world.entity.ai.village.poi.PoiType>> POINT_OF_INTEREST_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("point_of_interest_type"));
    public static final ResourceKey<Registry<EnchantmentDefinition>> ENCHANTMENT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment"));
    public static final ResourceKey<Registry<DataComponentType<?>>> ENCHANTMENT_EFFECT_COMPONENT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_effect_component_type"));
    public static final ResourceKey<Registry<MapCodec<? extends LevelBasedValue>>> ENCHANTMENT_LEVEL_BASED_VALUE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_level_based_value_type"));
    public static final ResourceKey<Registry<MapCodec<? extends EnchantmentValueEffect>>> ENCHANTMENT_VALUE_EFFECT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_value_effect_type"));
    public static final ResourceKey<Registry<MapCodec<? extends EnchantmentEntityEffect>>> ENCHANTMENT_ENTITY_EFFECT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_entity_effect_type"));
    public static final ResourceKey<Registry<MapCodec<? extends EnchantmentLocationBasedEffect>>> ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_location_based_effect_type"));
    public static final ResourceKey<Registry<MapCodec<? extends EnchantmentProvider>>> ENCHANTMENT_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment_provider_type"));
    public static final ResourceKey<Registry<net.minecraft.world.entity.schedule.Activity>> ACTIVITY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("activity"));
    public static final ResourceKey<Registry<net.minecraft.world.entity.ai.sensing.SensorType<?>>> SENSOR_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("sensor_type"));
    public static final ResourceKey<Registry<net.minecraft.world.entity.ai.memory.MemoryModuleType<?>>> MEMORY_MODULE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("memory_module_type"));
    public static final ResourceKey<Registry<Material>> MATERIAL =
            ResourceKey.createRegistryKey(Identifier.parse("mite:material"));
    public static final ResourceKey<Registry<WorkbenchTier>> WORKBENCH_TIER =
            ResourceKey.createRegistryKey(Identifier.parse("mite:workbench_tier"));
    public static final ResourceKey<Registry<CreativeModeTab>> CREATIVE_MODE_TAB =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("creative_mode_tab"));
    public static final ResourceKey<Registry<Block>> BLOCK = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block"));
    public static final ResourceKey<Registry<Fluid>> FLUID = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("fluid"));
    public static final ResourceKey<Registry<Item>> ITEM = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item"));

    public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("entity_type"));

    public static final ResourceKey<Registry<BlockEntityType<?>>> BLOCK_ENTITY_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block_entity_type"));

    public static final ResourceKey<Registry<MobEffect>> MOB_EFFECT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("mob_effect"));
    public static final ResourceKey<Registry<net.minecraft.world.item.alchemy.Potion>> POTION =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("potion"));
    public static final ResourceKey<Registry<Enchantment>> NATIVE_ENCHANTMENT =
            ResourceKey.createRegistryKey(Identifier.parse("mite:native_enchantment"));
    public static final ResourceKey<Registry<Curse>> CURSE =
            ResourceKey.createRegistryKey(Identifier.parse("mite:curse"));

    public static final ResourceKey<Registry<DataComponentPredicate.Type<?>>> DATA_COMPONENT_PREDICATE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("data_component_predicate_type"));

    public static final ResourceKey<Registry<DataComponentType<?>>> DATA_COMPONENT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("data_component_type"));

    public static final ResourceKey<Registry<net.minecraft.world.inventory.MenuType<?>>> MENU =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:menu"));

    public static final ResourceKey<Registry<net.minecraft.world.item.crafting.Recipe<?>>> RECIPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("recipe"));
    public static final ResourceKey<Registry<net.minecraft.world.item.crafting.RecipePropertySet>> RECIPE_PROPERTY_SET =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:recipe_property_set"));

    public static final ResourceKey<Registry<net.minecraft.world.item.crafting.RecipeType<?>>> RECIPE_TYPE =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:recipe_type"));

    public static final ResourceKey<Registry<net.minecraft.world.item.crafting.RecipeSerializer<?>>> RECIPE_SERIALIZER =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:recipe_serializer"));

    public static final ResourceKey<Registry<net.minecraft.Attribute>> ATTRIBUTE =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:attribute"));
    public static final ResourceKey<Registry<net.minecraft.world.damagesource.DamageType>> DAMAGE_TYPE =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:damage_type"));
    public static final ResourceKey<Registry<net.minecraft.sounds.SoundEvent>> SOUND_EVENT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("sound_event"));
    public static final ResourceKey<Registry<Identifier>> CUSTOM_STAT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("custom_stat"));

    public static final ResourceKey<Registry<net.minecraft.advancements.triggers.CriterionTrigger<?>>> TRIGGER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("trigger_type"));
    public static final ResourceKey<Registry<net.minecraft.advancements.Advancement>> ADVANCEMENT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("advancement"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.LootTable>> LOOT_TABLE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("loot_table"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> PREDICATE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("predicate"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.functions.LootItemFunction>> ITEM_MODIFIER =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item_modifier"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.entries.LootPoolEntryType>> LOOT_POOL_ENTRY_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("loot_pool_entry_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.predicates.LootItemConditionType>> LOOT_CONDITION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("loot_condition_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.functions.LootItemFunctionType<?>>> LOOT_FUNCTION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("loot_function_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.storage.loot.providers.number.LootNumberProviderType>> LOOT_NUMBER_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("loot_number_provider_type"));
    public static final ResourceKey<Registry<net.minecraft.commands.arguments.SerializableArgument.Type<?>>> COMMAND_ARGUMENT_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("command_argument_type"));
    public static final ResourceKey<Registry<net.minecraft.commands.suggestions.SerializableCustomSuggestion.Type<?>>> COMMAND_SUGGESTION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("command_suggestion_type"));
    public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.minecraft.server.permissions.Permission>>> PERMISSION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("permission_type"));
    public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.minecraft.server.permissions.PermissionCheck>>> PERMISSION_CHECK_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("permission_check_type"));

    private Registries() {}
    public static final ResourceKey<Registry<ParticleType<?>>> PARTICLE_TYPE = ResourceKey.createRegistryKey(Identifier.parse("minecraft:particle_type"));

    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.densityfunction.DensitySampler>>> DENSITY_FUNCTION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/density_function_type"));
    public static final ResourceKey<Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary.Definition>>> BIOME_SOURCE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/biome_source"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.material.condition.MaterialCondition>>> MATERIAL_CONDITION_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/material_condition_type"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.util.valueproviders.FloatProvider>>> FLOAT_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("float_provider_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.levelgen.heightproviders.HeightProviderType<?>>> HEIGHT_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("height_provider_type"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.util.valueproviders.IntProvider>>> INT_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("int_provider_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.levelgen.carver.WorldCarver>> CARVER =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/carver"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.carver.WorldCarver>>> CARVER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/carver_type"));
    public static final ResourceKey<Registry<net.minecraft.world.level.levelgen.data.FeatureData>> FEATURE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/feature"));
    public static final ResourceKey<Registry<net.minecraft.world.level.levelgen.placement.PlacedFeature>> PLACED_FEATURE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/placed_feature"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.feature.FeatureTypes.Definition<net.minecraft.world.level.block.state.BlockState>>>> FEATURE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/feature_type"));
    public static final ResourceKey<Registry<BlockStateProvider>> BLOCK_STATE_PROVIDER =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/block_state_provider"));
    public static final ResourceKey<Registry<BlockPredicateType<?>>> BLOCK_PREDICATE_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block_predicate_type"));
    public static final ResourceKey<Registry<MapCodec<? extends BlockStateProvider>>> BLOCK_STATE_PROVIDER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/block_state_provider_type"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifier>>> PLACEMENT_MODIFIER_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("placement_modifier_type"));
    public static final ResourceKey<Registry<MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes.Definition<net.minecraft.world.level.block.state.BlockState>>>> STRUCTURE_PROCESSOR =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/structure_processor"));
    public static final ResourceKey<Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Placement>>> STRUCTURE_PLACEMENT =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/structure_placement"));
    public static final ResourceKey<Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Generator<net.minecraft.world.level.block.state.BlockState>>>> CHUNK_GENERATOR =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("worldgen/chunk_generator"));
    public static String elementsDirPath(ResourceKey<? extends Registry<?>> registryKey) {
        return net.minecraft.resources.FileToIdConverter.registry(registryKey).prefix();
    }

    public static String componentsDirPath(ResourceKey<? extends Registry<?>> key) {
        return "components/" + elementsDirPath(key);
    }

    public static String tagsDirPath(ResourceKey<? extends Registry<?>> registryKey) {
        return "tags/" + elementsDirPath(registryKey);
    }
}
