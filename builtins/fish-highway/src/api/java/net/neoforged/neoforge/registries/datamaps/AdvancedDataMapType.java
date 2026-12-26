package net.neoforged.neoforge.registries.datamaps;

import com.mojang.serialization.Codec;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class AdvancedDataMapType<R, T, V extends DataMapValueRemover<R, T>> extends DataMapType<R, T> {
    private final DataMapValueMerger<R, T> merger;
    private final Codec<V> remover;
    private final String noTags;
    private final Consumer<BiConsumer<ResourceKey<R>, T>> defaults;
    public Consumer<BiConsumer<ResourceKey<R>, T>> getClientDefaults() { return defaults; }

    private AdvancedDataMapType(Builder<T, R, V> builder) {
        super(builder);
        defaults = builder.defaults;
        merger = builder.merger;
        remover = builder.remover;
        noTags = builder.noTags;
    }

    public DataMapValueMerger<R, T> merger() { return merger; }
    public Codec<V> remover() { return remover; }
    public boolean supportsTags() { return noTags == null; }
    public String getNoTagsReason() {
        if (supportsTags()) throw new IllegalStateException("Tags enabled for " + id());
        return noTags;
    }

    public static <T, R> Builder<T, R, DataMapValueRemover.Default<T, R>> builder(
            Identifier id, ResourceKey<Registry<R>> registry, Codec<T> codec) {
        return new Builder<>(id, registry, codec, DataMapValueRemover.Default.codec());
    }

    public static final class Builder<T, R, V extends DataMapValueRemover<R, T>> extends DataMapType.Builder<T, R> {
        private DataMapValueMerger<R, T> merger = DataMapValueMerger.defaultMerger();
        private final Codec<V> remover;
        private String noTags;
        private Consumer<BiConsumer<ResourceKey<R>, T>> defaults;

        public Builder<T,R,V> clientDefaults(Consumer<BiConsumer<ResourceKey<R>, T>> defaults) {
            this.defaults = Objects.requireNonNull(defaults);
            return this;
        }

        private Builder(Identifier id, ResourceKey<Registry<R>> registry, Codec<T> codec, Codec<V> remover) {
            super(id, registry, codec);
            this.remover = Objects.requireNonNull(remover);
        }

        public <U extends DataMapValueRemover<R, T>> Builder<T, R, U> remover(Codec<U> codec) {
            var next = new Builder<>(id, registry, this.codec, codec);
            next.merger = merger;
            next.noTags = noTags;
            next.defaults = defaults;
            if (networkCodec != null) next.synced(networkCodec, mandatorySync);
            return next;
        }

        public Builder<T, R, V> merger(DataMapValueMerger<R, T> merger) {
            this.merger = Objects.requireNonNull(merger);
            return this;
        }

        public Builder<T, R, V> disableTagSupport(String reason) {
            if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Missing reason");
            if (noTags != null) throw new IllegalStateException(noTags);
            noTags = reason;
            return this;
        }

        @Override public Builder<T, R, V> synced(Codec<T> codec, boolean mandatory) {
            super.synced(codec, mandatory);
            return this;
        }

        @Override public AdvancedDataMapType<R, T, V> build() { return new AdvancedDataMapType<>(this); }
    }
}
