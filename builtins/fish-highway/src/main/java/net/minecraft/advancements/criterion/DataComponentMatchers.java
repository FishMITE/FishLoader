package net.minecraft.advancements.criterion;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.core.component.predicates.*;
import net.minecraft.core.component.predicates.DataComponentPredicate.Type;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;

public record DataComponentMatchers(DataComponentExactPredicate exact, Map<Type<?>, DataComponentPredicate> partial) implements java.util.function.Predicate<DataComponentGetter> {
    public static final DataComponentMatchers ANY = new DataComponentMatchers(DataComponentExactPredicate.EMPTY, Map.of());
    public static final Codec<DataComponentMatchers> PREDICATES = DataComponentPredicate.CODEC.comapFlatMap(
            values -> DataResult.success(new DataComponentMatchers(DataComponentExactPredicate.EMPTY, values)),
            DataComponentMatchers::partial).validate(m -> m.exact.isEmpty() ? DataResult.success(m)
                    : DataResult.error(() -> "Exact requirements belong under components"));
    public static final MapCodec<DataComponentMatchers> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DataComponentExactPredicate.CODEC.optionalFieldOf("components", DataComponentExactPredicate.EMPTY)
                    .forGetter(DataComponentMatchers::exact),
            DataComponentPredicate.CODEC.optionalFieldOf("predicates", Map.of()).forGetter(DataComponentMatchers::partial)
    ).apply(i, DataComponentMatchers::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentMatchers> STREAM_CODEC =
            StreamCodec.composite(DataComponentExactPredicate.STREAM_CODEC, DataComponentMatchers::exact,
                    DataComponentPredicate.STREAM_CODEC, DataComponentMatchers::partial, DataComponentMatchers::new);

    public DataComponentMatchers {
        Objects.requireNonNull(exact);
        partial = Collections.unmodifiableMap(new LinkedHashMap<>(partial));
        if (partial.size() > DataComponentPredicate.MAX_PREDICATES)
            throw new IllegalArgumentException("Too many component predicates");
        partial.forEach(Type::check);
    }

    public boolean isEmpty() { return exact.isEmpty() && partial.isEmpty(); }
    @Override public boolean test(DataComponentGetter values) {
        if (values == null) return isEmpty();
        if (!exact.test(values)) return false;
        for (var predicate : partial.values()) if (!predicate.matches(values)) return false;
        return true;
    }
    public boolean test(DataComponentGetter values, HolderLookup.Provider registries) {
        if (values == null) return isEmpty();
        if (!exact.test(values)) return false;
        for (var predicate : partial.values()) if (!predicate.matches(values, registries)) return false;
        return true;
    }

    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private final DataComponentExactPredicate.Builder exact = DataComponentExactPredicate.builder();
        private final Map<Type<?>, DataComponentPredicate> partial = new LinkedHashMap<>();

        public static Builder components() { return builder(); }
        public Builder exact(DataComponentExactPredicate values) { exact.add(values); return this; }
        public <T> Builder exact(DataComponentType<T> type, T value) { exact.expect(type, value); return this; }
        public Builder any(DataComponentType<?> type) { return partial(new AnyValue.Type(type), new AnyValue(type)); }
        public <T extends DataComponentPredicate> Builder partial(Type<T> type, T predicate) {
            type.check(predicate);
            if (partial.size() >= DataComponentPredicate.MAX_PREDICATES)
                throw new IllegalArgumentException("Too many component predicates");
            if (partial.putIfAbsent(type, predicate) != null)
                throw new IllegalArgumentException("Duplicate component predicate");
            return this;
        }
        public <P> Builder matching(ComponentValuePredicate.Type<P> type, P condition) {
            return partial(type, type.matching(condition));
        }
        public <P extends DataComponentPredicate> Builder partial(DataComponentPredicate.Single<P> single) {
            return partial(single.type(), single.predicate());
        }
        public Builder enchantments(List<EnchantmentPredicate> values) {
            return partial(DataComponentPredicates.ENCHANTMENTS, new EnchantmentsPredicate.Enchantments(values));
        }
        public Builder storedEnchantments(List<EnchantmentPredicate> values) {
            return partial(DataComponentPredicates.STORED_ENCHANTMENTS, new EnchantmentsPredicate.StoredEnchantments(values));
        }
        public Builder damage(MinMaxBounds.Ints damage, MinMaxBounds.Ints durability) {
            return partial(DataComponentPredicates.DAMAGE, new DamagePredicate(durability, damage));
        }
        public Builder customData(NbtPredicate nbt) {
            return partial(DataComponentPredicates.CUSTOM_DATA, new CustomDataPredicate(nbt));
        }
        public DataComponentMatchers build() {
            var values = exact.build();
            return values.isEmpty() && partial.isEmpty() ? ANY : new DataComponentMatchers(values, partial);
        }
    }
}
