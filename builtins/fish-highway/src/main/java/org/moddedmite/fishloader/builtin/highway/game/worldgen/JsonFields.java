package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;

/** Strict field reads. Gson's primitive conversions otherwise accept strings and truncate fractions. */
public final class JsonFields {
    private JsonFields() {}

    public static JsonElement field(JsonObject o, String k) {
        if (!o.has(k)) throw new IllegalArgumentException("Missing $." + k);
        return o.get(k);
    }

    public static JsonArray array(JsonObject o, String k) {
        var value = field(o,k);
        if (!value.isJsonArray()) throw new IllegalArgumentException("Expected array at $." + k);
        return value.getAsJsonArray();
    }

    public static String string(JsonElement e, String k) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Expected string at $." + k);
        return e.getAsString();
    }

    public static double number(JsonElement e, String k) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber() || !Double.isFinite(e.getAsDouble())) {
            throw new IllegalArgumentException("Expected finite number at $." + k);
        }
        return e.getAsDouble();
    }

    public static double number(JsonObject o, String k) { return number(field(o,k), k); }

    public static float value(JsonElement e, String k) {
        double n = number(e,k);
        if (Math.abs(n) > 1e6) throw new IllegalArgumentException("Invalid density at $." + k);
        return (float) n;
    }

    public static float value(JsonObject o, String k) { return value(field(o,k), k); }

    public static int integer(JsonElement e, String k) {
        double v = number(e,k);
        if (v != (int) v) throw new IllegalArgumentException("Expected integer at $." + k);
        return (int) v;
    }

    public static int integer(JsonObject o, String k) { return integer(field(o,k),k); }

    public static <T extends Enum<T>> T choice(JsonObject o, String k, Class<T> type) {
        String s = string(field(o,k), k);
        for (T v : type.getEnumConstants()) {
            if (v.name().toLowerCase(Locale.ROOT).equals(s)) return v;
        }
        throw new IllegalArgumentException("Invalid $." + k + " " + s);
    }
}
