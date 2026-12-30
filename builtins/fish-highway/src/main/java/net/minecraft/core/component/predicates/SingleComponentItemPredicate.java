package net.minecraft.core.component.predicates;

import net.minecraft.core.component.*;

public interface SingleComponentItemPredicate<T> extends DataComponentPredicate {
    DataComponentType<T> componentType();
    boolean matches(T value);

    @Override default boolean matches(DataComponentGetter components) {
        T value = components.get(componentType());
        return value != null && matches(value);
    }

    @Override default boolean covers(DataComponentType<?> component) {
        return component == componentType();
    }
}
