package net.minecraft.core;

import net.neoforged.neoforge.registries.IRegistryExtension;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface Registry<T> extends IdMap<T>, IRegistryExtension<T> {
    ResourceKey<? extends Registry<T>> key();

    default Codec<T> byNameCodec() {
        return Identifier.CODEC.flatXmap(id -> getOptional(id).map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Unknown " + id + " in " + key())),
                value -> getResourceKey(value).map(ResourceKey::identifier).map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Unregistered value in " + key())));
    }

    default Codec<Holder<T>> holderByNameCodec() {
        return Identifier.CODEC.flatXmap(id -> getHolder(id).<DataResult<Holder<T>>>map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Unknown " + id + " in " + key())),
                holder -> holder.unwrapKey().filter(k -> getHolder(k).orElse(null) == holder.getDelegate())
                        .map(this::resolve).map(ResourceKey::identifier).map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Direct or foreign holder in " + key())));
    }

    Optional<Holder.Reference<T>> getHolder(Identifier id);
    Optional<Holder.Reference<T>> getHolder(int id);
    Holder<T> wrapAsHolder(T value);
    Optional<HolderSet.Named<T>> getTag(TagKey<T> tag);
    Set<TagKey<T>> getTagNames();

    default Optional<Holder.Reference<T>> getHolder(ResourceKey<T> key) {
        return key.isFor(key()) ? getHolder(key.identifier()) : Optional.empty();
    }

    default Holder.Reference<T> getHolderOrThrow(ResourceKey<T> key) {
        return getHolder(key).orElseThrow(() -> new IllegalStateException("Missing key " + key));
    }

    default Iterable<Holder<T>> getTagOrEmpty(TagKey<T> tag) {
        return getTag(tag).<Iterable<Holder<T>>>map(set -> set).orElse(List.of());
    }

    Identifier getKey(T value);

    Optional<ResourceKey<T>> getResourceKey(T value);

    default ResourceKey<T> getResourceKeyOrThrow(T value) {
        return getResourceKey(value).orElseThrow(() -> new IllegalStateException("Unregistered value in " + key()));
    }

    T getValue(Identifier id);

    default T getValue(ResourceKey<T> key) {
        return key.isFor(key()) ? getValue(key.identifier()) : null;
    }

    default Optional<T> getOptional(Identifier id) {
        return getHolder(id).filter(Holder::isBound).map(Holder::value);
    }

    default Optional<T> getOptional(ResourceKey<T> key) {
        return key.isFor(key()) ? getOptional(key.identifier()) : Optional.empty();
    }

    default T getValueOrThrow(Identifier id) {
        return getOptional(id).orElseThrow(() -> new IllegalStateException("Missing " + id + " in " + key()));
    }

    default T getValueOrThrow(ResourceKey<T> key) {
        return getOptional(key).orElseThrow(() -> new IllegalStateException("Missing " + key + " in " + key()));
    }

    Set<Identifier> keySet();

    default boolean containsKey(Identifier id) {
        return keySet().contains(resolve(id));
    }

    default boolean containsKey(ResourceKey<T> key) {
        return key.isFor(key()) && containsKey(key.identifier());
    }

    Holder.Reference<T> createIntrusiveHolder(T value);

    Registry<T> freeze();

    static <V, T extends V> T register(Registry<V> registry, String id, T value) {
        return register(registry, Identifier.parse(id), value);
    }

    static <V, T extends V> T register(Registry<V> registry, Identifier id, T value) {
        return register(registry, ResourceKey.create(registry.key(), id), value);
    }

    static <V, T extends V> T register(Registry<V> registry, ResourceKey<V> key, T value) {
        if (!(registry instanceof WritableRegistry<V> writable)) {
            throw new IllegalStateException("Read-only registry " + registry.key());
        }
        writable.register(key, value);
        return value;
    }
}
