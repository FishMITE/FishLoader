package net.neoforged.neoforge.registries.datamaps;

import com.mojang.serialization.Codec;
import java.util.Objects;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** A typed key. Reuse the registered instance for all reads. */
public class DataMapType<R, T> {
    private final Identifier id;
    private final ResourceKey<Registry<R>> registry;
    private final Codec<T> codec;
    private final Codec<T> networkCodec;
    private final boolean mandatorySync;

    DataMapType(Builder<T, R> builder) {
        id = builder.id;
        registry = builder.registry;
        codec = builder.codec;
        networkCodec = builder.networkCodec;
        mandatorySync = builder.mandatorySync;
    }

    public Identifier id() { return id; }
    public ResourceKey<Registry<R>> registryKey() { return registry; }
    public Codec<T> codec() { return codec; }
    public Codec<T> networkCodec() { return networkCodec; }
    public boolean mandatorySync() { return mandatorySync; }

    public static <T, R> Builder<T, R> builder(Identifier id, ResourceKey<Registry<R>> registry, Codec<T> codec) {
        return new Builder<>(id, registry, codec);
    }

    public static class Builder<T, R> {
        protected final Identifier id;
        protected final ResourceKey<Registry<R>> registry;
        protected final Codec<T> codec;
        protected Codec<T> networkCodec;
        protected boolean mandatorySync;

        Builder(Identifier id, ResourceKey<Registry<R>> registry, Codec<T> codec) {
            this.id = Objects.requireNonNull(id);
            this.registry = Objects.requireNonNull(registry);
            this.codec = Objects.requireNonNull(codec);
            if (id.getNamespace().isEmpty() || id.getPath().isEmpty())
                throw new IllegalArgumentException("Empty data map name " + id);
        }

        /** Declares wire metadata. Transport support is checked at registration. */
        public Builder<T, R> synced(Codec<T> codec, boolean mandatory) {
            networkCodec = Objects.requireNonNull(codec);
            mandatorySync = mandatory;
            return this;
        }

        public DataMapType<R, T> build() { return new DataMapType<>(this); }
    }
}
