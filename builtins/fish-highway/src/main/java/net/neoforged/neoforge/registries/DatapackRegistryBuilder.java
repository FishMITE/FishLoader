package net.neoforged.neoforge.registries;

import com.mojang.serialization.Codec;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.resources.RegistryValidator;
import net.minecraft.resources.ResourceKey;

public final class DatapackRegistryBuilder<T> {
    final boolean reloadable;
    ResourceKey<Registry<T>> key;
    Codec<T> codec;
    Codec<T> network;
    RegistryValidator<T> validator = RegistryValidator.none();
    Consumer<RegistryBuilder<T>> configurator = builder -> {};

    DatapackRegistryBuilder(boolean reloadable) { this.reloadable = reloadable; }

    public DatapackRegistryBuilder<T> key(ResourceKey<Registry<T>> key) {
        this.key = Objects.requireNonNull(key);
        return this;
    }

    public DatapackRegistryBuilder<T> codec(Codec<T> codec) {
        this.codec = Objects.requireNonNull(codec);
        return this;
    }

    public DatapackRegistryBuilder<T> networkCodec(Codec<T> codec) {
        if (reloadable) throw new IllegalArgumentException("Reloadable registries cannot be synced");
        network = Objects.requireNonNull(codec);
        return this;
    }

    public DatapackRegistryBuilder<T> validator(RegistryValidator<T> validator) {
        this.validator = Objects.requireNonNull(validator);
        return this;
    }

    public DatapackRegistryBuilder<T> configurator(Consumer<RegistryBuilder<T>> configurator) {
        this.configurator = Objects.requireNonNull(configurator);
        return this;
    }
}
