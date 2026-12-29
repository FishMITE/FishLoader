package net.minecraft.world.level.storage.loot.entries;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.function.Function;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class AlternativesEntry extends CompositeEntryBase {
    public static final MapCodec<AlternativesEntry> CODEC = createCodec(AlternativesEntry::new);

    private AlternativesEntry(List<LootPoolEntryContainer> children, List<LootItemCondition> conditions) {
        super(children, conditions);
    }

    @Override
    protected ComposableEntryContainer compose(List<? extends ComposableEntryContainer> children) {
        return switch (children.size()) {
            case 0 -> ComposableEntryContainer.ALWAYS_FALSE;
            case 1 -> children.getFirst();
            default -> (ctx, out) -> {
                for (var child : children) if (child.expand(ctx, out)) return true;
                return false;
            };
        };
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        for (int i = 0; i < children.size() - 1; i++) {
            if (children.get(i).conditions.isEmpty()) {
                context.reportProblem("Unreachable entry at index " + (i + 1) + " in alternatives");
            }
        }
    }

    @Override public LootPoolEntryType getType() { return LootRegistries.ALTERNATIVES; }

    public static Builder alternatives(LootPoolEntryContainer.Builder<?>... entries) { return new Builder(entries); }
    public static <E> Builder alternatives(Collection<E> items, Function<E, LootPoolEntryContainer.Builder<?>> factory) {
        var b = new Builder();
        for (E e : items) b.otherwise(factory.apply(e));
        return b;
    }

    public static final class Builder extends LootPoolEntryContainer.Builder<Builder> {
        private final List<LootPoolEntryContainer> entries = new ArrayList<>();
        public Builder(LootPoolEntryContainer.Builder<?>... entries) {
            for (var e : entries) this.entries.add(e.build());
        }
        @Override public Builder otherwise(LootPoolEntryContainer.Builder<?> other) {
            entries.add(other.build());
            return this;
        }
        @Override protected Builder getThis() { return this; }
        @Override public LootPoolEntryContainer build() { return new AlternativesEntry(entries, getConditions()); }
    }
}
