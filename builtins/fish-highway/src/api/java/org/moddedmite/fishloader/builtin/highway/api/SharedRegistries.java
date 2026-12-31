package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.registries.holdersets.*;

/** Registries used by codecs and attachment holders before game classes are available. */
public final class SharedRegistries {
    private SharedRegistries() {}

    public static final ResourceKey<Registry<HolderSetType>> HOLDER_SET_TYPES_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:holder_set_type"));
    public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:attachment_types"));
    public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_SERIALIZERS_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:condition_codecs"));

    public static final Registry<HolderSetType> HOLDER_SET_TYPES =
            new MappedRegistry<HolderSetType>(HOLDER_SET_TYPES_KEY, java.util.Set.of(), Integer.MAX_VALUE, true, false) {};
    static {
        Registry.register(HOLDER_SET_TYPES, "neoforge:any", new AnyHolderSet.Type());
        Registry.register(HOLDER_SET_TYPES, "neoforge:and", new AndHolderSet.Type());
        Registry.register(HOLDER_SET_TYPES, "neoforge:or", new OrHolderSet.Type());
        Registry.register(HOLDER_SET_TYPES, "neoforge:not", new NotHolderSet.Type());
    }

    public static final Registry<AttachmentType<?>> ATTACHMENT_TYPES = new MappedRegistry<>(ATTACHMENT_TYPES_KEY);
    public static final Registry<MapCodec<? extends ICondition>> CONDITION_SERIALIZERS = createConditionRegistry();

    private static Registry<MapCodec<? extends ICondition>> createConditionRegistry() {
        var types = new MappedRegistry<MapCodec<? extends ICondition>>(CONDITION_SERIALIZERS_KEY);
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
