package net.minecraft.core.component.predicates;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import java.util.*;

final class PredicateCodecs {
    private PredicateCodecs() {}

    static <T extends Enum<T>> Codec<T> enumeration(Class<T> type) {
        return Codec.STRING.comapFlatMap(name -> {
            for (T value : type.getEnumConstants())
                if (value.name().equalsIgnoreCase(name)) return DataResult.success(value);
            return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + name);
        }, value -> value.name().toLowerCase(Locale.ROOT));
    }

    // Ignoring a misspelled optional field would silently turn a restriction into a wildcard.
    static <T> Codec<T> fields(MapCodec<T> codec) {
        var names = codec.keys(JsonOps.INSTANCE).map(k -> k.getAsString()).collect(java.util.stream.Collectors.toSet());
        return Codec.of(codec.codec(), new Decoder<T>() {
            @Override public <N> DataResult<Pair<T,N>> decode(DynamicOps<N> ops, N input) {
                return ops.getMap(input).flatMap(map -> {
                    for (var entry : map.entries().toList()) {
                        var key = ops.getStringValue(entry.getFirst()).result();
                        if (key.isEmpty() || !names.contains(key.get()))
                            return DataResult.error(() -> "Unexpected predicate field " + entry.getFirst());
                    }
                    return codec.decode(ops, map).map(value -> Pair.of(value, input));
                });
            }
        });
    }
}
