package net.minecraft.network.syncher;

import net.minecraft.DataWatcher;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/** A typed view of an existing R196 metadata codec. */
public final class EntityDataSerializer<T> {
    final String name;
    private final Function<T, Object> encode;
    private final BiFunction<DataWatcher, Integer, T> read;

    EntityDataSerializer(String name, Function<T, Object> encode, BiFunction<DataWatcher, Integer, T> read) {
        this.name = name;
        this.encode = encode;
        this.read = read;
    }

    Object encode(T value) { return encode.apply(this == EntityDataSerializers.ITEM_STACK ? value : Objects.requireNonNull(value)); }
    T read(DataWatcher watcher, int slot) { return read.apply(watcher, slot); }
}
