package net.minecraft.data.recipes;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.core.component.*;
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
        public DataComponentType<T> type(java.util.function.UnaryOperator<DataComponentType.Builder<T>> configure) {
            return configure.apply(DataComponentType.<T>builder()).named(id).persistent(codec).build();
        }

        public static <T> Key<T> of(DataComponentType<T> type) {
            return new Key<>(name(type), type.codecOrThrow());
        }
    }

    private final com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops;

    public ComponentData() { ops = JsonOps.INSTANCE; }

    public ComponentData(net.minecraft.core.HolderLookup.Provider lookup) {
        ops = net.minecraft.resources.RegistryOps.forLookup(lookup);
    }

    private final Map<String, Dynamic<JsonElement>> entries = new TreeMap<>();

    private static Identifier name(DataComponentType<?> type) {
        type.codecOrThrow();
        if (type.declaredId() != null) return type.declaredId();
        return Objects.requireNonNull(DataComponents.nameOf(type), "Unregistered component");
    }

    public <T> ComponentData set(DataComponentType<T> type, T value) { return set(Key.of(type), value); }
    public <T> ComponentData set(Key<T> key, T value) { return set(key.id(), key.codec(), value); }
    public <T> ComponentData set(Identifier id, Codec<T> codec, T value) {
        Objects.requireNonNull(id);
        var encoded = codec.encodeStart(ops, value).getOrThrow();
        entries.remove("!" + id);
        entries.put(id.toString(), new Dynamic<>(ops, encoded.deepCopy()));
        return this;
    }

    public ComponentData remove(Key<?> key) { return remove(key.id()); }
    public ComponentData remove(DataComponentType<?> type) { return remove(name(type)); }
    public ComponentData remove(Identifier id) {
        Objects.requireNonNull(id);
        entries.remove(id.toString());
        entries.put("!" + id, new Dynamic<>(ops, new JsonObject()));
        return this;
    }

    public ComponentData apply(DataComponentPatch patch) {
        var encoded = IngredientComponents.CODEC.encodeStart(ops, patch).getOrThrow().getAsJsonObject();
        encoded.entrySet().forEach(entry -> merge(entry.getKey(), new Dynamic<>(ops, entry.getValue())));
        return this;
    }

    public ComponentData apply(ComponentData data) {
        if (data != this) data.entries.forEach(this::merge);
        return this;
    }

    // A result builder may combine values produced against different staged lookups.
    private void merge(String key, Dynamic<JsonElement> value) {
        entries.remove(key.startsWith("!") ? key.substring(1) : "!" + key);
        entries.put(key, value);
    }

    public Map<String, JsonElement> entries() {
        var snapshot = new TreeMap<String, JsonElement>();
        entries.forEach((key, value) -> snapshot.put(key, value.getValue().deepCopy()));
        return Collections.unmodifiableMap(snapshot);
    }

    public RecipeDefinition.Result result(Identifier id, int count) {
        var components = new TreeMap<String, Dynamic<?>>();
        entries.forEach((key, value) -> components.put(key, new Dynamic<>(value.getOps(), value.getValue().deepCopy())));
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
        return Ingredient.of(new Dynamic<>(ops, ingredientFields("items", items, matchers, strict)));
    }

    public JsonObject fluidIngredient(PredicateTargets fluids, DataComponentMatchers matchers, boolean strict) {
        return ingredientFields("fluids", fluids, matchers, strict);
    }

    private JsonObject ingredientFields(String key, PredicateTargets targets, DataComponentMatchers matchers, boolean strict) {
        if (targets.isEmpty()) throw new IllegalArgumentException("Expected ids or a tag for " + key);
        var object = fields(matchers, true);
        object.addProperty("neoforge:ingredient_type", "neoforge:components");
        object.add(key, PredicateTargets.CODEC.encodeStart(ops, targets).getOrThrow());
        if (strict) object.addProperty("strict", true);
        return object;
    }

    /** Flattened item predicate for advancements, loot and nested item conditions. */
    public JsonObject itemPredicate(PredicateTargets items, MinMaxBounds.Ints count, DataComponentMatchers matchers) {
        var object = fields(matchers, false);
        if (!items.isEmpty()) object.add("items", PredicateTargets.CODEC.encodeStart(ops, items).getOrThrow());
        if (!count.isAny()) object.add("count", MinMaxBounds.Ints.CODEC.encodeStart(ops, count).getOrThrow());
        return object;
    }

    private JsonObject fields(DataComponentMatchers matchers, boolean patch) {
        var object = DataComponentMatchers.CODEC.codec().encodeStart(ops, matchers).getOrThrow().getAsJsonObject();
        var values = object.has("components") ? object.getAsJsonObject("components") : new JsonObject();
        entries().forEach((key, value) -> {
            if (!patch && key.startsWith("!"))
                throw new IllegalArgumentException("Item predicates cannot remove components: " + key);
            if (values.has(key.startsWith("!") ? key.substring(1) : key))
                throw new IllegalArgumentException("Duplicate ingredient component " + key);
            values.add(key, value);
        });
        if (values.size() != 0) object.add("components", values);
        return object;
    }
}
