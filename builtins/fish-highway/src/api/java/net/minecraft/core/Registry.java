package net.minecraft.core;

import net.neoforged.neoforge.registries.IRegistryExtension;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.component.DataComponentLookup;
import java.util.stream.Stream;
import net.minecraft.tags.TagLoader;
import net.neoforged.neoforge.common.extensions.PendingTagsExtension;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Lifecycle;

public interface Registry<T> extends IdMap<T>, com.mojang.serialization.Keyable, HolderLookup.RegistryLookup<T>, IRegistryExtension<T> {
    ResourceKey<? extends Registry<T>> key();

    default Codec<T> byNameCodec() {
        return this.referenceHolderWithLifecycle().flatComapMap(Holder.Reference::value, value -> this.safeCastToReference(this.wrapAsHolder((T)value)));
    }

    default Codec<Holder<T>> holderByNameCodec() {
        return this.referenceHolderWithLifecycle().flatComapMap(holder -> (Holder<T>)holder, this::safeCastToReference);
    }

    private Codec<Holder.Reference<T>> referenceHolderWithLifecycle() {
        Codec<Holder.Reference<T>> referenceCodec = Identifier.CODEC
            .comapFlatMap(
                name -> this.get(name).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown registry key in " + this.key() + ": " + name)),
                holder -> holder.key().identifier()
            );
        return ExtraCodecs.overrideLifecycle(
            referenceCodec, e -> this.registrationInfo(e.key()).map(RegistrationInfo::lifecycle).orElse(Lifecycle.experimental())
        );
    }

    private DataResult<Holder.Reference<T>> safeCastToReference(Holder<T> holder) {
        // Neo: unwrap custom delegating holders
        return holder.getDelegate() instanceof Holder.Reference<T> reference
            ? DataResult.success(reference)
            : DataResult.error(() -> "Unregistered holder in " + this.key() + ": " + holder);
    }

    @Override
    default <U> Stream<U> keys(DynamicOps<U> ops) {
        return this.keySet().stream().map(k -> ops.createString(k.toString()));
    }

    default Optional<Holder.Reference<T>> getAny() { return listElements().findFirst(); }
    default Set<ResourceKey<T>> registryKeySet() { return listElementIds().collect(java.util.stream.Collectors.toUnmodifiableSet()); }
    default Optional<Holder.Reference<T>> getRandom(RandomSource random) {
        var holders = listElements().toList();
        return holders.isEmpty() ? Optional.empty() : Optional.of(holders.get(random.nextInt(holders.size())));
    }
    default Stream<T> stream() { return java.util.stream.StreamSupport.stream(spliterator(), false); }

    Optional<Holder.Reference<T>> get(Identifier id);
    Optional<Holder.Reference<T>> get(int id);
    Holder<T> wrapAsHolder(T value);
    @Override <A> Map<ResourceKey<T>, A> getDataMap(net.neoforged.neoforge.registries.datamaps.DataMapType<T,A> type);
    default Set<Map.Entry<ResourceKey<T>, T>> entrySet() {
        return listElements().map(h -> Map.entry(h.key(), h.value())).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
    default Stream<HolderSet.Named<T>> listTags() { return getTags(); }
    Stream<HolderSet.Named<T>> getTags();

    default IdMap<Holder<T>> asHolderIdMap() {
        return new IdMap<Holder<T>>() {
            public int getId(Holder<T> thing) {
                return Registry.this.getId(thing.value());
            }

            public Holder<T> byId(int id) {
                return (Holder<T>)Registry.this.get(id).orElse(null);
            }

            @Override
            public int size() {
                return Registry.this.size();
            }

            @Override
            public Iterator<Holder<T>> iterator() {
                return Registry.this.listElements().map(e -> (Holder<T>)e).iterator();
            }
        };
    }

    default Iterable<Holder.Reference<T>> holders() {
        return () -> this.listElements().iterator();
    }

    Registry.PendingTags<T> prepareTagReload(TagLoader.LoadResult<T> tags);

    DataComponentLookup<T> componentLookup();

    interface PendingTags<T> extends PendingTagsExtension<T> {
        ResourceKey<? extends Registry<? extends T>> key();

        HolderLookup.RegistryLookup<T> lookup();

        void apply();

        int size();
    }
    default Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
        return key.isFor(key()) ? get(key.identifier()) : Optional.empty();
    }

    Optional<RegistrationInfo> registrationInfo(ResourceKey<T> key);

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
        return get(id).filter(Holder::isBound).map(Holder::value);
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

    static <T> T register(Registry<? super T> registry, String name, T value) {
        return register((WritableRegistry<? super T>)registry, name, value);
    }

    static <T> T register(WritableRegistry<? super T> registry, String name, T value) {
        return register(registry, Identifier.parse(name), value);
    }

    static <V, T extends V> T register(Registry<V> registry, Identifier location, T value) {
        return register((WritableRegistry<V>)registry, location, value);
    }

    static <V, T extends V> T register(WritableRegistry<V> registry, Identifier location, T value) {
        return register(registry, ResourceKey.create(registry.key(), location), value);
    }

    static <V, T extends V> T register(Registry<V> registry, ResourceKey<V> key, T value) {
        return register((WritableRegistry<V>)registry, key, value);
    }

    static <V, T extends V> T register(WritableRegistry<V> registry, ResourceKey<V> key, T value) {
        registry.register(key, (V)value, RegistrationInfo.BUILT_IN);
        return value;
    }

    static <R, T extends R> Holder.Reference<T> registerForHolder(Registry<R> registry, ResourceKey<R> key, T value) {
        return ((WritableRegistry)registry).register(key, (R)value, RegistrationInfo.BUILT_IN);
    }

    static <R, T extends R> Holder.Reference<T> registerForHolder(Registry<R> registry, Identifier location, T value) {
        return registerForHolder(registry, ResourceKey.create(registry.key(), location), value);
    }

}
