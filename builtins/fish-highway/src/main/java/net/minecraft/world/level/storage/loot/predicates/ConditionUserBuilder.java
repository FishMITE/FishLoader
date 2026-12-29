package net.minecraft.world.level.storage.loot.predicates;

import java.util.function.Function;

public interface ConditionUserBuilder<T extends ConditionUserBuilder<T>> {
    T when(LootItemCondition.Builder condition);

    default <E> T when(Iterable<E> items, Function<E, LootItemCondition.Builder> factory) {
        T self = unwrap();
        for (E item : items) self = self.when(factory.apply(item));
        return self;
    }

    T unwrap();
}
