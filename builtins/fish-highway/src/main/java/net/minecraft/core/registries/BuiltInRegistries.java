package net.minecraft.core.registries;

import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypeRegistries;

import net.minecraft.core.component.predicates.DataComponentPredicate;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.WorkbenchTier;

import org.moddedmite.fishloader.builtin.highway.game.resources.StartupTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.Curse;
import net.minecraft.Material;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import net.minecraft.core.DefaultedMappedRegistry;
import net.minecraft.core.DefaultedRegistry;

/** MITE constructors have already assigned a slot before Registry.register receives the object. */
import net.minecraft.core.particles.ParticleType;

public final class BuiltInRegistries {
    public static final DataComponentInitializers DATA_COMPONENT_INITIALIZERS = new DataComponentInitializers();
    public static final Registry<net.minecraft.world.attribute.EnvironmentAttribute<?>> ENVIRONMENT_ATTRIBUTE = new GameRegistry<>(Registries.ENVIRONMENT_ATTRIBUTE) {};
    public static final Registry<net.minecraft.world.attribute.AttributeType<?>> ATTRIBUTE_TYPE = new GameRegistry<>(Registries.ATTRIBUTE_TYPE) {};
    public static final Registry<net.minecraft.world.entity.ai.village.poi.PoiType> POINT_OF_INTEREST_TYPE = new GameRegistry<>(Registries.POINT_OF_INTEREST_TYPE) {};
    public static final Registry<DataComponentType<?>> ENCHANTMENT_EFFECT_COMPONENT_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_EFFECT_COMPONENT_TYPE) {};
    public static final Registry<MapCodec<? extends LevelBasedValue>> ENCHANTMENT_LEVEL_BASED_VALUE_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE) {};
    public static final Registry<MapCodec<? extends EnchantmentValueEffect>> ENCHANTMENT_VALUE_EFFECT_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_VALUE_EFFECT_TYPE) {};
    public static final Registry<MapCodec<? extends EnchantmentEntityEffect>> ENCHANTMENT_ENTITY_EFFECT_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_ENTITY_EFFECT_TYPE) {};
    public static final Registry<MapCodec<? extends EnchantmentLocationBasedEffect>> ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE) {};
    public static final Registry<MapCodec<? extends EnchantmentProvider>> ENCHANTMENT_PROVIDER_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_PROVIDER_TYPE) {};
    public static final Registry<net.minecraft.world.entity.schedule.Activity> ACTIVITY = new GameRegistry<>(Registries.ACTIVITY) {};
    public static final Registry<net.minecraft.world.entity.ai.sensing.SensorType<?>> SENSOR_TYPE = new GameRegistry<>(Registries.SENSOR_TYPE) {};
    public static final Registry<net.minecraft.world.entity.ai.memory.MemoryModuleType<?>> MEMORY_MODULE_TYPE = new GameRegistry<>(Registries.MEMORY_MODULE_TYPE) {};
    public static final Registry<WorkbenchTier> WORKBENCH_TIER =
            new GameRegistry<>(Registries.WORKBENCH_TIER) {};
    public static final Registry<CreativeModeTab> CREATIVE_MODE_TAB = new GameRegistry<>(Registries.CREATIVE_MODE_TAB) {};
    public static final Registry<net.minecraft.Attribute> ATTRIBUTE = new GameRegistry<>(Registries.ATTRIBUTE) {};
    public static final Registry<net.minecraft.world.inventory.MenuType<?>> MENU =
            new GameRegistry<>(Registries.MENU) {};
    public static final Registry<net.minecraft.world.item.crafting.RecipeType<?>> RECIPE_TYPE =
            new GameRegistry<>(Registries.RECIPE_TYPE) {};

    public static final Registry<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZER =
            new GameRegistry<>(Registries.RECIPE_SERIALIZER) {};
    public static final Registry<net.minecraft.sounds.SoundEvent> SOUND_EVENT =
            new GameRegistry<>(Registries.SOUND_EVENT) {};
    public static final Registry<net.minecraft.resources.Identifier> CUSTOM_STAT =
            new GameRegistry<>(Registries.CUSTOM_STAT);

    public static final Registry<net.minecraft.world.level.storage.loot.entries.LootPoolEntryType> LOOT_POOL_ENTRY_TYPE =
            net.minecraft.world.level.storage.loot.LootRegistries.POOL_ENTRY_TYPE;
    public static final Registry<net.minecraft.world.level.storage.loot.predicates.LootItemConditionType> LOOT_CONDITION_TYPE =
            net.minecraft.world.level.storage.loot.LootRegistries.CONDITION_TYPE;
    public static final Registry<net.minecraft.world.level.storage.loot.functions.LootItemFunctionType<?>> LOOT_FUNCTION_TYPE =
            net.minecraft.world.level.storage.loot.LootRegistries.FUNCTION_TYPE;
    public static final Registry<net.minecraft.world.level.storage.loot.providers.number.LootNumberProviderType> LOOT_NUMBER_PROVIDER_TYPE =
            net.minecraft.world.level.storage.loot.LootRegistries.NUMBER_PROVIDER_TYPE;
    public static final Registry<net.minecraft.commands.arguments.SerializableArgument.Type<?>> COMMAND_ARGUMENT_TYPE =
            net.minecraft.commands.arguments.SerializableArgumentTypes.REGISTRY;
    public static final Registry<net.minecraft.commands.suggestions.SerializableCustomSuggestion.Type<?>> COMMAND_SUGGESTION_TYPE =
            net.minecraft.commands.suggestions.SerializableSuggestionTypes.REGISTRY;
    public static final Registry<com.mojang.serialization.MapCodec<? extends net.minecraft.server.permissions.Permission>> PERMISSION_TYPE =
            net.minecraft.server.permissions.PermissionTypes.REGISTRY;
    public static final Registry<com.mojang.serialization.MapCodec<? extends net.minecraft.server.permissions.PermissionCheck>> PERMISSION_CHECK_TYPE =
            net.minecraft.server.permissions.PermissionCheckTypes.REGISTRY;

    private static class GameRegistry<T> extends MappedRegistry<T> {
        GameRegistry(ResourceKey<? extends Registry<T>> key) {
            super(key, com.mojang.serialization.Lifecycle.stable(), false);
        }

        @Override public boolean doesSync() {
            var key = key();
            return key.equals(Registries.ENTITY_TYPE)
                    || key.equals(Registries.CUSTOM_STAT) || key.equals(Registries.FLUID) || key.equals(Registries.MOB_EFFECT) || key.equals(Registries.POTION)
                    || key.equals(Registries.NATIVE_ENCHANTMENT) || key.equals(Registries.CURSE);
        }

        @Override
        public void validateWrite(ResourceKey<T> name) {
            RegistryBootstrap.checkWritable();
            super.validateWrite(name);
        }

        @Override
        public Registry<T> freeze() {
            if (!RegistryBootstrap.freezing() && !isFrozen()) {
                throw new IllegalStateException("Only the loader may freeze built-in registries together");
            }
            return super.freeze();
        }
    }

    public static final Registry<DataComponentPredicate.Type<?>> DATA_COMPONENT_PREDICATE_TYPE =
            new GameRegistry<>(Registries.DATA_COMPONENT_PREDICATE_TYPE) {
                @Override public net.minecraft.core.Holder.Reference<DataComponentPredicate.Type<?>> register(ResourceKey<DataComponentPredicate.Type<?>> key, DataComponentPredicate.Type<?> value, net.minecraft.core.RegistrationInfo info) {
                    if (value instanceof DataComponentPredicate.NamedType<?> named && !named.id().equals(key.identifier()))
                        throw new IllegalArgumentException("Predicate name differs from registration: " + named.id());
                    return super.register(key, value, info);
                }
            };
    public static final Registry<DataComponentType<?>> DATA_COMPONENT_TYPE =
            new GameRegistry<>(Registries.DATA_COMPONENT_TYPE) {
                @Override public net.minecraft.core.Holder.Reference<DataComponentType<?>> register(ResourceKey<DataComponentType<?>> key, DataComponentType<?> value, net.minecraft.core.RegistrationInfo info) {
                    if (value.declaredId() != null && !value.declaredId().equals(key.identifier()))
                        throw new IllegalArgumentException("Component name differs from registration: " + value.declaredId());
                    return super.register(key, value, info);
                }
            };

    private static class DefaultedGameRegistry<T> extends DefaultedMappedRegistry<T> {
        DefaultedGameRegistry(String defaultKey, ResourceKey<? extends Registry<T>> key, boolean intrusive) {
            super(defaultKey, key, com.mojang.serialization.Lifecycle.stable(), intrusive);
        }

        @Override public boolean doesSync() { return true; }

        @Override public void validateWrite(ResourceKey<T> name) {
            RegistryBootstrap.checkWritable();
            super.validateWrite(name);
        }

        @Override public Registry<T> freeze() {
            if (!RegistryBootstrap.freezing() && !isFrozen())
                throw new IllegalStateException("Only the loader may freeze built-in registries together");
            return super.freeze();
        }
    }

    public static final DefaultedRegistry<Block> BLOCK = new DefaultedGameRegistry<>("minecraft:air", Registries.BLOCK, true) {
        @Override
        protected int idForRegistration(Block block) {
            int id = block.blockID;
            if (id == 0 && block == net.minecraft.Blocks.AIR && Block.blocksList[0] == null) return 0;
            if (id <= 0 || id >= RuntimeSlots.BLOCK_LIMIT || id >= Block.blocksList.length || Block.blocksList[id] != block) {
                throw new IllegalArgumentException("Not the registered MITE block in slot " + id);
            }
            return id;
        }
    };

    public static final DefaultedRegistry<Fluid> FLUID = new DefaultedGameRegistry<>("minecraft:empty", Registries.FLUID, false) {};

    public static final DefaultedRegistry<Item> ITEM = new DefaultedGameRegistry<>("minecraft:air", Registries.ITEM, true) {
        @Override
        protected int idForRegistration(Item item) {
            int id = item.itemID;
            if (id == 0 && item == net.minecraft.Items.AIR && Item.itemsList[0] == null) return 0;
            if (id <= 0 || id >= RuntimeSlots.ITEM_LIMIT || id >= Item.itemsList.length || Item.itemsList[id] != item) {
                throw new IllegalArgumentException("Not the registered MITE item in slot " + id);
            }
            return id;
        }
    };

    public static final DefaultedRegistry<EntityType<?>> ENTITY_TYPE = new DefaultedGameRegistry<>("minecraft:pig", Registries.ENTITY_TYPE, false) {
        @Override
        protected int idForRegistration(EntityType<?> type) {
            int id = EntityBindings.runtimeId(type);
            return id < 0 ? super.idForRegistration(type) : id;
        }

        @Override
        public net.minecraft.core.Holder.Reference<EntityType<?>> register(ResourceKey<EntityType<?>> name, EntityType<?> value, net.minecraft.core.RegistrationInfo info) {
            if (!name.equals(value.key())) throw new IllegalArgumentException("Expected " + value.key() + ", got " + name);
            if (value.implementation() != null) {
                validateWrite(name);
                EntityBindings.validate(value);
            }
            var holder = super.register(name, value, info);
            if (value.implementation() != null) EntityBindings.bind(value);
            return holder;
        }
    };

    public static final Registry<BlockEntityType<?>> BLOCK_ENTITY_TYPE = new GameRegistry<>(Registries.BLOCK_ENTITY_TYPE) {
        @Override
        public net.minecraft.core.Holder.Reference<BlockEntityType<?>> register(ResourceKey<BlockEntityType<?>> name, BlockEntityType<?> value, net.minecraft.core.RegistrationInfo info) {
            if (!name.equals(value.key())) throw new IllegalArgumentException("Expected " + value.key() + ", got " + name);
            if (value.implementation() != null) {
                validateWrite(name);
                EntityBindings.validate(value);
            }
            var holder = super.register(name, value, info);
            if (value.implementation() != null) EntityBindings.bind(value);
            return holder;
        }
    };

    public static final Registry<net.minecraft.world.item.alchemy.Potion> POTION = new GameRegistry<>(Registries.POTION) {};

    public static final Registry<Potion> MOB_EFFECT = new GameRegistry<>(Registries.MOB_EFFECT) {
        @Override
        protected int idForRegistration(Potion potion) {
            int id = potion.getId();
            if (id < 0 || id >= Potion.potionTypes.length || Potion.potionTypes[id] != potion) {
                throw new IllegalArgumentException("Not the registered MITE potion in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<Enchantment> NATIVE_ENCHANTMENT = new GameRegistry<>(Registries.NATIVE_ENCHANTMENT) {
        @Override
        protected int idForRegistration(Enchantment enchantment) {
            int id = enchantment.effectId;
            if (id < 0 || id >= Enchantment.enchantmentsList.length || Enchantment.enchantmentsList[id] != enchantment) {
                throw new IllegalArgumentException("Not the registered MITE enchantment in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<Material> MATERIAL = new GameRegistry<>(Registries.MATERIAL) {
        @Override
        protected int idForRegistration(Material material) {
            for (int id = 0; id < Material.num_materials; id++) {
                if (Material.materials[id] == material) return id;
            }
            throw new IllegalArgumentException("Not a constructed MITE material: " + material);
        }
    };

    public static final Registry<Curse> CURSE = new GameRegistry<>(Registries.CURSE) {
        @Override
        protected int idForRegistration(Curse curse) {
            int id = curse.id;
            if (id <= 0 || id >= Curse.cursesList.length || Curse.cursesList[id] != curse) {
                throw new IllegalArgumentException("Not the registered MITE curse in slot " + id);
            }
            return id;
        }
    };

    static {
        RegistryBootstrap.attach(BLOCK, ITEM);
    }

    // Block constructors need the table before Block.<clinit> finishes populating its fields.
    public static synchronized void bootStrap() {
        RegistryBootstrap.initialize(BLOCK, ITEM);
    }

    public static void freeze() {
        RegistryBootstrap.finish();
    }

    public static boolean isFrozen() {
        return RegistryBootstrap.frozen();
    }

    private BuiltInRegistries() {}
    public static final Registry<ParticleType<?>> PARTICLE_TYPE = new GameRegistry<>(Registries.PARTICLE_TYPE) {};

    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.densityfunction.DensitySampler>> DENSITY_FUNCTION_TYPE =
            new GameRegistry<>(Registries.DENSITY_FUNCTION_TYPE) {};
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary.Definition>> BIOME_SOURCE =
            new GameRegistry<>(Registries.BIOME_SOURCE) {};
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.material.condition.MaterialCondition>> MATERIAL_CONDITION_TYPE =
            new GameRegistry<>(Registries.MATERIAL_CONDITION_TYPE) {};
    public static final Registry<MapCodec<? extends net.minecraft.util.valueproviders.FloatProvider>> FLOAT_PROVIDER_TYPE =
            WorldgenTypeRegistries.FLOAT_PROVIDER_TYPE;
    public static final Registry<net.minecraft.world.level.levelgen.heightproviders.HeightProviderType<?>> HEIGHT_PROVIDER_TYPE =
            net.minecraft.world.level.levelgen.heightproviders.HeightProviderType.REGISTRY;
    public static final Registry<MapCodec<? extends net.minecraft.util.valueproviders.IntProvider>> INT_PROVIDER_TYPE =
            WorldgenTypeRegistries.INT_PROVIDER_TYPE;
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.carver.WorldCarver>> CARVER_TYPE =
            WorldgenTypeRegistries.CARVER_TYPE;
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.feature.FeatureTypes.Definition<net.minecraft.world.level.block.state.BlockState>>> FEATURE_TYPE =
            new GameRegistry<>(Registries.FEATURE_TYPE) {};
    public static final Registry<BlockPredicateType<?>> BLOCK_PREDICATE_TYPE = new MappedRegistry<>(Registries.BLOCK_PREDICATE_TYPE);
    public static final Registry<MapCodec<? extends BlockStateProvider>> BLOCK_STATE_PROVIDER_TYPE = blockStateProviders();

    private static Registry<MapCodec<? extends BlockStateProvider>> blockStateProviders() {
        var registry = new MappedRegistry<>(Registries.BLOCK_STATE_PROVIDER_TYPE);
        net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderTypes.bootstrap(registry);
        return registry;
    }

    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifier>> PLACEMENT_MODIFIER_TYPE =
            WorldgenTypeRegistries.PLACEMENT_MODIFIER_TYPE;
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes.Definition<net.minecraft.world.level.block.state.BlockState>>> STRUCTURE_PROCESSOR =
            new GameRegistry<>(Registries.STRUCTURE_PROCESSOR) {};
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Placement>> STRUCTURE_PLACEMENT =
            new GameRegistry<>(Registries.STRUCTURE_PLACEMENT) {};
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Generator<net.minecraft.world.level.block.state.BlockState>>> CHUNK_GENERATOR =
            new GameRegistry<>(Registries.CHUNK_GENERATOR) {};
}
