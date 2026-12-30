package net.minecraft.core.component;

/** Read access shared by holders, immutable maps and predicate inputs. */
public interface DataComponentGetter {
    <T> T get(DataComponentType<? extends T> type);

    default boolean has(DataComponentType<?> type) { return get(type) != null; }

    default <T> T getOrDefault(DataComponentType<? extends T> type, T fallback) {
        T value = get(type);
        return value != null ? value : fallback;
    }

    default <T> TypedDataComponent<T> getTyped(DataComponentType<T> type) {
        T value = get(type);
        return value == null ? null : new TypedDataComponent<>(type, value);
    }
}
