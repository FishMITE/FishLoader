package net.minecraft.data.advancements;

import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;

public record AdvancementProvider(PackOutput output, ExistingFileHelper files,
                                  AdvancementSubProvider... providers) implements DataProvider {
    public String getName() { return "Advancements"; }

    public CompletableFuture<?> run(CachedOutput cache) {
        var values = new TreeMap<Identifier, AdvancementDefinition>();
        for (var provider : providers) provider.generate((id, value) -> {
            if (values.putIfAbsent(id, value) != null) throw new IllegalArgumentException("Duplicate advancement " + id);
        });
        AdvancementDefinition.validate(values);
        var paths = output.createPathProvider(PackOutput.Target.DATA_PACK, "advancement");
        var writes = new ArrayList<CompletableFuture<?>>();
        values.forEach((id, value) -> {
            value.display().background().filter(texture -> !texture.getNamespace().equals("minecraft"))
                    .ifPresent(texture -> files.require(Path.of("assets", texture.getNamespace(),
                            "textures", texture.getPath() + ".png")));
            value.recipes().forEach(this::requireRecipe);
            value.criteria().values().forEach(c -> {
                if (c.trigger().equals("minecraft:recipe_crafted")) requireRecipe(c.target());
            });
            var json = AdvancementDefinition.CODEC.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
            writes.add(DataProvider.saveStable(cache, json, paths.json(id)));
        });
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    private void requireRecipe(Identifier id) {
        files.require(Path.of("data", id.getNamespace(), "recipe", id.getPath() + ".json"));
    }
}
