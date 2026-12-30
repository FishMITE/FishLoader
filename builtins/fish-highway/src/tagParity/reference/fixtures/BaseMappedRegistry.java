package net.neoforged.neoforge.registries;

import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.holdersets.AnyHolderSet;

/** Supply the complete-set lookup normally provided by the NeoForge registry layer. */
public final class BaseMappedRegistry<T> extends MappedRegistry<T> {
    private final AnyHolderSet<T> complete = new AnyHolderSet<>(this);

    public BaseMappedRegistry(ResourceKey<Registry<T>> key) {
        super(key, Lifecycle.stable());
    }

    @Override public Optional<AnyHolderSet<T>> getCompleteHolderSet() {
        return Optional.of(complete);
    }
}
