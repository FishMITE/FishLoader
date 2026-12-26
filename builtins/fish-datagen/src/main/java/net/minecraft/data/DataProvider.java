package net.minecraft.data;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

public interface DataProvider {
    CompletableFuture<?> run(CachedOutput output);
    String getName();

    private static JsonElement sorted(JsonElement value) {
        if (value.isJsonObject()) {
            var result = new JsonObject();
            var object = value.getAsJsonObject();
            for (String key : new TreeSet<>(object.keySet())) result.add(key,sorted(object.get(key)));
            return result;
        }
        if (value.isJsonArray()) {
            var result = new JsonArray();
            value.getAsJsonArray().forEach(e -> result.add(sorted(e)));
            return result;
        }
        return value;
    }

    static CompletableFuture<?> saveStable(CachedOutput output, JsonElement value, Path path) {
        String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create().toJson(sorted(value));
        output.writeIfNeeded(path,(json+"\n").getBytes(StandardCharsets.UTF_8));
        return CompletableFuture.completedFuture(null);
    }
}
