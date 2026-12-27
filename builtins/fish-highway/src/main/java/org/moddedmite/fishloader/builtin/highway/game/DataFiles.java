package org.moddedmite.fishloader.builtin.highway.game;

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
import org.moddedmite.fishloader.builtin.highway.api.ConditionDiagnostics;

import java.io.IOException;
import java.nio.file.*;
import java.util.HashSet;
import java.util.Set;

final class DataFiles {
    static final ConditionDiagnostics REPORT = new ConditionDiagnostics(false);

    interface Consumer {
        void accept(Identifier id, String origin, JsonObject json);
    }

    static ConditionalOps<JsonElement> conditions(boolean tagsAvailable) {
        var lookup = HolderLookup.Provider.builtins();
        var context = new ConditionContext(lookup, Loader.getInstance()::hasMod, tagsAvailable);
        return new ConditionalOps<>(JsonOps.INSTANCE, lookup, context);
    }

    static JsonObject readObject(JsonReader reader) throws IOException {
        reader.setStrictness(Strictness.STRICT);
        var json = readValue(reader).getAsJsonObject();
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

    /** The caller can distinguish a filtered binding from a genuinely missing file. */
    static Set<Identifier> read(String mod, Path root, String directory, Consumer consumer) throws IOException {
        return read(mod, root, directory, consumer, conditions(true), REPORT);
    }

    static Set<Identifier> read(String mod, Path root, String directory, Consumer consumer,
                                ConditionalOps<JsonElement> ops, ConditionDiagnostics report) throws IOException {
        return read(mod, root, directory, consumer, ops, report, (id, origin) -> {});
    }

    static Set<Identifier> read(String mod, Path root, String directory, Consumer consumer,
                                ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
                                java.util.function.BiConsumer<Identifier, String> filtered) throws IOException {
        var skipped = new HashSet<Identifier>();
        try (var namespaces = Files.list(root)) {
            for (Path namespace : namespaces.filter(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                var folder = namespace.resolve(directory);
                if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) continue;
                try (var files = Files.walk(folder)) {
                    for (Path file : files.filter(p -> p.toString().endsWith(".json"))
                            .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                        String name = folder.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                        var id = Identifier.fromNamespaceAndPath(namespace.getFileName().toString(), name.substring(0, name.length()-5));
                        String origin = mod + " " + file;
                        try (var reader = new JsonReader(Files.newBufferedReader(file))) {
                            var json = readObject(reader);
                            var body = report == null ? ops.filter(json) : report.filter(ops, json, mod, directory, id, origin);
                            if (body.isPresent()) consumer.accept(id, origin, body.get().getAsJsonObject());
                            else {
                                skipped.add(id);
                                filtered.accept(id, origin);
                            }
                        } catch (IOException | RuntimeException e) {
                            throw new IOException("Invalid " + directory + " " + origin + ": " + e.getMessage(), e);
                        }
                    }
                }
            }
        }
        return skipped;
    }
}
