package net.minecraft.world.item.crafting;

import java.util.*;
import net.neoforged.neoforge.common.crafting.RecipePriorityManager;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** One immutable recipe generation. Remote clients receive public recipes and slot filters. */
public final class RecipeManager {
    private final Map<Identifier,RecipeHolder<?>> recipes = new TreeMap<>();
    private final Map<RecipeType<?>,List<RecipeHolder<?>>> types = new IdentityHashMap<>();

    @FunctionalInterface
    public interface IngredientExtractor {
        Optional<Ingredient> extract(Recipe<?> recipe);
    }

    private final Map<ResourceKey<RecipePropertySet>, RecipePropertySet> properties;

    public static RecipeManager current() {
        return org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.manager();
    }

    public Map<ResourceKey<RecipePropertySet>, RecipePropertySet> propertySets() { return properties; }

    public RecipePropertySet propertySet(ResourceKey<RecipePropertySet> key) {
        return properties.getOrDefault(key, RecipePropertySet.EMPTY);
    }

    private final RecipePriorityManager priorities;
    public RecipePriorityManager getRecipePriorityManager() { return priorities; }

    public RecipeManager(Map<Identifier,Recipe<?>> entries) {
        this(entries, new RecipePriorityManager(Map.of()),
                net.neoforged.neoforge.common.crafting.RecipePropertySetManager.collect(entries.values(), Set.of()));
    }

    public RecipeManager(Map<Identifier,Recipe<?>> entries, RecipePriorityManager priorities,
                         Map<ResourceKey<RecipePropertySet>, RecipePropertySet> properties) {
        this.properties = Map.copyOf(properties);
        this.priorities = priorities;
        entries.forEach((id, recipe) -> recipes.put(id, new RecipeHolder<>(id, recipe)));
        recipes.values().stream().sorted(Comparator.comparing(RecipeHolder::id, priorities.order()))
                .forEach(h -> types.computeIfAbsent(h.value().getType(), k -> new ArrayList<>()).add(h));
        types.replaceAll((k, list) -> List.copyOf(list));
    }

    public Map<Identifier, RecipeHolder<?>> recipeMap() { return Collections.unmodifiableMap(recipes); }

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
