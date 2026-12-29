package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.datafixers.util.Pair;
import java.util.*;
import net.minecraft.resources.Identifier;

/** The same type dispatch is used by the headless generator and startup loader. */
public sealed interface RecipeDefinition permits CraftingDefinition, SmeltingDefinition {
    Result output();
    default Identifier result() { return output().id(); }
    default int count() { return output().count(); }

    /** Keep registry resolution out of headless recipe generation. */
    record Result(Identifier id, int count, Map<String, Dynamic<?>> components) {
        public static final Codec<Result> CODEC = Codec.mapPair(Identifier.CODEC.fieldOf("id"),
                Codec.mapPair(Codec.intRange(1, 127).optionalFieldOf("count", 1),
                        Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH).optionalFieldOf("components", Map.of())))
                .codec().xmap(pair -> new Result(pair.getFirst(), pair.getSecond().getFirst(), pair.getSecond().getSecond()),
                        result -> Pair.of(result.id, Pair.of(result.count, result.components)));

        public Result {
            if (id.getPath().isEmpty() || count < 1 || count > 127)
                throw new IllegalArgumentException("Invalid result " + id + " x " + count);
            var normalized = new TreeMap<String, Dynamic<?>>();
            var seen = new HashSet<Identifier>();
            components.forEach((key, value) -> {
                boolean remove = key.startsWith("!");
                var type = Identifier.parse(remove ? key.substring(1) : key);
                if (!seen.add(type)) throw new IllegalArgumentException("Duplicate result component " + type);
                normalized.put((remove ? "!" : "") + type, Objects.requireNonNull(value));
            });
            var limit = normalized.get("minecraft:max_stack_size");
            int max = limit == null ? 64 : limit.read(Codec.intRange(1, 127)).getOrThrow();
            if (count > max) throw new IllegalArgumentException("Recipe count exceeds stack limit " + max);
            components = Collections.unmodifiableMap(normalized);
        }
    }

    Codec<RecipeDefinition> CODEC = Codec.STRING.dispatch("type", recipe -> switch (recipe) {
        case CraftingDefinition craft -> craft.pattern().isEmpty() ? "minecraft:crafting_shapeless" : "minecraft:crafting_shaped";
        case SmeltingDefinition ignored -> "minecraft:smelting";
    }, type -> switch (type) {
        case "minecraft:crafting_shaped" -> CraftingDefinition.SHAPED;
        case "minecraft:crafting_shapeless" -> CraftingDefinition.SHAPELESS;
        case "minecraft:smelting" -> SmeltingDefinition.MAP_CODEC;
        default -> throw new IllegalArgumentException("Unsupported recipe type " + type);
    });
}
