package net.minecraft.network.chat;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.util.*;

/** Immutable text tree. The R196 display tag only receives its plain-text projection. */
public class Component {
    final JsonObject content;

    Component(JsonObject content) { this.content = content; }

    public static Component translatable(String key) {
        var text = new JsonObject();
        text.addProperty("translate", Objects.requireNonNull(key));
        return new Component(text);
    }

    public static Component literal(String value) {
        var text = new JsonObject();
        text.addProperty("text", Objects.requireNonNull(value));
        return new Component(text);
    }

    public static MutableComponent translatable(String key, Object... arguments) {
        var result = translatable(key).copy();
        var args = new JsonArray();
        for (var arg : arguments) args.add(arg instanceof Component text ? text.content.deepCopy() : literal(String.valueOf(arg)).content);
        result.content.add("with", args);
        return result;
    }

    public MutableComponent copy() { return new MutableComponent(content.deepCopy()); }

    private static final Codec<Component> TREE = Codec.PASSTHROUGH.comapFlatMap(value -> {
        try {
            return DataResult.success(new Component(normalize(value.convert(JsonOps.INSTANCE).getValue(), 0)));
        } catch (RuntimeException ex) {
            return DataResult.error(() -> "Invalid text component: " + ex.getMessage());
        }
    }, value -> new Dynamic<>(JsonOps.INSTANCE, value.content.deepCopy()));

    // JSON supports string shorthand. R196 NBT lists must use one tag type for every line.
    public static final Codec<Component> CODEC = Codec.of(new Encoder<>() {
        @Override public <T> DataResult<T> encode(Component value, DynamicOps<T> ops, T prefix) {
            if (ops.empty() instanceof JsonElement && value.content.size() == 1 && value.content.has("text"))
                return Codec.STRING.encode(value.getString(), ops, prefix);
            return TREE.encode(value, ops, prefix);
        }
    }, TREE);

    private static JsonObject normalize(JsonElement input, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Text nesting exceeds 64");
        if (input.isJsonPrimitive() && input.getAsJsonPrimitive().isString()) return literal(input.getAsString()).content;
        if (input.isJsonArray()) {
            if (input.getAsJsonArray().isEmpty()) throw new IllegalArgumentException("Empty text array");
            var group = literal("").content;
            group.add("extra", input);
            input = group;
        }
        var text = input.getAsJsonObject().deepCopy();
        if (List.of("text", "translate", "keybind", "selector", "score", "nbt").stream().noneMatch(text::has))
            throw new IllegalArgumentException("Missing text content");
        for (var key : List.of("text", "translate", "keybind", "selector", "nbt", "fallback"))
            if (text.has(key) && !text.getAsJsonPrimitive(key).isString()) throw new IllegalArgumentException(key);
        for (var key : List.of("bold", "italic", "underlined", "strikethrough", "obfuscated"))
            if (text.has(key) && text.getAsJsonPrimitive(key).isNumber()) text.addProperty(key, text.get(key).getAsInt() != 0);
        for (var key : List.of("extra", "with")) {
            if (!text.has(key)) continue;
            var children = new JsonArray();
            for (var child : text.getAsJsonArray(key)) children.add(normalize(child, depth + 1));
            text.add(key, children);
        }
        return text;
    }

    public String getString(java.util.function.UnaryOperator<String> translate) {
        if (content.has("translate")) return translate.apply(content.get("translate").getAsString());
        return getString();
    }

    public String getString() {
        var result = new StringBuilder();
        append(content, result);
        return result.toString();
    }

    private static void append(JsonObject text, StringBuilder output) {
        for (var key : List.of("text", "fallback", "translate", "keybind", "selector", "nbt", "score"))
            if (text.has(key)) {
                output.append(text.get(key).isJsonPrimitive() ? text.get(key).getAsString() : text.get(key).toString());
                break;
            }
        if (text.has("extra")) for (var child : text.getAsJsonArray("extra")) append(child.getAsJsonObject(), output);
    }

    @Override public boolean equals(Object obj) { return obj instanceof Component other && content.equals(other.content); }
    @Override public int hashCode() { return content.hashCode(); }
    @Override public String toString() { return content.toString(); }
}
