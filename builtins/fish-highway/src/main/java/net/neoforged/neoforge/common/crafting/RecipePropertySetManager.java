package net.neoforged.neoforge.common.crafting;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.event.RegisterRecipePropertiesEvent;
import org.moddedmite.fishloader.api.event.ModEvents;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static net.minecraft.world.item.crafting.RecipePropertySet.*;

public final class RecipePropertySetManager {
    private RecipePropertySetManager() {}
    private static Map<ResourceKey<RecipePropertySet>, RecipeManager.IngredientExtractor> extractors = Map.of();

    public static void init() {
        var map = new LinkedHashMap<ResourceKey<RecipePropertySet>, RecipeManager.IngredientExtractor>();
        map.put(BREWING_INPUT, r -> r instanceof BrewingRecipe b ? Optional.of(b.getInput().ingredient()) : Optional.empty());
        map.put(BREWING_REAGENTS, r -> r instanceof BrewingRecipe b ? Optional.of(b.getReagent().ingredient()) : Optional.empty());
        ModEvents.broadcast(() -> new RegisterRecipePropertiesEvent((key, extractor) -> {
            if (!key.isFor(Registries.RECIPE_PROPERTY_SET) || key.equals(FURNACE_INPUT)
                    || map.putIfAbsent(key, Objects.requireNonNull(extractor)) != null)
                throw new IllegalArgumentException("Invalid or duplicate recipe property " + key);
        }));
        extractors = Map.copyOf(map);
    }

    public static Map<ResourceKey<RecipePropertySet>, RecipePropertySet> collect(Collection<Recipe<?>> recipes,
                                                                               Set<Integer> furnaceSlots,
            java.util.function.Function<Ingredient, java.util.stream.Stream<net.minecraft.core.Holder<net.minecraft.Item>>> items) {
        var sets = new HashMap<ResourceKey<RecipePropertySet>, RecipePropertySet>();
        extractors.forEach((key, extractor) -> {
            var ids = new HashSet<Identifier>();
            for (var recipe : recipes) extractor.extract(recipe).ifPresent(i ->
                    items.apply(i).forEach(holder -> ids.add(ITEM.getKey(holder.value()))));
            sets.put(key, new RecipePropertySet(ids));
        });
        var inputs = new HashSet<Identifier>();
        for (int slot : furnaceSlots) inputs.add(ITEM.getKey(ITEM.byId(slot)));
        sets.put(FURNACE_INPUT, new RecipePropertySet(inputs));
        return Map.copyOf(sets);
    }
}
