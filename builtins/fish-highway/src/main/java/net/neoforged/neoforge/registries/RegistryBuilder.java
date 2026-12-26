package net.neoforged.neoforge.registries;

import java.util.Objects;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/** Static, local registry. Numeric IDs are valid only for the current runtime. */
public final class RegistryBuilder<T> {
    private final ResourceKey<? extends Registry<T>> key;
    private int maxId = Integer.MAX_VALUE;

    public RegistryBuilder(ResourceKey<? extends Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
    }

    public RegistryBuilder<T> maxId(int maxId) {
        if (maxId < 0) throw new IllegalArgumentException("Negative registry max ID");
        this.maxId = maxId;
        return this;
    }

    public Registry<T> create() {
        int limit = maxId;
        return new MappedRegistry<T>(key) {
            @Override
            protected int idForRegistration(T value) {
                if (size() > limit) throw new IllegalStateException("Registry full " + key());
                return size();
            }
        };
    }
}
