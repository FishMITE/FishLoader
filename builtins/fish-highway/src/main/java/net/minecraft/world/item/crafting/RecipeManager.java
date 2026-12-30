package net.minecraft.world.item.crafting;

import java.util.*;
import net.neoforged.neoforge.common.crafting.RecipePriorityManager;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** One immutable recipe generation. Remote clients receive public recipes and slot filters. */
public final class RecipeManager {
    private final RecipeMap recipes;

    @FunctionalInterface
    public interface IngredientExtractor {
        Optional<Ingredient> extract(Recipe<?> recipe);
    }

    private final Map<ResourceKey<RecipePropertySet>, RecipePropertySet> properties;

    public static void register(Identifier id, java.util.function.Supplier<? extends Recipe<?>> factory) {
        org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.register(id, factory);
    }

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
                net.neoforged.neoforge.common.crafting.RecipePropertySetManager.collect(entries.values(), Set.of(), Ingredient::items));
    }

    public RecipeManager(Map<Identifier,Recipe<?>> entries, RecipePriorityManager priorities,
                         Map<ResourceKey<RecipePropertySet>, RecipePropertySet> properties) {
        this.properties = Map.copyOf(properties);
        this.priorities = priorities;
        recipes = new RecipeMap(entries, priorities);
    }

    public RecipeMap recipeMap() { return recipes; }
    public Collection<RecipeHolder<?>> getRecipes() { return recipes.values(); }
    public List<RecipeHolder<?>> byInput(net.minecraft.ItemStack item) {
        return getRecipes().stream().filter(h -> h.value().uses(item)).toList();
    }
    public List<RecipeHolder<?>> byOutput(net.minecraft.Item item) {
        return getRecipes().stream().filter(h -> {
            return h.value().displayResults().stream().anyMatch(output -> output.getItem() == item);
        }).toList();
    }
    public Optional<RecipeHolder<?>> byKey(ResourceKey<Recipe<?>> key) { return byKey(key.identifier()); }

    public Optional<RecipeHolder<?>> byKey(Identifier id) { return Optional.ofNullable(recipes.get(id)); }

    public Map<String,Integer> countsByType() {
        var counts = new TreeMap<String,Integer>();
        recipes.types.forEach((type, list) -> counts.put(
                net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(type).toString(), list.size()));
        return Collections.unmodifiableMap(counts);
    }

    public <T extends Recipe<?>> List<RecipeHolder<T>> getAllRecipesFor(RecipeType<T> type) {
        return recipes.byType(type);
    }

    public <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getRecipeFor(
            RecipeType<T> type, I input, World world) {
        if (input.isEmpty()) return Optional.empty();
        return select(getAllRecipesFor(type), input, world);
    }

    private static <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> select(
            List<RecipeHolder<T>> candidates, I input, World world) {
        for (var holder : candidates) {
            // The furnace chooses the input winner before testing heat and batch size.
            if (holder.value() instanceof SmeltingRecipe furnace && input instanceof SingleRecipeInput single) {
                if (!furnace.input().test(single.item())) continue;
                return furnace.matches(single, world) ? Optional.of(holder) : Optional.empty();
            }
            if (holder.value().matches(input, world)) return Optional.of(holder);
        }
        return Optional.empty();
    }

    public <I extends RecipeInput,T extends Recipe<I>> List<RecipeHolder<T>> getRecipesFor(
            RecipeType<T> type, I input, World world) {
        if (input.isEmpty()) return List.of();
        return getAllRecipesFor(type).stream().filter(h -> h.value().matches(input, world)).toList();
    }

    public <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getRecipeFor(
            RecipeType<T> type, I input, World world, Identifier preferred) {
        var holder = recipes.get(preferred);
        if (!input.isEmpty() && holder != null && holder.value().getType() == type) {
            @SuppressWarnings("unchecked") var candidate = (RecipeHolder<T>)holder;
            if (candidate.value().matches(input, world)) return Optional.of(candidate);
        }
        return getRecipeFor(type, input, world);
    }

    public interface CachedCheck<I extends RecipeInput,T extends Recipe<I>> {
        Optional<RecipeHolder<T>> getRecipeFor(I input, World world);
    }
    public static <I extends RecipeInput,T extends Recipe<I>> CachedCheck<I,T> createCheck(RecipeType<T> type) {
        return new CachedCheck<>() {
            private RecipeManager generation;
            private List<RecipeHolder<T>> candidates;
            public synchronized Optional<RecipeHolder<T>> getRecipeFor(I input, World world) {
                var manager = current();
                if (generation != manager) {
                    candidates = manager.getAllRecipesFor(type);
                    generation = manager;
                }
                if (input.isEmpty()) return Optional.empty();
                return select(candidates, input, world);
            }
        };
    }
}
