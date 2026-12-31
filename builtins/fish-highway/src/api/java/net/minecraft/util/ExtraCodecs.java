package net.minecraft.util;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.BaseMapCodec;
import com.mojang.serialization.DataResult.Error;
import java.util.Map;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import org.moddedmite.fishloader.builtin.resource.api.ResourceCodecs;
import java.util.List;
import java.util.regex.Pattern;
import java.util.function.BiFunction;
import com.mojang.serialization.Codec.ResultFunction;
import com.mojang.datafixers.util.Pair;
import java.util.function.Function;
import java.util.stream.Stream;

import net.minecraft.resources.Identifier;

import net.minecraft.core.HolderSet;

import org.joml.Vector3fc;
import org.joml.Vector4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class ExtraCodecs {
    @SuppressWarnings("unchecked")
    public static <K, V> MapCodec<V> dispatchOptionalValue(
        String typeKey,
        String valueKey,
        Codec<K> typeCodec,
        Function<? super V, ? extends K> typeGetter,
        Function<? super K, ? extends Codec<? extends V>> valueCodec
    ) {
        return new MapCodec<V>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString(typeKey), ops.createString(valueKey));
            }

            @Override
            public <T> DataResult<V> decode(DynamicOps<T> ops, MapLike<T> input) {
                T typeName = input.get(typeKey);
                return typeName == null
                    ? DataResult.error(() -> "Missing \"" + typeKey + "\" in: " + input)
                    : typeCodec.decode(ops, typeName).flatMap(type -> {
                        T value = Objects.requireNonNullElseGet(input.get(valueKey), ops::emptyMap);
                        return valueCodec.apply(type.getFirst()).decode(ops, value).map(Pair::getFirst);
                    });
            }

            @Override
            public <T> RecordBuilder<T> encode(V input, DynamicOps<T> ops, RecordBuilder<T> builder) {
                K type = (K)typeGetter.apply(input);
                builder.add(typeKey, typeCodec.encodeStart(ops, type));
                DataResult<T> parameters = this.encode((Codec<? extends V>)valueCodec.apply(type), input, ops);
                if (parameters.result().isEmpty() || !Objects.equals(parameters.result().get(), ops.emptyMap())) {
                    builder.add(valueKey, parameters);
                }

                return builder;
            }

            private <T, V2 extends V> DataResult<T> encode(Codec<V2> codec, V input, DynamicOps<T> ops) {
                return codec.encodeStart(ops, (V2)input);
            }
        };
    }

    public static final Codec<Vector3fc> RGB_COLOR_VEC3_CODEC = Codec.withAlternative(
            Codec.FLOAT.listOf(3, 3).<Vector3fc>xmap(v -> new Vector3f(v.get(0), v.get(1), v.get(2)), v -> List.of(v.x(), v.y(), v.z())),
            Codec.INT, ARGB::vector3fFromRGB24);
    public static final Codec<Vector4fc> ARGB_COLOR_VEC4_CODEC = Codec.withAlternative(
            Codec.FLOAT.listOf(4, 4).<Vector4fc>xmap(v -> new Vector4f(v.get(0), v.get(1), v.get(2), v.get(3)), v -> List.of(v.x(), v.y(), v.z(), v.w())),
            Codec.INT, ARGB::vector4fFromARGB32);
    public static final Codec<Vector3fc> STRING_RGB_VEC3_COLOR = Codec.withAlternative(
            hexColor(6).xmap(ARGB::opaque, ARGB::transparent).xmap(ARGB::vector3fFromRGB24, ARGB::colorFromVector3f), RGB_COLOR_VEC3_CODEC);
    public static final Codec<Vector4fc> STRING_ARGB_VEC4_COLOR = Codec.withAlternative(
            hexColor(8).xmap(ARGB::vector4fFromARGB32, ARGB::colorFromVector4f), ARGB_COLOR_VEC4_CODEC);

    public static final Codec<Float> POSITIVE_FLOAT = Codec.FLOAT.validate(value ->
            value > 0 && Float.isFinite(value) ? com.mojang.serialization.DataResult.success(value)
                    : com.mojang.serialization.DataResult.error(() -> "Value must be positive: " + value));
    public static <T> Codec<List<T>> nonEmptyList(Codec<List<T>> listCodec) {
        return listCodec.validate(list -> list.isEmpty() ? DataResult.error(() -> "List must have contents") : DataResult.success(list));
    }

    public static final Codec<Integer> POSITIVE_INT = intRangeWithMessage(1, Integer.MAX_VALUE, n -> "Value must be positive: " + n);

    private static Codec<Integer> intRangeWithMessage(int minInclusive, int maxInclusive, Function<Integer, String> error) {
        return Codec.INT
            .validate(
                value -> value.compareTo(minInclusive) >= 0 && value.compareTo(maxInclusive) <= 0
                    ? DataResult.success(value)
                    : DataResult.error(() -> error.apply(value))
            );
    }

    public static <K, V> Codec<V> singleKeyDispatch(Codec<K> keyCodec, Function<V, K> keyGetter, Function<K, Codec<V>> valueCodecGetter) {
        return new Codec<V>() {
            @Override
            public <T> DataResult<Pair<V, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getMap(input).flatMap(map -> {
                    List<Pair<T, T>> entries = map.entries().toList();
                    if (entries.size() != 1) {
                        return DataResult.error(() -> "Expected one field, got " + entries.size() + " in " + input);
                    }

                    Pair<T, T> entry = entries.getFirst();
                    return keyCodec.parse(ops, entry.getFirst()).flatMap(key -> {
                        Codec<V> valueCodec = valueCodecGetter.apply((K)key);
                        return valueCodec.parse(ops, entry.getSecond()).map(value -> Pair.of((V)value, input));
                    });
                });
            }

            @Override
            public <T> DataResult<T> encode(V input, DynamicOps<T> ops, T prefix) {
                if (!Objects.equals(prefix, ops.empty())) {
                    return DataResult.error(() -> "Cannot merge single-key dispatched value with " + prefix);
                }

                K key = keyGetter.apply(input);
                DataResult<T> keyResult = keyCodec.encodeStart(ops, key);
                DataResult<T> valueResult = valueCodecGetter.apply(key).encodeStart(ops, input);
                return keyResult.apply2stable((encodedKey, encodedValue) -> ops.createMap((Map<T, T>)Map.of(encodedKey, encodedValue)), valueResult);
            }
        };
    }

    public static final Codec<Integer> RGB_COLOR_CODEC = Codec.withAlternative(Codec.INT, Codec.FLOAT.listOf(3, 3),
            v -> ARGB.colorFromFloat(1.0F, v.get(0), v.get(1), v.get(2)));
    public static final Codec<Integer> STRING_RGB_COLOR = Codec.withAlternative(
            hexColor(6).xmap(ARGB::opaque, ARGB::transparent), RGB_COLOR_CODEC);

    private static Codec<Integer> hexColor(int expectedDigits) {
        long maxValue = (1L << expectedDigits * 4) - 1L;
        return Codec.STRING.comapFlatMap(string -> {
            if (!string.startsWith("#")) {
                return DataResult.error(() -> "Hex color must begin with #");
            }

            int digits = string.length() - "#".length();
            if (digits != expectedDigits) {
                return DataResult.error(() -> "Hex color is wrong size, expected " + expectedDigits + " digits but got " + digits);
            }

            try {
                long value = HexFormat.fromHexDigitsToLong(string, "#".length(), string.length());
                return value >= 0L && value <= maxValue ? DataResult.success((int)value) : DataResult.error(() -> "Color value out of range: " + string);
            } catch (NumberFormatException e) {
                return DataResult.error(() -> "Invalid color value: " + string);
            }
        }, value -> "#" + HexFormat.of().toHexDigits(value.intValue(), expectedDigits));
    }
    public static <I, E> Codec<E> idResolverCodec(Codec<I> value, Function<I, E> fromId, Function<E, I> toId) {
        return value.flatXmap(id -> {
            E element = fromId.apply((I)id);
            return element == null ? DataResult.error(() -> "Unknown element id: " + id) : DataResult.success(element);
        }, e -> {
            I id = toId.apply((E)e);
            return id == null ? DataResult.error(() -> "Element with unknown id: " + e) : DataResult.success(id);
        });
    }
    public static final Codec<Pattern> PATTERN = ResourceCodecs.PATTERN;
    public static final Codec<Integer> NON_NEGATIVE_INT = ResourceCodecs.NON_NEGATIVE_INT;

    public static Codec<Integer> intRange(int minInclusive, int maxInclusive) {
        return ResourceCodecs.intRange(minInclusive, maxInclusive);
    }

    public static <T> Codec<HolderSet<T>> nonEmptyHolderSet(Codec<HolderSet<T>> listCodec) {
        return listCodec.validate(
            // Neo: only test holdersets which are resolvable before tags are loaded
            list -> list.isImmediatelyResolvable() && list.unwrap().right().filter(List::isEmpty).isPresent() ? DataResult.error(() -> "List must have contents") : DataResult.success(list)
        );
    }

    public static final Codec<ExtraCodecs.TagOrElementLocation> TAG_OR_ELEMENT_ID = Codec.STRING
        .comapFlatMap(
            name -> name.startsWith("#")
                ? Identifier.read(name.substring(1)).map(id -> new ExtraCodecs.TagOrElementLocation(id, true))
                : Identifier.read(name).map(id -> new ExtraCodecs.TagOrElementLocation(id, false)),
            ExtraCodecs.TagOrElementLocation::decoratedId
        );

    public record TagOrElementLocation(Identifier id, boolean tag) {
        @Override
        public String toString() {
            return this.decoratedId();
        }

        private String decoratedId() {
            return this.tag ? "#" + this.id : this.id.toString();
        }
    }
    public static <P, I> Codec<I> intervalCodec(
        Codec<P> pointCodec,
        String lowerBoundName,
        String upperBoundName,
        BiFunction<P, P, DataResult<I>> makeInterval,
        Function<I, P> getMin,
        Function<I, P> getMax
    ) {
        return ResourceCodecs.intervalCodec(pointCodec, lowerBoundName, upperBoundName, makeInterval, getMin, getMax);
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec) {
        return ResourceCodecs.compactListCodec(elementCodec, elementCodec.listOf());
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec, Codec<List<E>> listCodec) {
        return ResourceCodecs.compactListCodec(elementCodec, listCodec);
    }

    public static <E> MapCodec<E> retrieveContext(Function<DynamicOps<?>, DataResult<E>> getter) {
        class ContextRetrievalCodec extends MapCodec<E> {
            @Override
            public <T> RecordBuilder<T> encode(E input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return prefix;
            }

            @Override
            public <T> DataResult<E> decode(DynamicOps<T> ops, MapLike<T> input) {
                return getter.apply(ops);
            }

            @Override
            public String toString() {
                return "ContextRetrievalCodec[" + getter + "]";
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }
        }

        return new ContextRetrievalCodec();
    }

    public static <E> Codec<E> overrideLifecycle(Codec<E> codec, Function<E, Lifecycle> decodeLifecycle, Function<E, Lifecycle> encodeLifecycle) {
        return codec.mapResult(new ResultFunction<E>() {
            @Override
            public <T> DataResult<Pair<E, T>> apply(DynamicOps<T> ops, T input, DataResult<Pair<E, T>> a) {
                return a.result().map(r -> a.setLifecycle(decodeLifecycle.apply(r.getFirst()))).orElse(a);
            }

            @Override
            public <T> DataResult<T> coApply(DynamicOps<T> ops, E input, DataResult<T> t) {
                return t.setLifecycle(encodeLifecycle.apply(input));
            }

            @Override
            public String toString() {
                return "WithLifecycle[" + decodeLifecycle + " " + encodeLifecycle + "]";
            }
        });
    }

    public static <E> Codec<E> overrideLifecycle(Codec<E> codec, Function<E, Lifecycle> lifecycleGetter) {
        return overrideLifecycle(codec, lifecycleGetter, lifecycleGetter);
    }

    public static <K, V> ExtraCodecs.StrictUnboundedMapCodec<K, V> strictUnboundedMap(Codec<K> keyCodec, Codec<V> elementCodec) {
        return new ExtraCodecs.StrictUnboundedMapCodec<>(keyCodec, elementCodec);
    }

    public record StrictUnboundedMapCodec<K, V>(Codec<K> keyCodec, Codec<V> elementCodec) implements BaseMapCodec<K, V>, Codec<Map<K, V>> {
        @Override
        public <T> DataResult<Map<K, V>> decode(DynamicOps<T> ops, MapLike<T> input) {
            var read = new java.util.LinkedHashMap<K, V>();

            for (Pair<T, T> pair : input.entries().toList()) {
                DataResult<K> k = this.keyCodec().parse(ops, pair.getFirst());
                DataResult<V> v = this.elementCodec().parse(ops, pair.getSecond());
                DataResult<Pair<K, V>> entry = k.apply2stable(Pair::of, v);
                Optional<Error<Pair<K, V>>> error = entry.error();
                if (error.isPresent()) {
                    String errorMessage = error.get().message();
                    return DataResult.error(() -> k.result().isPresent() ? "Map entry '" + k.result().get() + "' : " + errorMessage : errorMessage);
                }

                if (!entry.result().isPresent()) {
                    return DataResult.error(() -> "Empty or invalid map contents are not allowed");
                }

                Pair<K, V> kvPair = entry.result().get();
                if (read.putIfAbsent(kvPair.getFirst(), kvPair.getSecond()) != null)
                    return DataResult.error(() -> "Duplicate map key " + kvPair.getFirst());
            }

            Map<K, V> elements = java.util.Collections.unmodifiableMap(read);
            return DataResult.success(elements);
        }

        @Override
        public <T> DataResult<Pair<Map<K, V>, T>> decode(DynamicOps<T> ops, T input) {
            return ops.getMap(input).setLifecycle(Lifecycle.stable()).flatMap(map -> this.decode(ops, (MapLike<T>)map)).map(r -> Pair.of((Map<K, V>)r, input));
        }

        public <T> DataResult<T> encode(Map<K, V> input, DynamicOps<T> ops, T prefix) {
            return this.encode(input, ops, ops.mapBuilder()).build(prefix);
        }

        @Override
        public String toString() {
            return "StrictUnboundedMapCodec[" + this.keyCodec + " -> " + this.elementCodec + "]";
        }
    }

    public static <M extends Map<?, ?>> Codec<M> nonEmptyMap(Codec<M> mapCodec) {
        return mapCodec.validate(map -> map.isEmpty() ? DataResult.error(() -> "Map must have contents") : DataResult.success(map));
    }
}
