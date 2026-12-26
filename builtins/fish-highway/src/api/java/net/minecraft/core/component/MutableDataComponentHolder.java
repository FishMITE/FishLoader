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

    default DataComponentPatch getComponentsPatch() {
        return getComponents() instanceof PatchedDataComponentMap map ? map.asPatch() : DataComponentPatch.EMPTY;
    }

    default void applyComponents(DataComponentPatch patch) {
        if (!patch.isEmpty()) highway$mutable().applyPatch(patch);
    }
}
