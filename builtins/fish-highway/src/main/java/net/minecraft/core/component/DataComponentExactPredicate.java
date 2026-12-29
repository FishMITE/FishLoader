package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.neoforged.neoforge.common.crafting.IngredientComponents;

public record DataComponentExactPredicate(DataComponentPatch asPatch) implements Predicate<DataComponentGetter> {
    public static final DataComponentExactPredicate EMPTY = new DataComponentExactPredicate(DataComponentPatch.EMPTY);
    public static final Codec<DataComponentExactPredicate> CODEC = IngredientComponents.CODEC.comapFlatMap(
            patch -> hasRemoval(patch) ? DataResult.error(() -> "Exact predicates require present values")
                    : DataResult.success(new DataComponentExactPredicate(patch)), DataComponentExactPredicate::asPatch);
    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentExactPredicate> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    private static boolean hasRemoval(DataComponentPatch patch) {
        return patch.entrySet().stream().anyMatch(entry -> entry.getValue().isEmpty());
    }

    public DataComponentExactPredicate {
        if (hasRemoval(asPatch)) throw new IllegalArgumentException("Cannot require a removal as a value");
    }

    public static Builder builder() { return new Builder(); }
    public static <T> DataComponentExactPredicate expect(DataComponentType<T> type, T value) {
        return builder().expect(type, value).build();
    }
    public static DataComponentExactPredicate allOf(DataComponentMap values) {
        return new DataComponentExactPredicate(IngredientComponents.copy(values));
    }
    public static DataComponentExactPredicate someOf(DataComponentMap values, DataComponentType<?>... types) {
        var builder = builder();
        for (var type : types) if (values.has(type)) builder.expect(values.getTyped(type));
        return builder.build();
    }
    public boolean isEmpty() { return asPatch.isEmpty(); }
    public boolean alwaysMatches() { return isEmpty(); }
    @Override public boolean test(DataComponentGetter actual) {
        for (var entry : asPatch.entrySet())
            if (!entry.getValue().orElseThrow().equals(actual.get(entry.getKey()))) return false;
        return true;
    }

    public static final class Builder {
        private final DataComponentMap.Builder values = DataComponentMap.builder();
        public <T> Builder expect(DataComponentType<T> type, T value) {
            if (values.get(type) != null) throw new IllegalArgumentException("Duplicate component expectation");
            values.set(type, value);
            return this;
        }
        public <T> Builder expect(TypedDataComponent<T> entry) { return expect(entry.type(), entry.value()); }
        public Builder add(DataComponentExactPredicate predicate) {
            for (var type : predicate.asPatch.keySet()) copy(type, predicate.asPatch);
            return this;
        }
        private <T> void copy(DataComponentType<T> type, DataComponentPatch patch) {
            expect(type, patch.get(type).orElseThrow());
        }
        public DataComponentExactPredicate build() { return allOf(values.build()); }
    }
}
