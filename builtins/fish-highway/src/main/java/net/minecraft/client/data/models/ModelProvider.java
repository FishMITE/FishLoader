package net.minecraft.client.data.models;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import java.util.stream.Stream;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.client.data.models.model.ModelInstance;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.extensions.IModelProviderExtension;

public abstract class ModelProvider implements DataProvider, IModelProviderExtension {
    private final List<java.util.function.Consumer<CachedOutput>> checks = new ArrayList<>();
    private final PackOutput.PathProvider blockStatePathProvider;
    private final PackOutput.PathProvider itemInfoPathProvider;
    private final PackOutput.PathProvider modelPathProvider;
    public final String modId;
    private final Map<Path, JsonObject> files = new LinkedHashMap<>();

    public ModelProvider(PackOutput output) {
        this.blockStatePathProvider = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "blockstates");
        this.itemInfoPathProvider = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "items");
        this.modelPathProvider = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "models");
        this.modId = output.getModIdOrDefault();
    }

    protected abstract void registerModels(BlockModelGenerators blocks, ItemModelGenerators items);

    protected Stream<? extends Holder<Block>> getKnownBlocks() {
        return BuiltInRegistries.BLOCK.listElements().filter(holder -> holder.key().identifier().getNamespace().equals(this.modId));
    }

    protected Stream<? extends Holder<Item>> getKnownItems() {
        return BuiltInRegistries.ITEM.listElements().filter(holder -> holder.key().identifier().getNamespace().equals(this.modId));
    }

    private void validateBlocks() {
        var missing = getKnownBlocks().map(holder -> holder.unwrapKey().orElseThrow().identifier())
                .filter(id -> !files.containsKey(blockStatePathProvider.json(id))).toList();
        if (!missing.isEmpty()) throw new IllegalStateException("Missing blockstate definitions for: " + missing);
    }

    private void finalizeAndValidateItems() {
        getKnownItems().forEach(holder -> {
            if (holder.value() instanceof ItemBlock form) {
                var id = holder.unwrapKey().orElseThrow().identifier();
                if (!files.containsKey(itemInfoPathProvider.json(id)))
                    item(id, ModelLocationUtils.getModelLocation(form.getBlock()));
            }
        });
        var missing = getKnownItems().map(holder -> holder.unwrapKey().orElseThrow().identifier())
                .filter(id -> !files.containsKey(itemInfoPathProvider.json(id))).toList();
        if (!missing.isEmpty()) throw new IllegalStateException("Missing item model definitions for: " + missing);
    }

    @Override public String getName() { return "Model Definitions"; }

    @Override public CompletableFuture<?> run(CachedOutput cache) {
        files.clear();
        checks.clear();
        var simpleModels = new SimpleModelCollector();
        registerModels(new BlockModelGenerators(this, simpleModels), new ItemModelGenerators(this, simpleModels));
        validateBlocks();
        finalizeAndValidateItems();
        checks.forEach(check -> check.accept(cache));
        return CompletableFuture.allOf(
                simpleModels.save(cache, modelPathProvider),
                DataProvider.saveAll(cache, json -> json, path -> path, files));
    }

    void blockState(Identifier id, JsonObject json) {
        if (files.putIfAbsent(blockStatePathProvider.json(id), json) != null)
            throw new IllegalStateException("Duplicate blockstate definition for " + id);
        checks.add(cache -> cache.registry(id, "blockstates", "block", id, false, false));
    }

    private void item(Identifier id, JsonObject json) {
        if (files.putIfAbsent(itemInfoPathProvider.json(id), json) != null)
            throw new IllegalStateException("Duplicate item model definition for " + id);
        checks.add(cache -> cache.registry(id, "items", "item", id, false, false));
    }

    void reference(Identifier source, String field, Identifier target) {
        if (!target.getNamespace().equals("minecraft"))
            checks.add(cache -> cache.file(source, field, Path.of("assets", target.getNamespace(),
                    "models", target.getPath() + ".json")));
    }

    void item(Identifier id, Identifier model) {
        reference(id, "model.model", model);
        var reference = new JsonObject();
        reference.addProperty("type", "minecraft:model");
        reference.addProperty("model", model.toString());
        var json = new JsonObject();
        json.add("model", reference);
        item(id, json);
    }

    private static class SimpleModelCollector implements BiConsumer<Identifier, ModelInstance> {
        private final Map<Identifier, ModelInstance> models = new HashMap<>();

        public void accept(Identifier id, ModelInstance contents) {
            Supplier<JsonElement> prev = this.models.put(id, contents);
            if (prev != null) {
                throw new IllegalStateException("Duplicate model definition for " + id);
            }
        }

        public CompletableFuture<?> save(CachedOutput cache, PackOutput.PathProvider pathProvider) {
            return DataProvider.saveAll(cache, Supplier::get, pathProvider::json, this.models);
        }
    }
}
