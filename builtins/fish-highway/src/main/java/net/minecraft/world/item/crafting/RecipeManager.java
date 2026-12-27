package net.minecraft.world.item.crafting;

import java.util.*;
import net.minecraft.World;
import net.minecraft.resources.Identifier;

/** One immutable server data generation. */
public final class RecipeManager {
    private final Map<Identifier,RecipeHolder<?>> recipes = new TreeMap<>();
    private final Map<RecipeType<?>,List<RecipeHolder<?>>> types = new IdentityHashMap<>();

    public RecipeManager(Map<Identifier,Recipe<?>> entries) {
        entries.forEach((id, recipe) -> recipes.put(id, new RecipeHolder<>(id, recipe)));
        recipes.values().forEach(h -> types.computeIfAbsent(h.value().getType(), k -> new ArrayList<>()).add(h));
        types.replaceAll((k, list) -> List.copyOf(list));
    }

    public Optional<RecipeHolder<?>> byKey(Identifier id) { return Optional.ofNullable(recipes.get(id)); }

    public Map<String,Integer> countsByType() {
        var counts = new TreeMap<String,Integer>();
        types.forEach((type, list) -> counts.put(
                net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(type).toString(), list.size()));
        return Collections.unmodifiableMap(counts);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Recipe<?>> List<RecipeHolder<T>> getAllRecipesFor(RecipeType<T> type) {
        return (List) types.getOrDefault(type, List.of());
    }

    public <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getRecipeFor(
            RecipeType<T> type, I input, World world) {
        if (input.isEmpty()) return Optional.empty();
        return getAllRecipesFor(type).stream().filter(h -> h.value().matches(input, world)).findFirst();
    }
}
