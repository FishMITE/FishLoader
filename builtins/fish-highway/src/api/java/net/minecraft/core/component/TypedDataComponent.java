package net.minecraft.core.component;

import java.util.Objects;

public record TypedDataComponent<T>(DataComponentType<T> type, T value) {
    public TypedDataComponent {
        Objects.requireNonNull(type);
        Objects.requireNonNull(value);
    }
}
