package net.minecraft.util;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSyntaxException;
import com.google.gson.Strictness;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import java.io.Reader;
import org.apache.commons.lang3.StringUtils;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;

public class GsonHelper {
    public static boolean isStringValue(JsonElement node) {
        return !node.isJsonPrimitive() ? false : node.getAsJsonPrimitive().isString();
    }

    public static String convertToString(JsonElement element, String name) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a string, was " + getType(element));
        }
    }

    public static String getAsString(JsonObject object, String name) {
        if (object.has(name)) {
            return convertToString(object.get(name), name);
        } else {
            throw new JsonSyntaxException("Missing " + name + ", expected to find a string");
        }
    }

    public static String getAsString(JsonObject object, String name, String def) {
        return object.has(name) ? convertToString(object.get(name), name) : def;
    }

    public static boolean convertToBoolean(JsonElement element, String name) {
        if (element.isJsonPrimitive()) {
            return element.getAsBoolean();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a Boolean, was " + getType(element));
        }
    }

    public static boolean getAsBoolean(JsonObject object, String name, boolean def) {
        return object.has(name) ? convertToBoolean(object.get(name), name) : def;
    }

    public static float convertToFloat(JsonElement element, String name) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsFloat();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a Float, was " + getType(element));
        }
    }

    public static float getAsFloat(JsonObject object, String name, float def) {
        return object.has(name) ? convertToFloat(object.get(name), name) : def;
    }

    public static int convertToInt(JsonElement element, String name) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsInt();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a Int, was " + getType(element));
        }
    }

    public static int getAsInt(JsonObject object, String name, int def) {
        return object.has(name) ? convertToInt(object.get(name), name) : def;
    }

    public static JsonObject convertToJsonObject(JsonElement element, String name) {
        if (element.isJsonObject()) {
            return element.getAsJsonObject();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a JsonObject, was " + getType(element));
        }
    }

    public static JsonArray convertToJsonArray(JsonElement element, String name) {
        if (element.isJsonArray()) {
            return element.getAsJsonArray();
        } else {
            throw new JsonSyntaxException("Expected " + name + " to be a JsonArray, was " + getType(element));
        }
    }

    public static JsonArray getAsJsonArray(JsonObject object, String name) {
        if (object.has(name)) {
            return convertToJsonArray(object.get(name), name);
        } else {
            throw new JsonSyntaxException("Missing " + name + ", expected to find a JsonArray");
        }
    }

    public static JsonArray getAsJsonArray(JsonObject object, String name, JsonArray def) {
        return object.has(name) ? convertToJsonArray(object.get(name), name) : def;
    }

    public static String getType(JsonElement element) {
        String value = StringUtils.abbreviateMiddle(String.valueOf(element), "...", 10);
        if (element == null) {
            return "null (missing)";
        }

        if (element.isJsonNull()) {
            return "null (json)";
        }

        if (element.isJsonArray()) {
            return "an array (" + value + ")";
        }

        if (element.isJsonObject()) {
            return "an object (" + value + ")";
        }

        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                return "a number (" + value + ")";
            }

            if (primitive.isBoolean()) {
                return "a boolean (" + value + ")";
            }
        }

        return value;
    }

    public static <T> T fromNullableJson(Gson gson, Reader reader, TypeToken<T> type) {
        try {
            JsonReader jsonReader = new JsonReader(reader);
            jsonReader.setStrictness(Strictness.STRICT);
            return gson.getAdapter(type).read(jsonReader);
        } catch (IOException e) {
            throw new JsonParseException(e);
        }
    }

    public static <T> T fromJson(Gson gson, Reader reader, TypeToken<T> type) {
        T result = fromNullableJson(gson, reader, type);
        if (result == null) {
            throw new JsonParseException("JSON data was null or empty");
        } else {
            return result;
        }
    }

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
