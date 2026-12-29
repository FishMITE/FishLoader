package net.minecraft.client.data.models;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;

public abstract class ModelProvider implements DataProvider {
    private final List<java.util.function.Consumer<CachedOutput>> checks = new ArrayList<>();
    private final PackOutput output;
    private final String namespace;
    private final Map<Path, JsonObject> files = new LinkedHashMap<>();

    protected ModelProvider(PackOutput output) {
        this(output, output.getModIdOrThrow());
    }

    protected ModelProvider(PackOutput output, String namespace) {
        this.output = output;
        this.namespace = namespace;
    }

    protected abstract void registerModels(BlockModelGenerators blocks, ItemModelGenerators items);

    @Override public String getName() { return "Models/" + namespace; }

    @Override public final CompletableFuture<?> run(CachedOutput cache) {
        files.clear();
        checks.clear();
        registerModels(new BlockModelGenerators(this), new ItemModelGenerators(this));
        checks.forEach(check -> check.accept(cache));
        files.forEach((path, json) -> DataProvider.saveStable(cache, json, path));
        return CompletableFuture.completedFuture(null);
    }

    void write(String folder, Identifier id, JsonObject json) {
        if (folder.equals("blockstates") || folder.equals("items"))
            checks.add(cache -> cache.registry(id, folder, folder.equals("items") ? "item" : "block", id, false, false));
        var path = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, folder).json(id);
        if (files.putIfAbsent(path, json) != null) throw new IllegalArgumentException("Duplicate asset " + path);
    }

    void reference(Identifier source, String field, Identifier target, boolean texture) {
        if (!target.getNamespace().equals("minecraft"))
            checks.add(cache -> cache.file(source, field, Path.of("assets", target.getNamespace(),
                    texture ? "textures" : "models", target.getPath() + (texture ? ".png" : ".json"))));
    }

    void model(Identifier id, String parent, Map<String, Identifier> textures) {
        var json = new JsonObject();
        json.addProperty("parent", "minecraft:" + parent);
        var slots = new JsonObject();
        textures.forEach((key, texture) -> {
            reference(id, "textures." + key, texture, true);
            slots.addProperty(key, texture.toString());
        });
        json.add("textures", slots);
        write("models", id, json);
    }

    void item(Identifier id, Identifier model) {
        reference(id, "model.model", model, false);
        var reference = new JsonObject();
        reference.addProperty("type", "minecraft:model");
        reference.addProperty("model", model.toString());
        var json = new JsonObject();
        json.add("model", reference);
        write("items", id, json);
    }
}
