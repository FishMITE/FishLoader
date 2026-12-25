package org.moddedmite.fishloader.builtin.legacy.game;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.config.ModConfig;
import net.xiaoyu233.fml.FishLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

/** Explicit modern key maps take precedence; old namespace arguments are intentionally ignored. */
public final class LegacyTypeNames {
    private final Map<String, Identifier> overrides = new HashMap<>();

    public LegacyTypeNames(String table) {
        var file = ModConfig.DIRECTORY.resolve("fish-highway/legacy-" + table + ".json");
        if (Files.notExists(file)) return;
        var keys = new HashSet<Identifier>();
        try (var reader = new JsonReader(Files.newBufferedReader(file))) {
            reader.setStrictness(Strictness.STRICT);
            reader.beginObject();
            while (reader.hasNext()) {
                String alias = reader.nextName();
                if (reader.peek() != JsonToken.STRING) throw new IllegalArgumentException("Expected key for " + alias);
                String text = reader.nextString();
                var key = Identifier.parse(text);
                if (alias.isBlank() || !text.equals(key.toString()) || key.getPath().isEmpty()
                        || !keys.add(key) || overrides.putIfAbsent(alias, key) != null) {
                    throw new IllegalArgumentException("Invalid or duplicate mapping " + alias + " -> " + text);
                }
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing data");
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Invalid " + file + ": " + error.getMessage(), error);
        }
    }

    public Identifier resolve(Class<?> implementation, String alias) {
        var configured = overrides.get(alias);
        if (configured != null) return configured;
        int colon = alias.indexOf(':');
        if (colon >= 0) alias = alias.substring(colon + 1);
        String path = alias.replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2")
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        String namespace = FishLoader.getModIdForClass(implementation).orElse(null);
        if (namespace == null || namespace.isEmpty() || path.isEmpty()) {
            throw new IllegalArgumentException("Cannot derive a modern key for legacy name " + alias
                    + " from " + implementation.getName() + "; add an explicit legacy type mapping");
        }
        return Identifier.fromNamespaceAndPath(namespace.toLowerCase(Locale.ROOT), path);
    }
}
