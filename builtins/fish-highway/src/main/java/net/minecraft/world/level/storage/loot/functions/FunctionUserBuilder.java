package net.minecraft.world.level.storage.loot.functions;

import java.util.Arrays;
import java.util.function.Function;

public interface FunctionUserBuilder<T extends FunctionUserBuilder<T>> {
    T apply(LootItemFunction.Builder function);

    default <E> T apply(Iterable<E> items, Function<E, LootItemFunction.Builder> factory) {
        T self = unwrap();
        for (E item : items) self = self.apply(factory.apply(item));
        return self;
    }

    default <E> T apply(E[] items, Function<E, LootItemFunction.Builder> factory) {
        return apply(Arrays.asList(items), factory);
    }

    T unwrap();
}
