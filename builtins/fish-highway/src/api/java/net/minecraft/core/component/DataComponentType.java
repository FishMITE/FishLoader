package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.Objects;

/** Identity key. Values must be immutable since stack copies share them. */
public final class DataComponentType<T> {
    // The shared API resolves the game registry only once bootstrap has installed its provider.
    static final ResourceKey<Registry<DataComponentType<?>>> TYPES =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("data_component_type"));

    static Registry<DataComponentType<?>> registry() {
        return HolderLookup.Provider.builtins().registryOrThrow(TYPES);
    }

    public static final Codec<DataComponentType<?>> CODEC = Codec.lazyInitialized(() -> registry().byNameCodec());
    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentType<?>> STREAM_CODEC =
            StreamCodec.recursive(c -> ByteBufCodecs.registry(TYPES));
    public static final Codec<DataComponentType<?>> PERSISTENT_CODEC = CODEC.validate(type -> type.isTransient()
            ? DataResult.error(() -> "Encountered transient component " + registry().getKey(type))
            : DataResult.success(type));
    public static final Codec<Map<DataComponentType<?>, Object>> VALUE_MAP_CODEC =
            Codec.dispatchedMap(PERSISTENT_CODEC, DataComponentType::codecOrThrow);

    private final Identifier declaredId;
    public Identifier declaredId() { return declaredId; }
    private final Codec<T> codec;
    private final StreamCodec<StreamCodec.IO, T> streamCodec;

    private final boolean worldSync, copyOnDeath, transfer, writable;
    public boolean syncToTracking() { return worldSync; }
    public boolean copyOnDeath() { return copyOnDeath; }
    public boolean transfersToBlock() { return transfer; }
    public boolean worldWritable() { return writable; }

    private DataComponentType(Builder<T> builder) {
        declaredId = builder.declaredId;
        worldSync = builder.worldSync;
        copyOnDeath = builder.copyOnDeath;
        transfer = builder.transfer;
        writable = builder.writable;
        codec = builder.codec;
        streamCodec = builder.streamCodec;
    }

    public static <T> Builder<T> builder() { return new Builder<>(); }

    /** Null for transient components. */
    public Codec<T> codec() { return codec; }

    public Codec<T> codecOrThrow() {
        if (codec == null) throw new IllegalStateException("Transient component has no persistent codec");
        return codec;
    }

    public boolean isTransient() { return codec == null; }

    /** Null for components with no wire representation. */
    public StreamCodec<StreamCodec.IO, T> streamCodec() { return streamCodec; }

    public static final class Builder<T> {
        private Identifier declaredId;

        /** Declare the registry name up front for use by data generators. */
        public Builder<T> named(Identifier id) {
            if (declaredId != null && !declaredId.equals(id)) throw new IllegalArgumentException("Conflicting component names");
            declaredId = Objects.requireNonNull(id);
            return this;
        }

        private Codec<T> codec;
        private StreamCodec<StreamCodec.IO, T> streamCodec;

        private boolean worldSync, copyOnDeath, transfer = true, writable = true;
        public Builder<T> syncToTracking() { worldSync = true; return this; }
        public Builder<T> copyOnDeath() { copyOnDeath = true; return this; }
        public Builder<T> noBlockTransfer() { transfer = false; return this; }
        public Builder<T> itemOnly() { writable = transfer = false; return this; }

        public Builder<T> persistent(Codec<T> codec) {
            this.codec = Objects.requireNonNull(codec);
            return this;
        }

        public Builder<T> networkSynchronized(StreamCodec<StreamCodec.IO, T> codec) {
            streamCodec = Objects.requireNonNull(codec);
            return this;
        }

        public DataComponentType<T> build() {
            if (worldSync && (streamCodec == null || !writable))
                throw new IllegalStateException("Tracked components require a world target and stream codec");
            if (codec == null && streamCodec == null) {
                throw new IllegalStateException("A component needs a persistent or network codec");
            }
            return new DataComponentType<>(this);
        }
    }
}
