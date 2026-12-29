package net.minecraft.core.component;

/** A stack shares its item's immutable prototype until the first write. */
public interface MutableDataComponentHolder extends DataComponentHolder {
    DataComponentMap highway$view();
    PatchedDataComponentMap highway$mutable();

    @Override
    default DataComponentMap getComponents() {
        return highway$view();
    }

    default <T> T set(DataComponentType<T> type, T value) {
        return highway$mutable().set(type, value);
    }

    default <T> T remove(DataComponentType<T> type) {
        return highway$mutable().remove(type);
    }

    default <T> T update(DataComponentType<T> type, T fallback, java.util.function.UnaryOperator<T> operation) {
        return set(type, operation.apply(getOrDefault(type, fallback)));
    }

    default <T, U> T update(DataComponentType<T> type, T fallback, U arg,
                            java.util.function.BiFunction<T, U, T> operation) {
        return set(type, operation.apply(getOrDefault(type, fallback), arg));
    }

    default void applyComponents(DataComponentMap values) {
        var patch = DataComponentPatch.builder();
        for (var entry : values) patch.set(entry);
        applyComponents(patch.build());
    }

    default DataComponentMap getPrototype() {
        var values = getComponents();
        return values instanceof PatchedDataComponentMap map ? map.prototype() : values;
    }

    default boolean isComponentsPatchEmpty() { return getComponentsPatch().isEmpty(); }

    default boolean hasNonDefault(DataComponentType<?> type) { return getComponentsPatch().isPatched(type); }

    default void restoreComponents(DataComponentPatch patch) { highway$mutable().restorePatch(patch); }

    default void resetComponent(DataComponentType<?> type) {
        var patch = getComponentsPatch();
        if (patch.isPatched(type)) restoreComponents(patch.without(type));
    }

    default <T> T set(TypedDataComponent<T> value) { return set(value.type(), value.value()); }

    default DataComponentPatch getComponentsPatch() {
        return getComponents() instanceof PatchedDataComponentMap map ? map.asPatch() : DataComponentPatch.EMPTY;
    }

    default void applyComponents(DataComponentPatch patch) {
        if (!patch.isEmpty()) highway$mutable().applyPatch(patch);
    }
}
