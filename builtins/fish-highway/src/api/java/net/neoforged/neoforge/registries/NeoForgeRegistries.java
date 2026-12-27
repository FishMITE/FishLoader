package net.neoforged.neoforge.registries;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.*;

import net.neoforged.neoforge.attachment.AttachmentType;
import java.util.Map;
import net.neoforged.neoforge.common.crafting.IngredientType;

/** Shared by the game registration lifecycle and the standalone data entrypoint. */
public final class NeoForgeRegistries {
    private NeoForgeRegistries() {}
    public static final Registry<IngredientType<?>> INGREDIENT_TYPES = new MappedRegistry<>(Keys.INGREDIENT_TYPES);

    public static final class Keys {
        private Keys() {}
        public static final ResourceKey<Registry<IngredientType<?>>> INGREDIENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:ingredient_serializer"));
        public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:attachment_types"));
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_CODECS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:condition_codecs"));
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_SERIALIZERS = CONDITION_CODECS;
    }

    public static final Registry<AttachmentType<?>> ATTACHMENT_TYPES = new MappedRegistry<>(Keys.ATTACHMENT_TYPES);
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
        Registry.register(types, "neoforge:always", AlwaysCondition.CODEC);
        Registry.register(types, "neoforge:never", NeverCondition.CODEC);
        Registry.register(types, "neoforge:mod_loaded", ModLoadedCondition.CODEC);
        Registry.register(types, "neoforge:registered", RegisteredCondition.CODEC);
        Registry.register(types, "neoforge:tag_empty", TagEmptyCondition.CODEC);
        Registry.register(types, "neoforge:and", AndCondition.CODEC);
        Registry.register(types, "neoforge:or", OrCondition.CODEC);
        Registry.register(types, "neoforge:not", NotCondition.CODEC);
        return types;
    }
}
