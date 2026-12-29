package net.minecraft.client.data.models;

import java.util.Map;
import com.google.gson.*;
import net.minecraft.resources.Identifier;

public final class ItemModelGenerators {
    private final ModelProvider output;

    ItemModelGenerators(ModelProvider output) { this.output = output; }

    public void generateFlatItem(Identifier item) {
        generateFlatItem(item, item.withPrefix("item/"));
    }

    public void generateFlatItem(Identifier item, Identifier texture) {
        var model = item.withPrefix("item/");
        output.model(model, "item/generated", Map.of("layer0", texture));
        output.item(item, model);
    }

    public void generateHandheldItem(Identifier item, Identifier texture) {
        var model = item.withPrefix("item/");
        output.model(model, "item/handheld", Map.of("layer0", texture));
        output.item(item, model);
    }

    public void definition(Identifier item,JsonObject node) {
        var json=new JsonObject();
        json.add("model",node.deepCopy());
        output.write("items",item,json);
    }

    private static JsonObject node(String type) {
        var json=new JsonObject();
        json.addProperty("type","minecraft:"+type);
        return json;
    }

    public static JsonObject model(Identifier id) {
        var json=node("model");
        json.addProperty("model",id.toString());
        return json;
    }

    public static JsonObject empty() { return node("empty"); }

    public static JsonObject composite(JsonObject... parts) {
        var json=node("composite");
        var array=new JsonArray();
        for (var part:parts) array.add(part);
        json.add("models",array);
        return json;
    }

    public static JsonObject condition(Identifier property,JsonObject yes,JsonObject no) {
        var json=node("condition");
        json.addProperty("property",property.toString());
        json.add("on_true",yes);
        json.add("on_false",no);
        return json;
    }

    public static JsonObject select(Identifier property,Map<String,JsonObject> cases,JsonObject fallback) {
        var json=node("select");
        json.addProperty("property",property.toString());
        var rows=new JsonArray();
        cases.forEach((key,value)->{
            var row=new JsonObject();
            row.addProperty("when",key);
            row.add("model",value);
            rows.add(row);
        });
        json.add("cases",rows);
        json.add("fallback",fallback);
        return json;
    }

    public static JsonObject range(Identifier property,Map<Double,JsonObject> thresholds,JsonObject fallback) {
        var json=node("range_dispatch");
        json.addProperty("property",property.toString());
        var rows=new JsonArray();
        new java.util.TreeMap<>(thresholds).forEach((key,value)->{
            if (!Double.isFinite(key)) throw new IllegalArgumentException("Invalid threshold");
            var row=new JsonObject();
            row.addProperty("threshold",key);
            row.add("model",value);
            rows.add(row);
        });
        json.add("entries",rows);
        json.add("fallback",fallback);
        return json;
    }
}
