package net.minecraft.core;

import net.minecraft.resources.ResourceKey;

public interface WritableRegistry<T> extends Registry<T> {
    /** Check the key before invoking a factory with side effects. */
    void validateWrite(ResourceKey<T> key);

    void register(ResourceKey<T> key, T value);
}
