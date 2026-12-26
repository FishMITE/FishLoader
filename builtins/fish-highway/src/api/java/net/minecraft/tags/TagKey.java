package net.minecraft.tags;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.Objects;
import java.util.Optional;

/** A tag name scoped to one registry type. Creating a key does not load its members. */
public record TagKey<T>(ResourceKey<? extends Registry<T>> registry, Identifier identifier) {
    public TagKey {
        Objects.requireNonNull(registry);
        Objects.requireNonNull(identifier);
        if (identifier.getNamespace().isEmpty() || identifier.getPath().isEmpty()) {
            throw new IllegalArgumentException("Empty tag namespace or path in " + identifier);
        }
    }

    public static <T> TagKey<T> create(ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return new TagKey<>(registry, id);
    }

    public boolean isFor(ResourceKey<? extends Registry<?>> type) {
        return registry.equals(type);
    }

    @SuppressWarnings("unchecked")
    public <E> Optional<TagKey<E>> cast(ResourceKey<? extends Registry<E>> type) {
        return isFor(type) ? Optional.of((TagKey<E>) this) : Optional.empty();
    }
}
