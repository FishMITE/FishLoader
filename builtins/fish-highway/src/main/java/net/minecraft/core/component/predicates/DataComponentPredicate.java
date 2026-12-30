package net.minecraft.core.component.predicates;

import com.mojang.serialization.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface DataComponentPredicate {
    int MAX_PREDICATES = 64;

    Codec<Map<Type<?>, DataComponentPredicate>> CODEC =
            Codec.<Type<?>, DataComponentPredicate>dispatchedMap(Type.CODEC, Type::codec).validate(values -> {
                if (values.size() > MAX_PREDICATES) return DataResult.error(() -> "Too many component predicates");
                for (var entry : values.entrySet())
                    if (!entry.getKey().accepts(entry.getValue()))
                        return DataResult.error(() -> "Mismatched predicate for " + entry.getKey());
                return DataResult.success(values);
            });
    StreamCodec<RegistryFriendlyByteBuf, Single<?>> SINGLE_STREAM_CODEC = StreamCodec.ofChecked(
            (buf, single) -> single.write(buf), buf -> Type.STREAM_CODEC.decode(buf).singleStreamCodec().decode(buf));

    StreamCodec<RegistryFriendlyByteBuf, Map<Type<?>, DataComponentPredicate>> STREAM_CODEC =
            StreamCodec.ofChecked((buf, predicates) -> {
                if (predicates.size() > MAX_PREDICATES) throw new IOException("Too many component predicates");
                ByteBufCodecs.IO_VAR_INT.encode(buf, predicates.size());
                for (var entry : predicates.entrySet())
                    SINGLE_STREAM_CODEC.encode(buf, Single.fromEntry(entry));
            }, buf -> {
                int count = ByteBufCodecs.IO_VAR_INT.decode(buf);
                if (count < 0 || count > MAX_PREDICATES) throw new IOException("Invalid predicate count " + count);
                var values = new LinkedHashMap<Type<?>, DataComponentPredicate>();
                for (int i = 0; i < count; i++) {
                    var single = SINGLE_STREAM_CODEC.decode(buf);
                    if (values.putIfAbsent(single.type(), single.predicate()) != null)
                        throw new IOException("Duplicate component predicate");
                }
                return Collections.unmodifiableMap(values);
            });

    static MapCodec<Single<?>> singleCodec(String key) {
        return Type.CODEC.dispatchMap(key, Single::type, Type::wrappedCodec);
    }

    boolean matches(DataComponentGetter components);

    /** Component keys accounted for by this condition in exhaustive item and fluid ingredients. */
    default boolean covers(net.minecraft.core.component.DataComponentType<?> component) { return false; }

    default boolean matches(DataComponentGetter components, HolderLookup.Provider registries) {
        return matches(components);
    }

    interface Type<T extends DataComponentPredicate> {
        Codec<Type<?>> CODEC = Codec.STRING.flatXmap(DataComponentPredicates::decodeKey, DataComponentPredicates::encodeKey);
        StreamCodec<RegistryFriendlyByteBuf, Type<?>> STREAM_CODEC = StreamCodec.ofChecked((buf, type) -> {
            ByteBufCodecs.BOOL.encode(buf, type instanceof AnyValue.Type);
            buf.writeIdentifier(DataComponentPredicates.name(type).getOrThrow(IOException::new));
        }, buf -> {
            boolean presence = ByteBufCodecs.BOOL.decode(buf);
            var id = buf.readIdentifier();
            var type = DataComponentPredicates.decodeKey((presence ? "?" : "") + id).getOrThrow(IOException::new);
            if (!presence && type instanceof AnyValue.Type) throw new IOException("Unknown predicate " + id);
            return type;
        });

        Codec<T> codec();
        boolean accepts(DataComponentPredicate predicate);

        default void check(DataComponentPredicate predicate) {
            if (!accepts(Objects.requireNonNull(predicate)))
                throw new IllegalArgumentException("Mismatched component predicate " + predicate.getClass().getName());
        }

        default StreamCodec<RegistryFriendlyByteBuf, Single<T>> singleStreamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(codec()).map(value -> new Single<>(this, value), Single::predicate);
        }
        default MapCodec<Single<T>> wrappedCodec() {
            return codec().fieldOf("value").xmap(value -> new Single<>(this, value), Single::predicate);
        }
    }

    /** The same definition can be used in data generation and registered under its declared id. */
    record NamedType<T extends DataComponentPredicate>(Identifier id, Class<T> valueClass, Codec<T> codec) implements Type<T> {
        @Override public boolean accepts(DataComponentPredicate predicate) { return valueClass.isInstance(predicate); }
        public NamedType {
            Objects.requireNonNull(id);
            Objects.requireNonNull(valueClass);
            Objects.requireNonNull(codec);
        }
    }

    /** Registry identity distinguishes two extensions even when they share a codec. */
    final class ConcreteType<T extends DataComponentPredicate> implements Type<T> {
        private final Codec<T> codec;
        private final Class<T> valueClass;
        private final java.util.function.Predicate<T> binding;

        public ConcreteType(Class<T> valueClass, Codec<T> codec) { this(valueClass, codec, value -> true); }

        public ConcreteType(Class<T> valueClass, Codec<T> codec, java.util.function.Predicate<T> binding) {
            this.valueClass = Objects.requireNonNull(valueClass);
            this.codec = Objects.requireNonNull(codec);
            this.binding = Objects.requireNonNull(binding);
        }

        @Override public boolean accepts(DataComponentPredicate predicate) {
            return valueClass.isInstance(predicate) && binding.test(valueClass.cast(predicate));
        }
        @Override public Codec<T> codec() { return codec; }
    }

    record Single<T extends DataComponentPredicate>(Type<T> type, T predicate) {
        @SuppressWarnings("unchecked")
        private static <P extends DataComponentPredicate> Single<P> fromEntry(Map.Entry<Type<?>, P> entry) {
            return new Single<>((Type<P>) entry.getKey(), entry.getValue());
        }

        private void write(RegistryFriendlyByteBuf buf) throws IOException {
            Type.STREAM_CODEC.encode(buf, type);
            type.singleStreamCodec().encode(buf, this);
        }

        public Single {
            Objects.requireNonNull(type).check(predicate);
        }
    }
}
