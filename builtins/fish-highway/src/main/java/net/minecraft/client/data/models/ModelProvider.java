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

    protected final void model(Identifier id,ModelTemplate template) {
        var json=template.build();
        if (json.has("textures")) json.getAsJsonObject("textures").entrySet().forEach(entry->{
            String value=entry.getValue().getAsString();
            if (!value.startsWith("#")) reference(id,"textures."+entry.getKey(),Identifier.parse(value),true);
        });
        write("models",id,json);
    }

    public static final class ModelTemplate {
        private final JsonObject json=new JsonObject();

        private JsonObject section(String key) {
            if (!json.has(key)) json.add(key,new JsonObject());
            return json.getAsJsonObject(key);
        }

        public ModelTemplate material(String layer,boolean ao,int emission,float alpha,boolean doubleSided) {
            if (emission<0 || emission>15 || !(alpha>=0 && alpha<=1)) throw new IllegalArgumentException();
            json.addProperty("render_type",layer);
            json.addProperty("ambientocclusion",ao);
            json.addProperty("light_emission",emission);
            json.addProperty("alpha",alpha);
            json.addProperty("double_sided",doubleSided);
            return this;
        }
        public ModelTemplate parent(Identifier id) { json.addProperty("parent",id.toString()); return this; }
        public ModelTemplate texture(String key,Identifier id) {
            section("textures").addProperty(key,id.toString());
            return this;
        }
        public ModelTemplate elements(com.google.gson.JsonArray elements) {
            json.add("elements",elements.deepCopy());
            return this;
        }
        public ModelTemplate display(String context,JsonObject pose) {
            section("display").add(context,pose.deepCopy());
            return this;
        }
        public ModelTemplate transform(JsonObject pose) { json.add("transform",pose.deepCopy()); return this; }
        public ModelTemplate loader(Identifier id) { json.addProperty("loader",id.toString()); return this; }
        public ModelTemplate obj(Identifier file,boolean flipV) {
            loader(Identifier.parse("neoforge:obj"));
            json.addProperty("model",file.toString());
            json.addProperty("flip_v",flipV);
            return this;
        }
        public ModelTemplate child(String key,Identifier id) {
            loader(Identifier.parse("neoforge:composite"));
            section("children").addProperty(key,id.toString());
            return this;
        }
        public ModelTemplate conditional(Identifier yes,Identifier fallback,
                net.neoforged.neoforge.common.conditions.ICondition... conditions) {
            if (conditions.length==0) throw new IllegalArgumentException("Expected conditions");
            loader(Identifier.parse("neoforge:conditional"));
            net.neoforged.neoforge.common.conditions.ICondition.writeConditions(
                    net.minecraft.core.HolderLookup.Provider.builtins(),json,conditions);
            json.addProperty("model",yes.toString());
            json.addProperty("fallback",fallback.toString());
            return this;
        }
        public JsonObject build() { return json.deepCopy(); }
    }
}
