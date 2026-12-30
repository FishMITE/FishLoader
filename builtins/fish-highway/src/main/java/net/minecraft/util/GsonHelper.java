package net.minecraft.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;

public class GsonHelper {
    public static void writeValue(JsonWriter out, JsonElement value, Comparator<String> keyComparator) throws IOException {
        if (value == null || value.isJsonNull()) {
            out.nullValue();
        } else if (value.isJsonPrimitive()) {
            JsonPrimitive primitive = value.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                out.value(primitive.getAsNumber());
            } else if (primitive.isBoolean()) {
                out.value(primitive.getAsBoolean());
            } else {
                out.value(primitive.getAsString());
            }
        } else if (value.isJsonArray()) {
            out.beginArray();

            for (JsonElement e : value.getAsJsonArray()) {
                writeValue(out, e, keyComparator);
            }

            out.endArray();
        } else {
            if (!value.isJsonObject()) {
                throw new IllegalArgumentException("Couldn't write " + value.getClass());
            }

            out.beginObject();

            for (Entry<String, JsonElement> e : sortByKeyIfNeeded(value.getAsJsonObject().entrySet(), keyComparator)) {
                out.name(e.getKey());
                writeValue(out, e.getValue(), keyComparator);
            }

            out.endObject();
        }
    }

    private static Collection<Entry<String, JsonElement>> sortByKeyIfNeeded(
        Collection<Entry<String, JsonElement>> elements, Comparator<String> keyComparator
    ) {
        if (keyComparator == null) {
            return elements;
        }

        List<Entry<String, JsonElement>> sorted = new ArrayList<>(elements);
        sorted.sort(Entry.comparingByKey(keyComparator));
        return sorted;
    }
}
