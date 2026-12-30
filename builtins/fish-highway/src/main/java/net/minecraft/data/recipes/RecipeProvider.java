package net.minecraft.data.recipes;

import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;
import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.common.data.RecipeOutputWrapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

public abstract class RecipeProvider implements DataProvider {
    private final PackOutput.PathProvider paths;

    protected RecipeProvider(PackOutput output) {
        paths = output.createPathProvider(PackOutput.Target.DATA_PACK, "recipe");
    }

    protected abstract void buildRecipes(RecipeOutput output);
    @Override public String getName() { return "Recipes"; }

    @Override public final CompletableFuture<?> run(CachedOutput output) {
        var ids = new HashSet<Identifier>();
        var writes = new ArrayList<java.util.function.Supplier<CompletableFuture<?>>>();
        buildRecipes(new RecipeOutputWrapper((id, recipe, conditions) -> {
            var cache = output.withConditions(conditions);
            if (!ids.add(id)) throw new IllegalArgumentException("Duplicate recipe " + id);
            cache.item(id, "result.id", recipe.result());
            var remainder = recipe.output().components().get("minecraft:use_remainder");
            if (remainder != null) cache.item(id, "result.components.minecraft:use_remainder.id",
                    remainder.get("id").read(Identifier.CODEC).getOrThrow());
            switch (recipe) {
                case CraftingDefinition craft -> {
                    craft.key().forEach((symbol, value) -> ingredient(cache, id, "key." + symbol, value));
                    for (int i = 0; i < craft.ingredients().size(); i++)
                        ingredient(cache, id, "ingredients[" + i + "]", craft.ingredients().get(i));
                }
                case SmeltingDefinition smelt -> ingredient(cache, id, "ingredient", smelt.ingredient());
            }
            var json = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
            writes.add(() -> DataProvider.saveStable(cache, json, paths.json(id), conditions));
        }, (id, json, conditions) -> {
            if (!ids.add(id)) throw new IllegalArgumentException("Duplicate recipe " + id);
            if (!json.has("type")) throw new IllegalArgumentException("Missing serializer for " + id);
            writes.add(() -> DataProvider.saveStable(output.withConditions(conditions), json, paths.json(id), conditions));
        }));
        // Finish validating all ids before an uncached writer can create the first file.
        return CompletableFuture.allOf(writes.stream().map(java.util.function.Supplier::get).toArray(CompletableFuture[]::new));
    }
    private static void ingredient(CachedOutput cache, Identifier id, String field, CraftingDefinition.Ingredient value) {
        var custom = value.custom();
        if (custom != null && "neoforge:components".equals(custom.get("neoforge:ingredient_type").asString(""))) {
            var items = custom.get("items").orElseEmptyList();
            if (items.asString().result().isPresent() || items.asStreamOpt().result().isPresent()) {
                var targets = items.read(net.minecraft.advancements.criterion.PredicateTargets.CODEC).getOrThrow();
                if (targets.isEmpty()) throw new IllegalArgumentException("Empty component ingredient in " + id);
                targets.tag().ifPresent(tag -> cache.registry(id, field + ".items", "item", tag, true, false));
                for (var item : targets.ids()) cache.item(id, field + ".items", item);
            }
        }
        for (int i = 0; i < value.choices().size(); i++)
            cache.registry(id, value.choices().size() == 1 ? field : field + "[" + i + "]",
                    "item", value.choices().get(i), value.tag(), false);
    }
}
