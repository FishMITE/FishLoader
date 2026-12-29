package net.minecraft.core.component.predicates;

import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface DataComponentPredicate {
    Codec<Map<Type<?>, DataComponentPredicate>> CODEC = Codec.dispatchedMap(Type.CODEC, Type::codec);
    StreamCodec<RegistryFriendlyByteBuf, Map<Type<?>, DataComponentPredicate>> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    StreamCodec<RegistryFriendlyByteBuf, Single<?>> SINGLE_STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(singleCodec("type").codec());

    static MapCodec<Single<?>> singleCodec(String key) {
        return Type.CODEC.dispatchMap(key, Single::type, Type::wrappedCodec);
    }

    boolean matches(DataComponentGetter components);

    default boolean matches(DataComponentGetter components, HolderLookup.Provider registries) {
        return matches(components);
    }

    interface Type<T extends DataComponentPredicate> {
        Codec<Type<?>> CODEC = Codec.STRING.flatXmap(DataComponentPredicates::decodeKey, DataComponentPredicates::encodeKey);
        Codec<T> codec();
        default MapCodec<Single<T>> wrappedCodec() {
            return codec().fieldOf("value").xmap(value -> new Single<>(this, value), Single::predicate);
        }
    }

    /** The same definition can be used in data generation and registered under its declared id. */
    record NamedType<T extends DataComponentPredicate>(Identifier id, Codec<T> codec) implements Type<T> {
        public NamedType {
            Objects.requireNonNull(id);
            Objects.requireNonNull(codec);
        }
    }

    /** Registry identity distinguishes two extensions even when they share a codec. */
    final class ConcreteType<T extends DataComponentPredicate> implements Type<T> {
        private final Codec<T> codec;
        public ConcreteType(Codec<T> codec) { this.codec = Objects.requireNonNull(codec); }
        @Override public Codec<T> codec() { return codec; }
    }

    record Single<T extends DataComponentPredicate>(Type<T> type, T predicate) {
        public Single {
            Objects.requireNonNull(type);
            Objects.requireNonNull(predicate);
        }
    }
}
