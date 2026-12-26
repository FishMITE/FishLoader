package net.neoforged.neoforge.registries.datamaps;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

public record DataMapEntry<T>(T value, boolean replace) {
    public DataMapEntry { Objects.requireNonNull(value); }

    public static <T> Codec<DataMapEntry<T>> codec(DataMapType<?, T> type) {
        Codec<DataMapEntry<T>> wrapped = Codec.mapPair(type.codec().fieldOf("value"),
                Codec.BOOL.optionalFieldOf("replace", false)).codec().xmap(
                pair -> new DataMapEntry<>(pair.getFirst(), pair.getSecond()),
                entry -> Pair.of(entry.value, entry.replace));
        return Codec.either(wrapped, type.codec()).xmap(
                either -> either.map(Function.identity(), value -> new DataMapEntry<>(value, false)),
                entry -> entry.replace ? Either.left(entry) : Either.right(entry.value));
    }

    public record Removal<T, R>(Either<TagKey<R>, ResourceKey<R>> key, Optional<DataMapValueRemover<R, T>> remover) {
        public Removal { Objects.requireNonNull(key); Objects.requireNonNull(remover); }
        public Removal(Either<TagKey<R>, ResourceKey<R>> key) { this(key, Optional.empty()); }

        public static <T, R> Codec<Removal<T, R>> codec(Codec<Either<TagKey<R>, ResourceKey<R>>> key, DataMapType<R, T> type) {
            if (type instanceof AdvancedDataMapType<R, T, ?> advanced) {
                return Codec.mapPair(key.fieldOf("key"), removerCodec(advanced).optionalFieldOf("remover")).codec()
                        .xmap(p -> new Removal<>(p.getFirst(), p.getSecond()), r -> Pair.of(r.key, r.remover));
            }
            return key.fieldOf("key").codec().xmap(Removal::new, Removal::key);
        }

        @SuppressWarnings("unchecked")
        static <R, T> Codec<DataMapValueRemover<R, T>> removerCodec(AdvancedDataMapType<R, T, ?> type) {
            return (Codec<DataMapValueRemover<R, T>>) type.remover();
        }
    }
}
