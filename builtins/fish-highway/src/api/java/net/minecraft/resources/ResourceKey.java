package net.minecraft.resources;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.io.IOException;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;

/** The name of an entry, scoped to the registry that owns it. */
public final class ResourceKey<T> {
    public static final Codec<ResourceKey<? extends Registry<?>>> REGISTRY_CODEC = Identifier.CODEC
            .xmap(ResourceKey::createRegistryKey, ResourceKey::identifier);
    public static final StreamCodec<StreamCodec.IO, ResourceKey<? extends Registry<?>>> REGISTRY_STREAM_CODEC =
            Identifier.STREAM_CODEC.map(ResourceKey::createRegistryKey, ResourceKey::identifier);
    private static final Identifier ROOT = Identifier.withDefaultNamespace("root");
    private static final WeakHashMap<ResourceKey<?>, WeakReference<ResourceKey<?>>> KEYS = new WeakHashMap<>();

    private final Identifier registry;
    private final Identifier identifier;

    private ResourceKey(Identifier registry, Identifier identifier) {
        this.registry = Objects.requireNonNull(registry);
        this.identifier = Objects.requireNonNull(identifier);
    }

    public static <T> Codec<ResourceKey<T>> codec(ResourceKey<? extends Registry<T>> registry) {
        return Identifier.CODEC.flatComapMap(id -> create(registry, id), key -> key.isFor(registry)
                ? DataResult.success(key.identifier()) : DataResult.error(() -> "Foreign resource key " + key));
    }

    public static <T> StreamCodec<StreamCodec.IO, ResourceKey<T>> streamCodec(ResourceKey<? extends Registry<T>> registry) {
        return StreamCodec.of((io, key) -> {
            if (!key.isFor(registry)) throw new IOException("Foreign resource key " + key);
            Identifier.STREAM_CODEC.encode(io, key.identifier());
        }, io -> create(registry, Identifier.STREAM_CODEC.decode(io)));
    }

    public static <T> ResourceKey<Registry<T>> createRegistryKey(Identifier id) {
        return createRegistryKey(ROOT, id);
    }

    public static <T> ResourceKey<Registry<T>> createRegistryKey(Identifier root, Identifier id) {
        return create(root, id);
    }

    public static <T> ResourceKey<T> create(ResourceKey<? extends Registry<? extends T>> registry, Identifier id) {
        return create(registry.identifier(), id);
    }

    // Both sides are weak so a lookup alone cannot pin arbitrary keys for the life of the JVM.
    @SuppressWarnings("unchecked")
    private static synchronized <T> ResourceKey<T> create(Identifier registry, Identifier id) {
        ResourceKey<T> key = new ResourceKey<>(registry, id);
        var reference = KEYS.get(key);
        ResourceKey<?> existing = reference == null ? null : reference.get();
        if (existing != null) return (ResourceKey<T>) existing;
        KEYS.put(key, new WeakReference<>(key));
        return key;
    }

    public Identifier identifier() {
        return identifier;
    }

    public Identifier registry() {
        return registry;
    }

    public ResourceKey<Registry<T>> registryKey() {
        return createRegistryKey(registry);
    }

    public boolean isFor(ResourceKey<? extends Registry<?>> registry) {
        return this.registry.equals(registry.identifier());
    }

    @SuppressWarnings("unchecked")
    public <E> Optional<ResourceKey<E>> cast(ResourceKey<? extends Registry<E>> registry) {
        return isFor(registry) ? Optional.of((ResourceKey<E>) this) : Optional.empty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ResourceKey<?> key && registry.equals(key.registry) && identifier.equals(key.identifier);
    }

    @Override
    public int hashCode() {
        return 31 * registry.hashCode() + identifier.hashCode();
    }

    @Override
    public String toString() {
        return "ResourceKey[" + registry + " / " + identifier + "]";
    }
}
