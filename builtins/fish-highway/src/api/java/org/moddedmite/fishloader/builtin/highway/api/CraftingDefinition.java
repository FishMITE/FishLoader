package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.*;
import com.mojang.serialization.Dynamic;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/** Named references only. Resolve tags after all contributing mods have registered. */
public record CraftingDefinition(List<String> pattern, Map<String, Ingredient> key,
                                 List<Ingredient> ingredients, Identifier result, int count,
                                 Optional<Identifier> workbenchTier) implements RecipeDefinition {
    public CraftingDefinition(List<String> pattern, Map<String, Ingredient> key,
                              List<Ingredient> ingredients, Identifier result, int count) {
        this(pattern, key, ingredients, result, count, Optional.empty());
    }
    public record Ingredient(List<Identifier> choices, boolean tag, Dynamic<?> custom) {
        public Ingredient(List<Identifier> choices, boolean tag) { this(choices, tag, null); }
        public static Ingredient of(Dynamic<?> definition) { return new Ingredient(List.of(), false, definition); }
        public Ingredient {
            choices = List.copyOf(choices);
            if (custom != null) {
                if (!choices.isEmpty() || tag || custom.get("neoforge:ingredient_type").asString().result().isEmpty())
                    throw new IllegalArgumentException("Expected a typed ingredient");
            } else if (choices.isEmpty() || tag && choices.size() != 1 || choices.stream().anyMatch(id -> id.getPath().isEmpty()))
                throw new IllegalArgumentException("Invalid ingredient " + choices);
        }
        public static Ingredient of(Identifier... items) { return new Ingredient(List.of(items), false); }
        public static Ingredient of(TagKey<?> tag) {
            if (!tag.registry().identifier().equals(Identifier.parse("item"))) throw new IllegalArgumentException("Expected item tag");
            return new Ingredient(List.of(tag.identifier()), true);
        }
        private static final Codec<Ingredient> SIMPLE = Codec.either(Codec.STRING, Identifier.CODEC.listOf()).xmap(
                either -> either.map(s -> new Ingredient(List.of(Identifier.parse(s.startsWith("#") ? s.substring(1) : s)),
                        s.startsWith("#")), list -> new Ingredient(list, false)),
                i -> i.choices.size() == 1 ? Either.left((i.tag ? "#" : "") + i.choices.getFirst()) : Either.right(i.choices));
        public static final Codec<Ingredient> CODEC = Codec.either(SIMPLE, Codec.PASSTHROUGH).xmap(
                value -> value.map(i -> i, Ingredient::of),
                i -> i.custom == null ? Either.left(i) : Either.right(i.custom()));
    }

    public CraftingDefinition {
        Objects.requireNonNull(workbenchTier);
        pattern = List.copyOf(pattern);
        key = Collections.unmodifiableMap(new TreeMap<>(key));
        ingredients = List.copyOf(ingredients);
        if (result.getPath().isEmpty() || count < 1 || count > 64) throw new IllegalArgumentException("Invalid result " + result);
        if (pattern.isEmpty()) {
            if (!key.isEmpty() || ingredients.isEmpty() || ingredients.size() > 9)
                throw new IllegalArgumentException("Expected 1–9 shapeless ingredients");
        } else {
            int width = pattern.getFirst().length();
            if (width < 1 || width > 3 || pattern.size() > 3 || !ingredients.isEmpty())
                throw new IllegalArgumentException("Expected a 1x1 to 3x3 shaped recipe");
            var used = new HashSet<String>();
            for (String row : pattern) {
                if (row.length() != width) throw new IllegalArgumentException("Unequal row widths");
                for (char c : row.toCharArray()) if (c != ' ') used.add(String.valueOf(c));
            }
            if (used.isEmpty() || !used.equals(key.keySet()))
                throw new IllegalArgumentException("Pattern uses " + used + " but defines " + key.keySet());
        }
    }

    static final MapCodec<Pair<Identifier,Integer>> RESULT = Codec.mapPair(Identifier.CODEC.fieldOf("id"),
            Codec.intRange(1,64).optionalFieldOf("count", 1)).codec().fieldOf("result");
    private static final MapCodec<Pair<Pair<Identifier,Integer>,Optional<Identifier>>> OUTPUT =
            Codec.mapPair(RESULT, Identifier.CODEC.optionalFieldOf("fish:workbench_tier"));
    private Pair<Pair<Identifier,Integer>,Optional<Identifier>> output() {
        return Pair.of(Pair.of(result, count), workbenchTier);
    }
    public static final MapCodec<CraftingDefinition> SHAPED = Codec.mapPair(Codec.mapPair(
            Codec.STRING.listOf().fieldOf("pattern"), Codec.unboundedMap(Codec.STRING, Ingredient.CODEC).fieldOf("key")), OUTPUT)
            .xmap(p -> new CraftingDefinition(p.getFirst().getFirst(), p.getFirst().getSecond(), List.of(),
                    p.getSecond().getFirst().getFirst(), p.getSecond().getFirst().getSecond(), p.getSecond().getSecond()),
                    d -> Pair.of(Pair.of(d.pattern, d.key), d.output()));
    public static final MapCodec<CraftingDefinition> SHAPELESS = Codec.mapPair(Ingredient.CODEC.listOf().fieldOf("ingredients"), OUTPUT)
            .xmap(p -> new CraftingDefinition(List.of(), Map.of(), p.getFirst(), p.getSecond().getFirst().getFirst(), p.getSecond().getFirst().getSecond(), p.getSecond().getSecond()),
                    d -> Pair.of(d.ingredients, d.output()));
    public static final Codec<CraftingDefinition> CODEC = RecipeDefinition.CODEC.comapFlatMap(
            recipe -> recipe instanceof CraftingDefinition craft ? DataResult.success(craft)
                    : DataResult.error(() -> "Expected a crafting recipe"), craft -> craft);
}
