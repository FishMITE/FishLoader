package net.minecraft.tags;

import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.io.IOException;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public record TagKey<T>(ResourceKey<? extends Registry<T>> registry, Identifier location) {
    private static final Interner<TagKey<?>> VALUES = Interners.newWeakInterner();

    @Deprecated
    public TagKey {
    }

    public static <T> Codec<TagKey<T>> codec(ResourceKey<? extends Registry<T>> registryName) {
        return Identifier.CODEC.xmap(name -> create(registryName, name), TagKey::location);
    }

    public static <T> Codec<TagKey<T>> hashedCodec(ResourceKey<? extends Registry<T>> registryName) {
        return Codec.STRING
            .comapFlatMap(
                name -> name.startsWith("#") ? Identifier.read(name.substring(1)).map(id -> create(registryName, id)) : DataResult.error(() -> "Not a tag id"),
                e -> "#" + e.location
            );
    }

    public static <T> StreamCodec<StreamCodec.IO, TagKey<T>> streamCodec(ResourceKey<? extends Registry<T>> registry) {
        return StreamCodec.of((io, key) -> {
            if (!key.isFor(registry)) throw new IOException("Foreign tag " + key);
            Identifier.STREAM_CODEC.encode(io, key.location());
        }, io -> {
            Identifier id = Identifier.STREAM_CODEC.decode(io);
            try {
                return create(registry, id);
            } catch (IllegalArgumentException ex) {
                throw new IOException("Invalid tag " + id, ex);
            }
        });
    }

    public static <T> TagKey<T> create(ResourceKey<? extends Registry<? extends T>> registry, Identifier location) {
        ResourceKey<? extends Registry<T>> castAway = (ResourceKey<? extends Registry<T>>)registry;
        return (TagKey<T>)VALUES.intern(new TagKey<>(castAway, location));
    }

    public boolean isFor(ResourceKey<? extends Registry<?>> registry) {
        return this.registry == registry;
    }

    public <E> Optional<TagKey<E>> cast(ResourceKey<? extends Registry<E>> registry) {
        return this.isFor(registry) ? Optional.of((TagKey<E>)this) : Optional.empty();
    }

    @Override
    public String toString() {
        return "TagKey[" + this.registry.identifier() + " / " + this.location + "]";
    }
}
