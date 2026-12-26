package net.minecraft.data.recipes;

import com.mojang.serialization.JsonOps;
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

    @Override public final CompletableFuture<?> run(CachedOutput cache) {
        var ids = new HashSet<Identifier>();
        var writes = new ArrayList<CompletableFuture<?>>();
        buildRecipes((id, recipe) -> {
            if (!ids.add(id)) throw new IllegalArgumentException("Duplicate recipe " + id);
            var json = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
            writes.add(DataProvider.saveStable(cache, json, paths.json(id)));
        });
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }
}
