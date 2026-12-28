package org.moddedmite.fishloader.builtin.highway.game.resources;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import java.io.IOException;

public final class DataFiles {
    private DataFiles() {}

    public static byte[] digest(byte[] bytes) {
        try { return java.security.MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    public static final ConditionDiagnostics REPORT = new ConditionDiagnostics(false);

    public interface Consumer {
        void accept(Identifier id, String origin, JsonObject json);
    }

    public static ConditionalOps<JsonElement> conditions(boolean tagsAvailable) {
        return conditions(HolderLookup.Provider.builtins(), tagsAvailable);
    }

    public static ConditionalOps<JsonElement> conditions(HolderLookup.Provider lookup, boolean tagsAvailable) {
        var context = new ConditionContext(lookup, Loader.getInstance()::hasMod, tagsAvailable);
        return new ConditionalOps<>(JsonOps.INSTANCE, lookup, context);
    }

    public static JsonObject readObject(JsonReader reader) throws IOException {
        return readJson(reader).getAsJsonObject();
    }

    public static JsonElement readJson(JsonReader reader) throws IOException {
        reader.setStrictness(Strictness.STRICT);
        var json = readValue(reader);
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing JSON");
        return json;
    }

    // Preserve the strict tag reader's duplicate checks, including inside condition envelopes.
    private static JsonElement readValue(JsonReader reader) throws IOException {
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                var json = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (json.has(name)) throw new IOException("Duplicate field " + reader.getPath());
                    json.add(name, readValue(reader));
                }
                reader.endObject();
                yield json;
            }
            case BEGIN_ARRAY -> {
                var array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) array.add(readValue(reader));
                reader.endArray();
                yield array;
            }
            default -> JsonParser.parseReader(reader);
        };
    }
}
