package net.neoforged.neoforge.common.crafting;

import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;

/** Explicit removals use !namespace:path. Absent entries are unconstrained unless strict. */
public final class IngredientComponents {
    private IngredientComponents() {}
    private static final Codec<Map<String,Dynamic<?>>> ENTRIES = Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH);
    public static final Codec<DataComponentPatch> CODEC = new Codec<>() {
        public <T> DataResult<com.mojang.datafixers.util.Pair<DataComponentPatch,T>> decode(DynamicOps<T> ops, T input) {
            return ENTRIES.decode(ops, input).flatMap(pair -> {
                try { return DataResult.success(pair.mapFirst(IngredientComponents::decode)); }
                catch (RuntimeException ex) { return DataResult.error(() -> "Invalid component patch: " + ex.getMessage()); }
            });
        }
        public <T> DataResult<T> encode(DataComponentPatch value, DynamicOps<T> ops, T prefix) {
            var result = ops.mapBuilder();
            for (var type : value.keySet()) {
                if (type.isTransient()) return DataResult.error(() -> "Transient component in persistent patch");
                var key = DATA_COMPONENT_TYPE.getKey(type);
                if (key == null) return DataResult.error(() -> "Unregistered component");
                if (value.get(type).isEmpty()) result.add(ops.createString("!" + key), ops.emptyMap());
                else result.add(ops.createString(key.toString()), write(ops, value, type));
            }
            return result.build(prefix);
        }
    };

    public static DataComponentPatch decode(Map<String,Dynamic<?>> values) {
        var builder = DataComponentPatch.builder();
        var seen = new HashSet<DataComponentType<?>>();
        values.forEach((key, data) -> {
            boolean remove = key.startsWith("!");
            var type = DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse(remove ? key.substring(1) : key));
            if (!seen.add(type)) throw new IllegalArgumentException("Duplicate component " + key);
            if (type.isTransient()) throw new IllegalArgumentException("Transient component " + key);
            if (remove) {
                if (data.getMapValues().result().filter(Map::isEmpty).isEmpty())
                    throw new IllegalArgumentException("Expected empty object for " + key);
                builder.remove(type);
            }
            else read(builder, type, data);
        });
        return builder.build();
    }

    private static <T> void read(DataComponentPatch.Builder builder, DataComponentType<T> type, Dynamic<?> data) {
        if (type.isTransient()) throw new IllegalArgumentException("Transient component in data");
        builder.set(type, data.read(type.codec()).getOrThrow());
    }

    private static <T,B> DataResult<B> write(DynamicOps<B> ops, DataComponentPatch patch, DataComponentType<T> type) {
        return type.codec().encodeStart(ops, patch.get(type).orElseThrow());
    }

    public static DataComponentPatch copy(DataComponentMap map) {
        var builder = DataComponentPatch.builder();
        for (var entry : map) add(builder, entry);
        return builder.build();
    }

    private static <T> void add(DataComponentPatch.Builder builder, TypedDataComponent<T> entry) {
        builder.set(entry.type(), entry.value());
    }

    public static boolean matches(DataComponentPatch patch, DataComponentMap map, boolean strict) {
        int present = 0;
        for (var entry : patch.entrySet()) {
            if (!Objects.equals(entry.getValue().orElse(null), map.get(entry.getKey()))) return false;
            if (entry.getValue().isPresent()) present++;
        }
        return !strict || present == map.size();
    }
}
