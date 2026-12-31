package net.neoforged.neoforge.common.crafting;

import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.advancements.predicates.DataComponentMatchers;
import net.minecraft.core.component.*;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;

/** Explicit removals use !namespace:path. Absent entries are unconstrained unless strict. */
public final class IngredientComponents {
    private IngredientComponents() {}
    private static final Codec<Map<String,Dynamic<?>>> ENTRIES = Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH);
    public static final Codec<DataComponentPatch> CODEC = new Codec<>() {
        public <T> DataResult<com.mojang.datafixers.util.Pair<DataComponentPatch,T>> decode(DynamicOps<T> ops, T input) {
            return ENTRIES.decode(ops, input).flatMap(pair -> {
                try { return DataResult.success(pair.mapFirst(values -> IngredientComponents.decode(values, false))); }
                catch (RuntimeException ex) { return DataResult.error(() -> "Invalid component patch: " + ex.getMessage()); }
            });
        }
        public <T> DataResult<T> encode(DataComponentPatch value, DynamicOps<T> ops, T prefix) {
            var result = ops.mapBuilder();
            var names = new HashSet<Identifier>();
            for (var type : value.keySet()) {
                if (type.isTransient()) return DataResult.error(() -> "Transient component in persistent patch");
                var key = type.declaredId() != null ? type.declaredId() : DataComponents.nameOf(type);
                if (!names.add(key)) return DataResult.error(() -> "Duplicate component " + key);
                if (key == null) return DataResult.error(() -> "Unregistered component");
                if (value.get(type).isEmpty()) result.add(ops.createString("!" + key), ops.emptyMap());
                else result.add(ops.createString(key.toString()), write(ops, value, type));
            }
            return result.build(prefix);
        }
    };

    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentPatch> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);
    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentMatchers> PREDICATE_STREAM_CODEC =
            DataComponentPredicate.STREAM_CODEC.map(values -> new DataComponentMatchers(DataComponentExactPredicate.EMPTY, values),
                    DataComponentMatchers::partial);

    /** Preserve a staged reload lookup. Java recipes built from plain JSON bind against the active lookup. */
    public static <V> V readBound(Dynamic<?> data, Codec<V> codec) {
        if (data.getOps() instanceof net.minecraft.resources.RegistryOps
                || data.getOps() instanceof net.minecraft.resources.RegistryOps.Context)
            return data.read(codec).getOrThrow();
        var ops = net.minecraft.resources.RegistryOps.forLookup(
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.currentRegistries());
        return codec.parse(ops, data.convert(JsonOps.INSTANCE).getValue()).getOrThrow();
    }

    public static DataComponentPatch decode(Map<String,Dynamic<?>> values) {
        return decode(values, true);
    }

    private static DataComponentPatch decode(Map<String,Dynamic<?>> values, boolean bind) {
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
            else read(builder, type, data, bind);
        });
        return builder.build();
    }

    private static <T> void read(DataComponentPatch.Builder builder, DataComponentType<T> type, Dynamic<?> data, boolean bind) {
        if (type.isTransient()) throw new IllegalArgumentException("Transient component in data");
        builder.set(type, bind ? readBound(data, type.codec()) : data.read(type.codec()).getOrThrow());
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
        return matchesPatch(patch, map, strict, DataComponentMatchers.ANY);
    }

    /** The caller evaluates partial predicates on the original stack to retain stack-specific behavior. */
    public static boolean matchesPatch(DataComponentPatch patch, DataComponentMap map, boolean strict,
                                  DataComponentMatchers predicates) {
        for (var entry : patch.entrySet()) {
            if (!Objects.equals(entry.getValue().orElse(null), map.get(entry.getKey()))) return false;
        }
        if (strict) {
            for (var type : map.keySet()) {
                if (!patch.isPatched(type) && predicates.partial().values().stream().noneMatch(p -> p.covers(type)))
                    return false;
            }
        }
        return true;
    }
}
