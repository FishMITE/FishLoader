package net.minecraft.world.level.storage.loot.entries;

import com.mojang.datafixers.Products;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.predicates.ConditionUserBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditions;

public abstract class LootPoolEntryContainer implements ComposableEntryContainer {
    protected final List<LootItemCondition> conditions;
    private final Predicate<LootContext> compositeCondition;

    protected LootPoolEntryContainer(List<LootItemCondition> conditions) {
        this.conditions = List.copyOf(conditions);
        this.compositeCondition = LootItemConditions.andConditions(this.conditions);
    }

    protected static <T extends LootPoolEntryContainer> Products.P1<RecordCodecBuilder.Mu<T>, List<LootItemCondition>>
    commonFields(RecordCodecBuilder.Instance<T> instance) {
        return instance.group(
                LootItemCondition.DIRECT_CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(e -> e.conditions)
        );
    }

    protected final boolean canRun(LootContext context) {
        return compositeCondition.test(context);
    }

    public void validate(ValidationContext context) {
        for (int i = 0; i < conditions.size(); i++) {
            conditions.get(i).validate(context.forChild(".condition[" + i + "]"));
        }
    }

    public abstract LootPoolEntryType getType();

    public abstract static class Builder<T extends Builder<T>> implements ConditionUserBuilder<T> {
        private final List<LootItemCondition> conditions = new ArrayList<>();

        protected abstract T getThis();

        @Override
        public T when(LootItemCondition.Builder condition) {
            conditions.add(condition.build());
            return getThis();
        }

        @Override public final T unwrap() { return getThis(); }

        protected List<LootItemCondition> getConditions() { return List.copyOf(conditions); }

        public AlternativesEntry.Builder otherwise(Builder<?> other) {
            return new AlternativesEntry.Builder(this, other);
        }

        public EntryGroup.Builder append(Builder<?> other) {
            return new EntryGroup.Builder(this, other);
        }

        public SequentialEntry.Builder then(Builder<?> other) {
            return new SequentialEntry.Builder(this, other);
        }

        public abstract LootPoolEntryContainer build();
    }
}
