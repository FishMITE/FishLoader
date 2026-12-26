package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.tags.TagFile;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.serialization.JsonOps;
import java.io.IOException;

final class TagFileReader {
    public static TagFile read(JsonReader reader) throws IOException {
        reader.setStrictness(Strictness.STRICT);
        var root = object(reader, true);
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Expected one tag object");
        var result = TagFile.CODEC.parse(JsonOps.INSTANCE, root);
        if (result.isSuccess()) return result.getOrThrow();
        // Only walk entries again on failure, to recover the precise path lost by DFU's list codec.
        var values = root.getAsJsonArray("values");
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                int index = i;
                TagFile.TagEntry.CODEC.parse(JsonOps.INSTANCE, values.get(i))
                        .getOrThrow(message -> new IOException("$.values[" + index + "]: " + message));
            }
        }
        throw new IOException("$: " + result.error().orElseThrow().message());
    }

    // Check duplicate keys before Gson collapses them and reject coercions such as 1 -> true.
    private static JsonObject object(JsonReader reader, boolean root) throws IOException {
        var json = new JsonObject();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            if (json.has(name)) throw new IOException("Duplicate field " + reader.getPath());
            if (name.equals(root ? "replace" : "required")) {
                json.addProperty(name, reader.nextBoolean());
            } else if (root && name.equals("values")) {
                var values = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) {
                    if (reader.peek() == JsonToken.STRING) values.add(reader.nextString());
                    else values.add(object(reader, false));
                }
                reader.endArray();
                json.add(name, values);
            } else if (!root && name.equals("id")) {
                if (reader.peek() != JsonToken.STRING) throw new IOException("Expected string at " + reader.getPath());
                json.addProperty(name, reader.nextString());
            } else {
                throw new IOException("Unknown field " + reader.getPath());
            }
        }
        reader.endObject();
        return json;
    }
}
