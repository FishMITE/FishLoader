package net.neoforged.neoforge.registries;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.*;

import net.neoforged.neoforge.attachment.AttachmentType;
import java.util.Map;
import net.neoforged.neoforge.registries.holdersets.*;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.crafting.FluidIngredientType;

/** Shared by the game registration lifecycle and the standalone data entrypoint. */
public final class NeoForgeRegistries {
    private NeoForgeRegistries() {}
    public static final Registry<IngredientType<?>> INGREDIENT_TYPES = new MappedRegistry<>(Keys.INGREDIENT_TYPES);

    public static final Registry<FluidIngredientType<?>> FLUID_INGREDIENT_TYPES = new MappedRegistry<>(Keys.FLUID_INGREDIENT_TYPES);

    public static final class Keys {
        public static final ResourceKey<Registry<FluidIngredientType<?>>> FLUID_INGREDIENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:fluid_ingredient_type"));
        private Keys() {}
        public static final ResourceKey<Registry<HolderSetType>> HOLDER_SET_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:holder_set_type"));
        public static final ResourceKey<Registry<IngredientType<?>>> INGREDIENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:ingredient_serializer"));
        public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("fish:attachment_types"));
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_CODECS =
                ResourceKey.createRegistryKey(Identifier.parse("fish:condition_codecs"));
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_SERIALIZERS = CONDITION_CODECS;
        public static final ResourceKey<Registry<MapCodec<?>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:global_loot_modifier_serializers"));
    }

    public static final Registry<HolderSetType> HOLDER_SET_TYPES =
            new MappedRegistry<HolderSetType>(Keys.HOLDER_SET_TYPES, java.util.Set.of(), null, Integer.MAX_VALUE, true, false) {};
    static {
        Registry.register(HOLDER_SET_TYPES, "neoforge:and", AndHolderSet.TYPE);
        Registry.register(HOLDER_SET_TYPES, "neoforge:or", OrHolderSet.TYPE);
        Registry.register(HOLDER_SET_TYPES, "neoforge:not", NotHolderSet.TYPE);
        Registry.register(HOLDER_SET_TYPES, "neoforge:any", AnyHolderSet.TYPE);
    }

    public static final Registry<AttachmentType<?>> ATTACHMENT_TYPES = new MappedRegistry<>(Keys.ATTACHMENT_TYPES);
    public static final Registry<MapCodec<?>> GLOBAL_LOOT_MODIFIER_SERIALIZERS =
            new MappedRegistry<>(Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
    public static final Registry<MapCodec<? extends ICondition>> CONDITION_SERIALIZERS = createConditionRegistry();

    public static Registry<MapCodec<? extends ICondition>> createConditionRegistry() {
        var types = new MappedRegistry<>(Keys.CONDITION_CODECS) {
            private boolean bound;
            @Override public Registry<MapCodec<? extends ICondition>> freeze() {
                super.freeze();
                if (!bound) {
                    bindTags(Map.of());
                    bound = true;
                }
                return this;
            }
        };
        Registry.register(types, "fish:always", AlwaysCondition.CODEC);
        Registry.register(types, "fish:never", NeverCondition.CODEC);
        Registry.register(types, "fish:mod_loaded", ModLoadedCondition.CODEC);
        Registry.register(types, "fish:registered", RegisteredCondition.CODEC);
        Registry.register(types, "fish:tag_empty", TagEmptyCondition.CODEC);
        Registry.register(types, "fish:and", AndCondition.CODEC);
        Registry.register(types, "fish:or", OrCondition.CODEC);
        Registry.register(types, "fish:not", NotCondition.CODEC);
        return types;
    }
}
