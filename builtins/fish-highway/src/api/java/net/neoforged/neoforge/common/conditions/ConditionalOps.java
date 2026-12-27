package net.neoforged.neoforge.common.conditions;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/** Carries conditions through nested DFU codecs while retaining the caller's data format and registries. */
public final class ConditionalOps<T> implements DynamicOps<T>, RegistryOps.Context {
    public static final String DEFAULT_CONDITIONS_KEY = "neoforge:conditions";
    public static final String CONDITIONAL_VALUE_KEY = "neoforge:value";

    private static final Codec<Optional<Dynamic<?>>> FILTER = createConditionalCodec(Codec.PASSTHROUGH);

    private final DynamicOps<T> delegate;
    private final RegistryOps registries;
    private final ICondition.IContext context;

    public ConditionalOps(DynamicOps<T> ops, ICondition.IContext context) {
        this(ops, ops instanceof RegistryOps json ? json
                : ops instanceof RegistryOps.Context scoped ? scoped.registryContext() : null, context);
    }

    public ConditionalOps(DynamicOps<T> ops, HolderLookup.Provider registries, ICondition.IContext context) {
        this(ops, RegistryOps.forLookup(registries), context);
    }

    private ConditionalOps(DynamicOps<T> ops, RegistryOps registries, ICondition.IContext context) {
        this.delegate = Objects.requireNonNull(ops);
        this.registries = registries;
        this.context = Objects.requireNonNull(context);
    }

    @Override public RegistryOps registryContext() { return registries; }

    /** Strip the condition envelope before strict field checks, duplicate detection or reference resolution. */
    public Optional<T> filter(T input) {
        return ICondition.getWithConditionalCodec(FILTER, this, input).map(body -> body.convert(this).getValue());
    }

    public Optional<T> filter(T input, IntConsumer onSkipped) {
        var codec = new ConditionalCodec<>(Codec.PASSTHROUGH, DEFAULT_CONDITIONS_KEY, onSkipped);
        return ICondition.getWithWithConditionsCodec(codec, this, input).map(body -> body.convert(this).getValue());
    }

    public ICondition.IContext conditionContext() { return context; }

    public <U> ConditionalOps<U> withParent(DynamicOps<U> parent) {
        return new ConditionalOps<>(parent, registries, context);
    }

    private static ICondition.IContext contextOf(DynamicOps<?> ops) {
        return ops instanceof ConditionalOps<?> scoped ? scoped.context : ICondition.IContext.EMPTY;
    }

    public static MapCodec<ICondition.IContext> retrieveContext() {
        return new MapCodec<>() {
            @Override public <U> Stream<U> keys(DynamicOps<U> ops) { return Stream.empty(); }

            @Override public <U> DataResult<ICondition.IContext> decode(DynamicOps<U> ops, MapLike<U> input) {
                return DataResult.success(contextOf(ops));
            }

            @Override public <U> RecordBuilder<U> encode(ICondition.IContext value, DynamicOps<U> ops, RecordBuilder<U> prefix) {
                return prefix;
            }
        };
    }

    public static <A> Codec<Optional<A>> createConditionalCodec(Codec<A> owner) {
        return createConditionalCodec(owner, DEFAULT_CONDITIONS_KEY);
    }

    public static <A> Codec<Optional<A>> createConditionalCodec(Codec<A> owner, String key) {
        return createConditionalCodecWithConditions(owner, key).xmap(
                value -> value.map(WithConditions::carrier), value -> value.map(WithConditions::new));
    }

    public static <A> Codec<List<A>> decodeListWithElementConditions(Codec<A> owner) {
        return createConditionalCodec(owner).listOf().xmap(
                values -> values.stream().flatMap(Optional::stream).toList(),
                values -> values.stream().map(Optional::of).toList());
    }

    public static <A> Codec<Optional<WithConditions<A>>> createConditionalCodecWithConditions(Codec<A> owner) {
        return createConditionalCodecWithConditions(owner, DEFAULT_CONDITIONS_KEY);
    }

    public static <A> Codec<Optional<WithConditions<A>>> createConditionalCodecWithConditions(Codec<A> owner, String key) {
        if (key.isBlank() || CONDITIONAL_VALUE_KEY.equals(key))
            throw new IllegalArgumentException("Invalid conditions key: " + key);
        return new ConditionalCodec<>(Objects.requireNonNull(owner), key, ignored -> {});
    }

    private record ConditionalCodec<A>(Codec<A> owner, String key, IntConsumer onSkipped) implements Codec<Optional<WithConditions<A>>> {
        @Override
        public <U> DataResult<Pair<Optional<WithConditions<A>>, U>> decode(DynamicOps<U> ops, U input) {
            if (ops.compressMaps()) return DataResult.error(() -> "Conditions require uncompressed maps");
            var map = ops.getMap(input).result().orElse(null);
            if (map == null) return decodeBody(ops, input, List.of());
            U raw = map.get(key);
            if (raw == null) {
                // JsonOps maps both missing fields and explicit JSON null to null.
                if (hasKey(ops, map, key)) return DataResult.error(() -> key + " must be a list");
                return decodeBody(ops, input, List.of());
            }

            var parsed = ICondition.LIST_CODEC.parse(ops, raw);
            // DFU may return a partial list on error. Never run conditions or decode a body from that list.
            if (parsed.isError()) return DataResult.error(() -> key + ": " + parsed.error().orElseThrow().message());
            var conditions = parsed.getOrThrow();
            for (int i = 0; i < conditions.size(); i++) {
                try {
                    if (!conditions.get(i).test(contextOf(ops))) {
                        onSkipped.accept(i);
                        return DataResult.success(Pair.of(Optional.empty(), input));
                    }
                } catch (RuntimeException e) {
                    String message = key + "[" + i + "]: " + e;
                    return DataResult.error(() -> message);
                }
            }

            U wrapped = map.get(CONDITIONAL_VALUE_KEY);
            if (wrapped == null && hasKey(ops, map, CONDITIONAL_VALUE_KEY))
                return DataResult.error(() -> "Null " + CONDITIONAL_VALUE_KEY);
            if (wrapped != null && map.entries().limit(3).count() > 2)
                return DataResult.error(() -> "Cannot mix " + CONDITIONAL_VALUE_KEY + " with inline fields");
            return decodeBody(ops, wrapped == null ? ops.remove(input, key) : wrapped, conditions);
        }

        private <U> DataResult<Pair<Optional<WithConditions<A>>, U>> decodeBody(DynamicOps<U> ops, U body,
                                                                                List<ICondition> conditions) {
            return owner.decode(ops, body).map(result -> result.mapFirst(value ->
                    Optional.of(new WithConditions<>(conditions, value))));
        }

        private static <U> boolean hasKey(DynamicOps<U> ops, MapLike<U> map, String name) {
            U field = ops.createString(name);
            return map.entries().anyMatch(entry -> field.equals(entry.getFirst()));
        }

        @Override
        public <U> DataResult<U> encode(Optional<WithConditions<A>> input, DynamicOps<U> ops, U prefix) {
            if (ops.compressMaps()) return DataResult.error(() -> "Conditions require uncompressed maps");
            if (input.isEmpty()) return DataResult.error(() -> "Cannot encode a skipped value");
            var value = input.get();
            if (value.conditions().isEmpty()) return owner.encode(value.carrier(), ops, prefix);

            return owner.encodeStart(ops, value.carrier()).flatMap(body -> {
                var builder = ops.mapBuilder();
                builder.add(key, ICondition.LIST_CODEC.encodeStart(ops, value.conditions()));
                var fields = ops.getMap(body).result().orElse(null);
                if (fields == null) {
                    builder.add(CONDITIONAL_VALUE_KEY, body);
                } else {
                    if (hasKey(ops, fields, key) || hasKey(ops, fields, CONDITIONAL_VALUE_KEY))
                        return DataResult.error(() -> "Reserved condition field already present");
                    fields.entries().forEach(entry -> builder.add(entry.getFirst(), entry.getSecond()));
                }
                return builder.build(prefix);
            });
        }
    }

    @Override public T empty() { return delegate.empty(); }
    @Override public boolean compressMaps() { return delegate.compressMaps(); }
    @Override public <U> U convertTo(DynamicOps<U> target, T value) { return delegate.convertTo(target, value); }
    @Override public DataResult<Number> getNumberValue(T value) { return delegate.getNumberValue(value); }
    @Override public T createNumeric(Number value) { return delegate.createNumeric(value); }
    @Override public DataResult<Boolean> getBooleanValue(T value) { return delegate.getBooleanValue(value); }
    @Override public T createBoolean(boolean value) { return delegate.createBoolean(value); }
    @Override public DataResult<String> getStringValue(T value) { return delegate.getStringValue(value); }
    @Override public T createString(String value) { return delegate.createString(value); }
    @Override public DataResult<T> mergeToList(T list, T value) { return delegate.mergeToList(list, value); }
    @Override public DataResult<T> mergeToList(T list, List<T> values) { return delegate.mergeToList(list, values); }
    @Override public DataResult<T> mergeToMap(T map, T key, T value) { return delegate.mergeToMap(map, key, value); }
    @Override public DataResult<T> mergeToMap(T map, MapLike<T> values) { return delegate.mergeToMap(map, values); }
    @Override public DataResult<Stream<Pair<T, T>>> getMapValues(T value) { return delegate.getMapValues(value); }
    @Override public DataResult<MapLike<T>> getMap(T value) { return delegate.getMap(value); }
    @Override public T createMap(Stream<Pair<T, T>> entries) { return delegate.createMap(entries); }
    @Override public DataResult<Stream<T>> getStream(T value) { return delegate.getStream(value); }
    @Override public T createList(Stream<T> values) { return delegate.createList(values); }
    @Override public T remove(T value, String key) { return delegate.remove(value, key); }
    @Override public DataResult<ByteBuffer> getByteBuffer(T value) { return delegate.getByteBuffer(value); }
    @Override public T createByteList(ByteBuffer values) { return delegate.createByteList(values); }
    @Override public DataResult<IntStream> getIntStream(T value) { return delegate.getIntStream(value); }
    @Override public T createIntList(IntStream values) { return delegate.createIntList(values); }
    @Override public DataResult<LongStream> getLongStream(T value) { return delegate.getLongStream(value); }
    @Override public T createLongList(LongStream values) { return delegate.createLongList(values); }
}
