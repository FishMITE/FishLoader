package net.minecraft.data;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.common.conditions.*;
import java.util.List;
import java.util.Optional;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

public interface DataProvider {
    @FunctionalInterface
    interface Factory<T extends DataProvider> {
        T create(PackOutput output);
    }

    CompletableFuture<?> run(CachedOutput output);
    String getName();

    static <T> CompletableFuture<?> saveStable(CachedOutput output, net.minecraft.core.HolderGetter.Provider registries,
                                               Codec<T> codec, T value, Path path) {
        return saveStable(output, codec.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), value)
                .getOrThrow(error -> new IllegalArgumentException(path + ": " + error)), path);
    }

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

    /** Datagen always writes the envelope, regardless of which optional mods happen to be installed. */
    static CompletableFuture<?> saveStable(CachedOutput output, JsonElement value, Path path, List<ICondition> conditions) {
        if (conditions.isEmpty()) return saveStable(output, value, path);
        var body = new WithConditions<Dynamic<?>>(conditions, new Dynamic<>(JsonOps.INSTANCE, value));
        var json = ConditionalOps.createConditionalCodecWithConditions(Codec.PASSTHROUGH)
                .encodeStart(JsonOps.INSTANCE, Optional.of(body))
                .getOrThrow(error -> new IllegalArgumentException(path + ": " + error));
        return saveStable(output, json, path);
    }

    static CompletableFuture<?> saveStable(CachedOutput output, JsonElement value, Path path) {
        String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create().toJson(sorted(value));
        output.writeIfNeeded(path,(json+"\n").getBytes(StandardCharsets.UTF_8));
        return CompletableFuture.completedFuture(null);
    }
}
