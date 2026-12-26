package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.List;

/** Unresolved names only. A later pack may replace a definition before references are checked. */
record TagFile(List<TagEntry> values, boolean replace) {
    record TagEntry(Identifier id, boolean nested, boolean required) {
        private static final Codec<TagEntry> NAME = Codec.STRING.comapFlatMap(name -> {
            boolean nested = name.startsWith("#");
            var id = Identifier.tryParse(nested ? name.substring(1) : name);
            return id == null || id.getPath().isEmpty()
                    ? DataResult.error(() -> "Invalid reference " + name)
                    : DataResult.success(new TagEntry(id, nested, true));
        }, entry -> (entry.nested ? "#" : "") + entry.id);

        private static final Codec<TagEntry> OBJECT = RecordCodecBuilder.create(instance -> instance.group(
                NAME.fieldOf("id").forGetter((TagEntry entry) -> entry),
                Codec.BOOL.optionalFieldOf("required", true).forGetter(TagEntry::required)
        ).apply(instance, (entry, required) -> new TagEntry(entry.id, entry.nested, required)));

        static final Codec<TagEntry> CODEC = Codec.either(NAME, OBJECT).xmap(
                either -> either.map(entry -> entry, entry -> entry),
                entry -> entry.required ? Either.left(entry) : Either.right(entry));
    }

    static final Codec<TagFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TagEntry.CODEC.listOf().fieldOf("values").forGetter(TagFile::values),
            Codec.BOOL.optionalFieldOf("replace", false).forGetter(TagFile::replace)
    ).apply(instance, TagFile::new));

    static TagFile read(JsonReader reader) throws IOException {
        reader.setStrictness(Strictness.STRICT);
        var root = object(reader, true);
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Expected one tag object");
        var result = CODEC.parse(JsonOps.INSTANCE, root);
        if (result.isSuccess()) return result.getOrThrow();
        // Only walk entries again on failure, to recover the precise path lost by DFU's list codec.
        var values = root.getAsJsonArray("values");
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                int index = i;
                TagEntry.CODEC.parse(JsonOps.INSTANCE, values.get(i))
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
