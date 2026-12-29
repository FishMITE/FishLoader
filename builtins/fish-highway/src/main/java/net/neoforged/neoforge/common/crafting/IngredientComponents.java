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
            return ENTRIES.decode(ops, input).map(pair -> pair.mapFirst(IngredientComponents::decode));
        }
        public <T> DataResult<T> encode(DataComponentPatch value, DynamicOps<T> ops, T prefix) {
            return ENTRIES.encode(IngredientComponents.encode(ops, value), ops, prefix);
        }
    };

    private static DataComponentPatch decode(Map<String,Dynamic<?>> values) {
        var builder = DataComponentPatch.builder();
        var seen = new HashSet<DataComponentType<?>>();
        values.forEach((key, data) -> {
            boolean remove = key.startsWith("!");
            var type = DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse(remove ? key.substring(1) : key));
            if (!seen.add(type)) throw new IllegalArgumentException("Duplicate component " + key);
            if (remove) builder.remove(type);
            else read(builder, type, data);
        });
        return builder.build();
    }

    private static <T> void read(DataComponentPatch.Builder builder, DataComponentType<T> type, Dynamic<?> data) {
        if (type.isTransient()) throw new IllegalArgumentException("Transient component in data");
        builder.set(type, data.read(type.codec()).getOrThrow());
    }

    private static Map<String,Dynamic<?>> encode(DynamicOps<?> ops, DataComponentPatch patch) {
        var values = new TreeMap<String,Dynamic<?>>();
        for (var entry : patch.entrySet()) {
            var type = entry.getKey();
            String name = DATA_COMPONENT_TYPE.getResourceKeyOrThrow(type).identifier().toString();
            if (entry.getValue().isEmpty()) values.put("!" + name, new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.emptyMap()));
            else values.put(name, write(ops, patch, type));
        }
        return values;
    }

    private static <T,B> Dynamic<?> write(DynamicOps<B> ops, DataComponentPatch patch, DataComponentType<T> type) {
        if (type.isTransient()) throw new IllegalArgumentException("Transient component in data");
        return new Dynamic<>(ops, type.codec().encodeStart(ops, patch.get(type).orElseThrow()).getOrThrow());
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
