package net.neoforged.neoforge.registries;

import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import org.moddedmite.fishloader.builtin.highway.api.SharedRegistries;
import net.neoforged.neoforge.registries.holdersets.*;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.crafting.FluidIngredientType;

/** Shared by the game registration lifecycle and the standalone data entrypoint. */
public final class NeoForgeRegistries {
    private NeoForgeRegistries() {}
    public static final Registry<MapCodec<? extends BiomeModifier>> BIOME_MODIFIER_SERIALIZERS =
            new MappedRegistry<>(Keys.BIOME_MODIFIER_SERIALIZERS);
    public static final Registry<MapCodec<? extends StructureModifier>> STRUCTURE_MODIFIER_SERIALIZERS =
            new MappedRegistry<>(Keys.STRUCTURE_MODIFIER_SERIALIZERS);
    public static final Registry<IngredientType<?>> INGREDIENT_TYPES = new MappedRegistry<>(Keys.INGREDIENT_TYPES);

    public static final Registry<FluidIngredientType<?>> FLUID_INGREDIENT_TYPES = new MappedRegistry<>(Keys.FLUID_INGREDIENT_TYPES);

    public static final class Keys {
        public static final ResourceKey<Registry<FluidIngredientType<?>>> FLUID_INGREDIENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:fluid_ingredient_type"));
        private Keys() {}
        public static final ResourceKey<Registry<MapCodec<? extends BiomeModifier>>> BIOME_MODIFIER_SERIALIZERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:biome_modifier_serializers"));
        public static final ResourceKey<Registry<BiomeModifier>> BIOME_MODIFIERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:biome_modifier"));
        public static final ResourceKey<Registry<MapCodec<? extends StructureModifier>>> STRUCTURE_MODIFIER_SERIALIZERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:structure_modifier_serializers"));
        public static final ResourceKey<Registry<StructureModifier>> STRUCTURE_MODIFIERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:structure_modifier"));
        public static final ResourceKey<Registry<HolderSetType>> HOLDER_SET_TYPES =
                SharedRegistries.HOLDER_SET_TYPES_KEY;
        public static final ResourceKey<Registry<IngredientType<?>>> INGREDIENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:ingredient_serializer"));
        public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES =
                SharedRegistries.ATTACHMENT_TYPES_KEY;
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_CODECS =
                SharedRegistries.CONDITION_SERIALIZERS_KEY;
        public static final ResourceKey<Registry<MapCodec<? extends IGlobalLootModifier>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:global_loot_modifier_serializers"));
    }

    public static final Registry<HolderSetType> HOLDER_SET_TYPES = SharedRegistries.HOLDER_SET_TYPES;
    public static final Registry<AttachmentType<?>> ATTACHMENT_TYPES = SharedRegistries.ATTACHMENT_TYPES;
    public static final Registry<MapCodec<? extends ICondition>> CONDITION_SERIALIZERS = SharedRegistries.CONDITION_SERIALIZERS;
    public static final Registry<MapCodec<? extends IGlobalLootModifier>> GLOBAL_LOOT_MODIFIER_SERIALIZERS =
            new MappedRegistry<>(Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
}
