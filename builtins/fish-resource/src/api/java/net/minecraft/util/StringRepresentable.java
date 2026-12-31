package net.minecraft.util;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Keyable;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public interface StringRepresentable {
    int PRE_BUILT_MAP_THRESHOLD = 16;

    String getSerializedName();

    static <E extends Enum<E> & StringRepresentable> StringRepresentable.EnumCodec<E> fromEnum(Supplier<E[]> values) {
        return fromEnumWithMapping(values, s -> s);
    }

    static <E extends Enum<E> & StringRepresentable> StringRepresentable.EnumCodec<E> fromEnumWithMapping(
        Supplier<E[]> values, Function<String, String> converter
    ) {
        E[] valueArray = values.get();
        Function<String, E> lookupFunction = createNameLookup(valueArray, e -> converter.apply(e.getSerializedName()));
        return new StringRepresentable.EnumCodec<>(valueArray, lookupFunction);
    }

    static <T extends StringRepresentable> Codec<T> fromValues(Supplier<T[]> values) {
        T[] valueArray = values.get();
        Function<String, T> lookupFunction = createNameLookup(valueArray);
        ToIntFunction<T> indexLookup = FishUtil.createIndexLookup(Arrays.asList(valueArray));
        return new StringRepresentable.StringRepresentableCodec<>(valueArray, lookupFunction, indexLookup);
    }

    static <T extends StringRepresentable> Function<String, T> createNameLookup(T[] valueArray) {
        return createNameLookup(valueArray, StringRepresentable::getSerializedName);
    }

    static <T> Function<String, T> createNameLookup(T[] valueArray, Function<T, String> converter) {
        if (valueArray.length > 16) {
            Map<String, T> byName = Arrays.<T>stream(valueArray).collect(Collectors.toMap(converter, Function.identity()));
            return byName::get;
        } else {
            return id -> {
                for (T value : valueArray) {
                    if (converter.apply(value).equals(id)) {
                        return value;
                    }
                }

                return null;
            };
        }
    }

    static Keyable keys(StringRepresentable[] values) {
        return new Keyable() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Arrays.stream(values).map(StringRepresentable::getSerializedName).map(ops::createString);
            }
        };
    }

    class EnumCodec<E extends Enum<E> & StringRepresentable> extends StringRepresentable.StringRepresentableCodec<E> {
        private final Function<String, E> resolver;

        public EnumCodec(E[] valueArray, Function<String, E> nameResolver) {
            super(valueArray, nameResolver, Enum::ordinal);
            this.resolver = nameResolver;
        }

        public E byName(String name) {
            return this.resolver.apply(name);
        }

        public E byName(String name, E _default) {
            return Objects.requireNonNullElse(this.byName(name), _default);
        }

        public E byName(String name, Supplier<? extends E> defaultSupplier) {
            return Objects.requireNonNullElseGet(this.byName(name), defaultSupplier);
        }
    }

    class StringRepresentableCodec<S extends StringRepresentable> implements Codec<S> {
        // Keep the two DFU operations here because Highway's ExtraCodecs depends on HolderSet.
        private static <E> Codec<E> idResolverCodec(ToIntFunction<E> toInt, IntFunction<E> fromInt, int unknownId) {
            return Codec.INT
                .flatXmap(
                    id -> Optional.ofNullable(fromInt.apply(id)).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown element id: " + id)),
                    e -> {
                        int id = toInt.applyAsInt(e);
                        return id == unknownId ? DataResult.error(() -> "Element with unknown id: " + e) : DataResult.success(id);
                    }
                );
        }

        private static <E> Codec<E> orCompressed(Codec<E> normal, Codec<E> compressed) {
            return new Codec<E>() {
                @Override
                public <T> DataResult<T> encode(E input, DynamicOps<T> ops, T prefix) {
                    return ops.compressMaps() ? compressed.encode(input, ops, prefix) : normal.encode(input, ops, prefix);
                }

                @Override
                public <T> DataResult<Pair<E, T>> decode(DynamicOps<T> ops, T input) {
                    return ops.compressMaps() ? compressed.decode(ops, input) : normal.decode(ops, input);
                }

                @Override
                public String toString() {
                    return normal + " orCompressed " + compressed;
                }
            };
        }

        private final Codec<S> codec;

        public StringRepresentableCodec(S[] valueArray, Function<String, S> nameResolver, ToIntFunction<S> idResolver) {
            this.codec = orCompressed(
                Codec.stringResolver(StringRepresentable::getSerializedName, nameResolver),
                idResolverCodec(idResolver, i -> i >= 0 && i < valueArray.length ? valueArray[i] : null, -1)
            );
        }

        @Override
        public <T> DataResult<Pair<S, T>> decode(DynamicOps<T> ops, T input) {
            return this.codec.decode(ops, input);
        }

        public <T> DataResult<T> encode(S input, DynamicOps<T> ops, T prefix) {
            return this.codec.encode(input, ops, prefix);
        }
    }
}
