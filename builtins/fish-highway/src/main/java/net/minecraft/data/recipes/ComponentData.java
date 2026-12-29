package net.minecraft.data.recipes;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.core.component.*;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.crafting.IngredientComponents;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

/** Named keys and codecs allow generation without loading the game or a registry. */
public final class ComponentData {
    public record Key<T>(Identifier id, Codec<T> codec) {
        public Key {
            Objects.requireNonNull(id);
            Objects.requireNonNull(codec);
        }
        public static <T> Key<T> of(DataComponentType<T> type) {
            return new Key<>(name(type), type.codecOrThrow());
        }
    }

    private final Map<String, JsonElement> entries = new TreeMap<>();

    private static Identifier name(DataComponentType<?> type) {
        type.codecOrThrow();
        return BuiltInRegistries.DATA_COMPONENT_TYPE.getResourceKeyOrThrow(type).identifier();
    }

    public <T> ComponentData set(DataComponentType<T> type, T value) { return set(Key.of(type), value); }
    public <T> ComponentData set(Key<T> key, T value) { return set(key.id(), key.codec(), value); }
    public <T> ComponentData set(Identifier id, Codec<T> codec, T value) {
        var encoded = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        entries.remove("!" + id);
        entries.put(id.toString(), encoded.deepCopy());
        return this;
    }

    public ComponentData remove(DataComponentType<?> type) { return remove(name(type)); }
    public ComponentData remove(Identifier id) {
        entries.remove(id.toString());
        entries.put("!" + id, new JsonObject());
        return this;
    }

    public ComponentData apply(DataComponentPatch patch) {
        var encoded = IngredientComponents.CODEC.encodeStart(JsonOps.INSTANCE, patch).getOrThrow().getAsJsonObject();
        encoded.entrySet().forEach(entry -> {
            String key = entry.getKey();
            entries.remove(key.startsWith("!") ? key.substring(1) : "!" + key);
            entries.put(key, entry.getValue().deepCopy());
        });
        return this;
    }

    public Map<String, JsonElement> entries() {
        var snapshot = new TreeMap<String, JsonElement>();
        entries.forEach((key, value) -> snapshot.put(key, value.deepCopy()));
        return Collections.unmodifiableMap(snapshot);
    }

    public RecipeDefinition.Result result(Identifier id, int count) {
        var components = new TreeMap<String, Dynamic<?>>();
        entries().forEach((key, value) -> components.put(key, new Dynamic<>(JsonOps.INSTANCE, value)));
        return new RecipeDefinition.Result(id, count, components);
    }

    public Ingredient ingredient(Identifier id, DataComponentMatchers matchers) {
        return ingredient(PredicateTargets.ofId(id), matchers, false);
    }

    public Ingredient ingredient(TagKey<?> tag, DataComponentMatchers matchers) {
        if (!tag.registry().identifier().equals(Identifier.parse("item"))) throw new IllegalArgumentException("Expected item tag");
        return ingredient(PredicateTargets.ofTag(tag), matchers, false);
    }

    public Ingredient ingredient(PredicateTargets items, DataComponentMatchers matchers, boolean strict) {
        if (items.isEmpty()) throw new IllegalArgumentException("Expected item ids or a tag");
        var ops = JsonOps.INSTANCE;
        var object = new JsonObject();
        object.addProperty("neoforge:ingredient_type", "neoforge:components");
        object.add("items", PredicateTargets.CODEC.encodeStart(ops, items).getOrThrow());
        var values = DataComponentExactPredicate.CODEC.encodeStart(ops, matchers.exact()).getOrThrow().getAsJsonObject();
        entries().forEach((key, value) -> {
            if (values.has(key.startsWith("!") ? key.substring(1) : key))
                throw new IllegalArgumentException("Duplicate ingredient component " + key);
            values.add(key, value);
        });
        if (values.size() != 0) object.add("components", values);
        if (strict) object.addProperty("strict", true);
        if (!matchers.partial().isEmpty())
            object.add("predicates", DataComponentPredicate.CODEC.encodeStart(ops, matchers.partial()).getOrThrow());
        return Ingredient.of(new Dynamic<>(ops, object));
    }
}
