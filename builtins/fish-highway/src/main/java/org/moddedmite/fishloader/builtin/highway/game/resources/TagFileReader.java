package org.moddedmite.fishloader.builtin.highway.game.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.tags.TagFile;

import java.io.IOException;

public final class TagFileReader {
    public static TagFile read(JsonObject root) throws IOException {
        validate(root, "replace", "values", "$");
        var values = root.getAsJsonArray("values");
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                var entry = values.get(i);
                if (entry.isJsonObject()) validate(entry.getAsJsonObject(), "required", "id", "$.values[" + i + "]");
            }
        }
        var result = TagFile.CODEC.parse(JsonOps.INSTANCE, root);
        if (result.isSuccess()) return result.getOrThrow();
        // Only decode entries again on failure, to recover the precise path lost by DFU's list codec.
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                int index = i;
                TagFile.TagEntry.CODEC.parse(JsonOps.INSTANCE, values.get(i))
                        .getOrThrow(message -> new IOException("$.values[" + index + "]: " + message));
            }
        }
        throw new IOException("$: " + result.error().orElseThrow().message());
    }

    // DFU ignores unknown fields and accepts numbers as booleans. Only validate active definitions.
    private static void validate(JsonObject json, String flag, String field, String path) throws IOException {
        for (String key : json.keySet()) {
            if (key.equals(flag)) {
                var value = json.get(key);
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
                    throw new IOException("Expected boolean at " + path + "." + flag);
            } else if (!key.equals(field)) {
                throw new IOException("Unknown field " + path + "." + key);
            }
        }
    }
}
