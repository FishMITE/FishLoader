package net.neoforged.neoforge.common.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.moddedmite.fishloader.builtin.highway.api.SharedRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.List;
import java.util.function.Function;

public final class NeoForgeConditions {
    static final Identifier ITEM = Identifier.withDefaultNamespace("item");
    static final Codec<Identifier> NAME = Identifier.CODEC.validate(id -> id.getPath().isEmpty()
            ? DataResult.error(() -> "Empty condition identifier: " + id) : DataResult.success(id));

    private NeoForgeConditions() {}

    static Codec<ICondition> dispatchCodec() {
        return SharedRegistries.CONDITION_SERIALIZERS.byNameCodec().dispatch(ICondition::codec, Function.identity());
    }

    public static ICondition always() { return AlwaysCondition.INSTANCE; }
    public static ICondition never() { return NeverCondition.INSTANCE; }
    public static ICondition and(ICondition... values) { return new AndCondition(List.of(values)); }
    public static ICondition or(ICondition... values) { return new OrCondition(List.of(values)); }
    public static ICondition not(ICondition value) { return new NotCondition(value); }
    public static ICondition modLoaded(String modid) { return new ModLoadedCondition(modid); }

    public static <T> ICondition registered(ResourceKey<T> entry) {
        return new RegisteredCondition<>(entry);
    }

    public static <T> ICondition registered(ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return registered(ResourceKey.create(registry, id));
    }

    public static ICondition registered(Identifier registry, Identifier id) {
        return registered(ResourceKey.createRegistryKey(registry), id);
    }

    public static ICondition itemRegistered(Identifier id) { return registered(ITEM, id); }
    public static ICondition itemRegistered(String id) { return itemRegistered(Identifier.parse(id)); }
    public static ICondition itemRegistered(String namespace, String path) {
        return itemRegistered(Identifier.fromNamespaceAndPath(namespace, path));
    }

    public static <T> ICondition tagEmpty(TagKey<T> tag) { return new TagEmptyCondition<>(tag); }

    public static <T> ICondition tagEmpty(ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return tagEmpty(TagKey.create(registry, id));
    }

    public static ICondition itemTagEmpty(Identifier id) { return tagEmpty(ResourceKey.createRegistryKey(ITEM), id); }
    public static ICondition itemTagEmpty(String id) { return itemTagEmpty(Identifier.parse(id)); }
    public static ICondition itemTagEmpty(String namespace, String path) {
        return itemTagEmpty(Identifier.fromNamespaceAndPath(namespace, path));
    }
}
