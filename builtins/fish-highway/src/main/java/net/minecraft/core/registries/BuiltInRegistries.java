package net.minecraft.core.registries;

import net.minecraft.core.component.predicates.DataComponentPredicate;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.WorkbenchTier;

import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayTags;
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
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;

/** MITE constructors have already assigned a slot before Registry.register receives the object. */
import net.minecraft.core.particles.ParticleType;

public final class BuiltInRegistries {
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
    public static final Registry<MapCodec<? extends EnchantmentCondition>> ENCHANTMENT_CONDITION_TYPE =
            new GameRegistry<>(Registries.ENCHANTMENT_CONDITION_TYPE) {};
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
            super(key);
        }

        @Override public boolean doesSync() {
            var key = key();
            return key.equals(Registries.BLOCK) || key.equals(Registries.ITEM) || key.equals(Registries.ENTITY_TYPE)
                    || key.equals(Registries.CUSTOM_STAT) || key.equals(Registries.FLUID) || key.equals(Registries.POTION)
                    || key.equals(Registries.ENCHANTMENT) || key.equals(Registries.CURSE);
        }

        private Runnable prepareTags(HighwayTags.Startup startup) {
            var definitions = startup.load(this);
            return () -> bindTags(definitions);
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
                @Override public void register(ResourceKey<DataComponentPredicate.Type<?>> key, DataComponentPredicate.Type<?> value) {
                    if (value instanceof DataComponentPredicate.NamedType<?> named && !named.id().equals(key.identifier()))
                        throw new IllegalArgumentException("Predicate name differs from registration: " + named.id());
                    super.register(key, value);
                }
            };
    public static final Registry<DataComponentType<?>> DATA_COMPONENT_TYPE =
            new GameRegistry<>(Registries.DATA_COMPONENT_TYPE) {
                @Override public void register(ResourceKey<DataComponentType<?>> key, DataComponentType<?> value) {
                    if (value.declaredId() != null && !value.declaredId().equals(key.identifier()))
                        throw new IllegalArgumentException("Component name differs from registration: " + value.declaredId());
                    super.register(key, value);
                }
            };

    public static final Registry<Block> BLOCK = new GameRegistry<>(Registries.BLOCK) {
        @Override
        public void validateWrite(ResourceKey<Block> name) {
            super.validateWrite(name);
            if (BlockSerialization.AIR.equals(name.identifier().toString())) {
                throw new IllegalArgumentException("minecraft:air is reserved for the empty block slot");
            }
        }

        @Override
        protected int idForRegistration(Block block) {
            int id = block.blockID;
            // Air is a null slot.
            if (id <= 0 || id >= RuntimeSlots.BLOCK_LIMIT || id >= Block.blocksList.length || Block.blocksList[id] != block) {
                throw new IllegalArgumentException("Not the registered MITE block in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<Fluid> FLUID = new GameRegistry<>(Registries.FLUID) {};

    public static final Registry<Item> ITEM = new GameRegistry<>(Registries.ITEM) {
        @Override
        protected int idForRegistration(Item item) {
            int id = item.itemID;
            if (id < 0 || id >= RuntimeSlots.ITEM_LIMIT || id >= Item.itemsList.length || Item.itemsList[id] != item) {
                throw new IllegalArgumentException("Not the registered MITE item in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<EntityType<?>> ENTITY_TYPE = new GameRegistry<>(Registries.ENTITY_TYPE) {
        @Override
        protected int idForRegistration(EntityType<?> type) {
            int id = EntityBindings.runtimeId(type);
            return id < 0 ? super.idForRegistration(type) : id;
        }

        @Override
        public void register(ResourceKey<EntityType<?>> name, EntityType<?> value) {
            if (!name.equals(value.key())) throw new IllegalArgumentException("Expected " + value.key() + ", got " + name);
            if (value.implementation() != null) {
                validateWrite(name);
                EntityBindings.validate(value);
            }
            super.register(name, value);
            if (value.implementation() != null) EntityBindings.bind(value);
        }
    };

    public static final Registry<BlockEntityType<?>> BLOCK_ENTITY_TYPE = new GameRegistry<>(Registries.BLOCK_ENTITY_TYPE) {
        @Override
        public void register(ResourceKey<BlockEntityType<?>> name, BlockEntityType<?> value) {
            if (!name.equals(value.key())) throw new IllegalArgumentException("Expected " + value.key() + ", got " + name);
            if (value.implementation() != null) {
                validateWrite(name);
                EntityBindings.validate(value);
            }
            super.register(name, value);
            if (value.implementation() != null) EntityBindings.bind(value);
        }
    };

    public static final Registry<Potion> POTION = new GameRegistry<>(Registries.POTION) {
        @Override
        protected int idForRegistration(Potion potion) {
            int id = potion.getId();
            if (id < 0 || id >= Potion.potionTypes.length || Potion.potionTypes[id] != potion) {
                throw new IllegalArgumentException("Not the registered MITE potion in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<Enchantment> ENCHANTMENT = new GameRegistry<>(Registries.ENCHANTMENT) {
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
        RegistryBootstrap.initialize(BLOCK, ITEM);
        net.minecraft.core.HolderLookup.Provider.bindBuiltins(() -> net.minecraft.core.HolderLookup.Provider.create(
                MATERIAL, BLOCK, ITEM, ENTITY_TYPE, BLOCK_ENTITY_TYPE, POTION, ENCHANTMENT, CURSE, DATA_COMPONENT_TYPE, DATA_COMPONENT_PREDICATE_TYPE, FLUID
        ));
    }

    /** Class initialization performs the binding on first use, including direct field access. */
    public static void bootStrap() {}

    public static void bindStartupTags(HighwayTags.Startup startup) {
        if (!RegistryBootstrap.freezing()) throw new IllegalStateException("Not freezing registries");
        var bindings = java.util.List.<Registry<?>>of(MATERIAL, BLOCK, BLOCK_ENTITY_TYPE, CURSE, DATA_COMPONENT_TYPE, DATA_COMPONENT_PREDICATE_TYPE, ENCHANTMENT, ENTITY_TYPE, ITEM, POTION, FLUID)
                .stream().map(table -> ((GameRegistry<?>) table).prepareTags(startup)).toList();
        bindings.forEach(Runnable::run);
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
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Carver>> CARVER_TYPE =
            new GameRegistry<>(Registries.CARVER_TYPE) {};
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.feature.FeatureTypes.Definition<net.minecraft.world.level.block.state.BlockState>>> FEATURE_TYPE =
            new GameRegistry<>(Registries.FEATURE_TYPE) {};
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifierTypes.Definition<net.minecraft.world.level.block.state.BlockState>>> PLACEMENT_MODIFIER_TYPE =
            new GameRegistry<>(Registries.PLACEMENT_MODIFIER_TYPE) {};
    public static final Registry<MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes.Definition<net.minecraft.world.level.block.state.BlockState>>> STRUCTURE_PROCESSOR =
            new GameRegistry<>(Registries.STRUCTURE_PROCESSOR) {};
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Placement>> STRUCTURE_PLACEMENT =
            new GameRegistry<>(Registries.STRUCTURE_PLACEMENT) {};
    public static final Registry<MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes.Generator<net.minecraft.world.level.block.state.BlockState>>> CHUNK_GENERATOR =
            new GameRegistry<>(Registries.CHUNK_GENERATOR) {};
}
