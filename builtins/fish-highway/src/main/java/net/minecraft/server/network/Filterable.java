package net.minecraft.server.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

public record Filterable<T>(T raw, Optional<T> filtered) {
    public static <T> Filterable<T> passThrough(T raw) { return new Filterable<>(raw, Optional.empty()); }
    public T get(boolean filter) { return filter ? filtered.orElse(raw) : raw; }

    public static <T> Codec<Filterable<T>> codec(Codec<T> value) {
        Codec<Filterable<T>> full = RecordCodecBuilder.create(i -> i.group(
                value.fieldOf("raw").forGetter(Filterable::raw),
                value.optionalFieldOf("filtered").forGetter(Filterable::filtered)
        ).apply(i, Filterable::new));
        return Codec.withAlternative(full, value, Filterable::passThrough);
    }
}
