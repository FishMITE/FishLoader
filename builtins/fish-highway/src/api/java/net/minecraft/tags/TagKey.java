package net.minecraft.tags;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import java.io.IOException;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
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

    public static <T> Codec<TagKey<T>> codec(ResourceKey<? extends Registry<T>> registry) {
        return Identifier.CODEC.flatXmap(id -> id.getNamespace().isEmpty() || id.getPath().isEmpty()
                ? DataResult.error(() -> "Empty tag name " + id) : DataResult.success(create(registry, id)),
                key -> key.isFor(registry) ? DataResult.success(key.identifier())
                        : DataResult.error(() -> "Foreign tag " + key));
    }

    public static <T> Codec<TagKey<T>> hashedCodec(ResourceKey<? extends Registry<T>> registry) {
        var names = codec(registry);
        return Codec.STRING.flatXmap(value -> value.startsWith("#")
                        ? names.parse(JavaOps.INSTANCE, value.substring(1))
                        : DataResult.error(() -> "Expected #tag, got " + value),
                key -> key.isFor(registry) ? DataResult.success("#" + key.identifier())
                        : DataResult.error(() -> "Foreign tag " + key));
    }

    public static <T> StreamCodec<StreamCodec.IO, TagKey<T>> streamCodec(ResourceKey<? extends Registry<T>> registry) {
        return StreamCodec.of((io, key) -> {
            if (!key.isFor(registry)) throw new IOException("Foreign tag " + key);
            Identifier.STREAM_CODEC.encode(io, key.identifier());
        }, io -> {
            Identifier id = Identifier.STREAM_CODEC.decode(io);
            try {
                return create(registry, id);
            } catch (IllegalArgumentException ex) {
                throw new IOException("Invalid tag " + id, ex);
            }
        });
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
