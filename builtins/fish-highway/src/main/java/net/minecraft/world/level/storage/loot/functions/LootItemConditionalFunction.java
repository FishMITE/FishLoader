package net.minecraft.world.level.storage.loot.functions;

import com.mojang.datafixers.Products;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.predicates.ConditionUserBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditions;

public abstract class LootItemConditionalFunction implements LootItemFunction {
    protected final List<LootItemCondition> predicates;
    private final Predicate<LootContext> compositePredicates;

    protected LootItemConditionalFunction(List<LootItemCondition> predicates) {
        this.predicates = List.copyOf(predicates);
        this.compositePredicates = LootItemConditions.andConditions(this.predicates);
    }

    protected static <T extends LootItemConditionalFunction> Products.P1<RecordCodecBuilder.Mu<T>, List<LootItemCondition>>
    commonFields(RecordCodecBuilder.Instance<T> instance) {
        return instance.group(
                LootItemCondition.DIRECT_CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(f -> f.predicates)
        );
    }

    @Override
    public final ItemStack apply(ItemStack stack, LootContext context) {
        return compositePredicates.test(context) ? run(stack, context) : stack;
    }

    protected abstract ItemStack run(ItemStack stack, LootContext context);

    @Override
    public void validate(ValidationContext context) {
        LootItemFunction.super.validate(context);
        for (int i = 0; i < predicates.size(); i++) {
            predicates.get(i).validate(context.forChild(".conditions[" + i + "]"));
        }
    }

    protected static Builder<?> simpleBuilder(Function<List<LootItemCondition>, LootItemFunction> constructor) {
        return new DummyBuilder(constructor);
    }

    public abstract static class Builder<T extends Builder<T>> implements LootItemFunction.Builder, ConditionUserBuilder<T> {
        private final List<LootItemCondition> conditions = new ArrayList<>();

        @Override
        public T when(LootItemCondition.Builder condition) {
            conditions.add(condition.build());
            return getThis();
        }

        @Override public final T unwrap() { return getThis(); }
        protected abstract T getThis();
        protected List<LootItemCondition> getConditions() { return List.copyOf(conditions); }
    }

    private static final class DummyBuilder extends Builder<DummyBuilder> {
        private final Function<List<LootItemCondition>, LootItemFunction> constructor;
        DummyBuilder(Function<List<LootItemCondition>, LootItemFunction> constructor) { this.constructor = constructor; }
        @Override protected DummyBuilder getThis() { return this; }
        @Override public LootItemFunction build() { return constructor.apply(getConditions()); }
    }
}
