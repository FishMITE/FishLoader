package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Strongly-typed block state reference supporting {@code "ns:block"} and {@code {"Name":..., "Properties":{...}}}. */
public record BlockStateData(Identifier name, Map<String, String> properties) {
    private static final Codec<BlockStateData> STRICT_OBJECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("Name").forGetter(BlockStateData::name),
            Codec.unboundedMap(Codec.STRING, Codec.STRING)
                    .optionalFieldOf("Properties", Map.of()).forGetter(BlockStateData::properties)
    ).apply(i, BlockStateData::new));

    private static final Codec<BlockStateData> OBJECT_CODEC = Codec.PASSTHROUGH.flatXmap(
            d -> {
                var el = d.convert(JsonOps.INSTANCE).getValue();
                if (!el.isJsonObject()) return com.mojang.serialization.DataResult.error(() -> "Expected block state object");
                var o = el.getAsJsonObject();
                for (String key : o.keySet()) {
                    if (!key.equals("Name") && !key.equals("Properties"))
                        return com.mojang.serialization.DataResult.error(() -> "Unexpected field " + key + " in block state");
                }
                return STRICT_OBJECT_CODEC.parse(JsonOps.INSTANCE, o);
            },
            s -> STRICT_OBJECT_CODEC.encodeStart(JsonOps.INSTANCE, s)
                    .map(j -> new com.mojang.serialization.Dynamic<>(JsonOps.INSTANCE, j)));

    public static final Codec<BlockStateData> CODEC = Codec.either(Identifier.CODEC, OBJECT_CODEC)
            .xmap(e -> e.map(BlockStateData::of, Function.identity()),
                    state -> state.properties.isEmpty() ? Either.left(state.name) : Either.right(state));

    public BlockStateData {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(properties, "properties");
        properties = properties.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(properties));
    }

    public static BlockStateData of(Identifier name) { return new BlockStateData(name, Map.of()); }
    public static BlockStateData of(String name) { return of(Identifier.parse(name)); }

    public BlockStateData with(String key, String value) {
        var next = new TreeMap<>(properties);
        next.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
        return new BlockStateData(name, next);
    }

    public JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }
}
