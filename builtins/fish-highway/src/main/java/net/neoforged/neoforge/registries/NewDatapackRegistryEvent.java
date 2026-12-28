package net.neoforged.neoforge.registries;

import java.util.function.Consumer;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.builtin.highway.game.reload.DatapackRegistries;

/** Declares server data tables once, before data map types are collected. */
public final class NewDatapackRegistryEvent extends Event implements IModBusEvent {
    private final DatapackRegistries tables;
    private final String owner;

    public NewDatapackRegistryEvent(DatapackRegistries tables, String owner) {
        this.tables = tables;
        this.owner = owner;
    }

    public <T> void worldRegistry(ResourceKey<Registry<T>> key, Codec<T> codec) {
        worldRegistry(key, codec, null);
    }

    public <T> void worldRegistry(ResourceKey<Registry<T>> key, Codec<T> codec, Codec<T> networkCodec) {
        this.<T>worldRegistry(builder -> {
            builder.key(key).codec(codec);
            if (networkCodec != null) builder.networkCodec(networkCodec);
        });
    }

    public <T> void reloadableRegistry(ResourceKey<Registry<T>> key, Codec<T> codec) {
        this.<T>reloadableRegistry(builder -> builder.key(key).codec(codec));
    }

    public <T> void worldRegistry(Consumer<DatapackRegistryBuilder<T>> configure) {
        declare(false, configure);
    }

    public <T> void reloadableRegistry(Consumer<DatapackRegistryBuilder<T>> configure) {
        declare(true, configure);
    }

    private <T> void declare(boolean reloadable, Consumer<DatapackRegistryBuilder<T>> configure) {
        var builder = new DatapackRegistryBuilder<T>(reloadable);
        configure.accept(builder);
        tables.add(owner, builder.key, builder.codec, builder.network, reloadable, builder.validator, builder.configurator);
    }
}
