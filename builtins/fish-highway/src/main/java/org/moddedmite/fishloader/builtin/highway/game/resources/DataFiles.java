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
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class DataFiles {
    private final ResourceManager resources;
    private final Set<String> mods;
    private final boolean local;
    private final Map<Source, String> decisions = new HashMap<>();

    DataFiles(ResourceManager resources, Set<String> mods, boolean local) {
        this.resources = resources;
        this.mods = Set.copyOf(mods);
        this.local = local;
    }

    /** Stable across lookups. Resource instances are recreated by the shared manager. */
    public record Source(String pack, Identifier location) {
        @Override public String toString() {
            return pack + " data/" + location.getNamespace() + "/" + location.getPath();
        }
    }

    public final class File {
        private final FileToIdConverter converter;
        private final Resource resource;
        private final Source source;

        private File(FileToIdConverter converter, Identifier location, Resource resource) {
            this.converter = converter;
            this.resource = resource;
            source = new Source(resource.sourcePackId(), location);
        }

        public Identifier id() { return converter.fileToId(source.location); }
        public String sourcePackId() { return source.pack; }
        public String origin() { return source.toString(); }
        public String decision() { return decisions.getOrDefault(source, "indexed"); }
        public String digest() throws IOException { return hash(resource); }

        public JsonElement readJson() throws IOException {
            try (var reader = new JsonReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8.newDecoder()))) {
                return DataFiles.readJson(reader);
            } catch (IOException | RuntimeException ex) {
                throw new IOException("Invalid JSON in " + origin() + ": " + ex.getMessage(), ex);
            }
        }

        public Optional<JsonElement> filter(JsonElement json, ConditionalOps<JsonElement> ops, ConditionDiagnostics report) {
            var body = !json.isJsonObject() ? Optional.of(json) : report == null ? ops.filter(json)
                    : report.filter(ops, json, source.pack, converter.prefix(), id(), origin());
            decisions.put(source, body.isPresent() ? "active" : "condition_false");
            return body;
        }
    }

    private static String hash(Resource resource) throws IOException {
        try (var input = resource.open()) {
            return HexFormat.of().formatHex(digest(input.readAllBytes()));
        }
    }

    public List<File> winners(String directory) {
        var converter = FileToIdConverter.json(directory);
        return converter.listMatchingResources(resources).entrySet().stream()
                .map(entry -> new File(converter, entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(File::id)).toList();
    }

    public List<List<File>> stacks(String directory) {
        var converter = FileToIdConverter.json(directory);
        return converter.listMatchingResourceStacks(resources).entrySet().stream()
                .map(entry -> entry.getValue().stream().map(resource -> new File(converter, entry.getKey(), resource)).toList())
                .toList();
    }

    // R196 recipes and advancements require explicit Mod opt-in. Enabled peer Mods still
    // participate in duplicate checks, while an explicit higher pack replaces the definition.
    public void definitions(String directory, Set<String> enabled, ConditionDiagnostics report,
                            ConditionalOps<JsonElement> ops, Predicate<JsonObject> deferred, Consumer consumer) throws IOException {
        for (var mod : enabled) if (local && !mods.contains("mod/" + mod)) throw new IOException("Missing data root for " + mod);
        for (var stack : stacks(directory)) {
            var selected = new ArrayList<File>();
            for (var file : stack) {
                if (mods.contains(file.sourcePackId())) {
                    if (!enabled.contains(file.sourcePackId().substring("mod/".length()))) continue;
                    if (!selected.isEmpty() && !mods.contains(selected.getFirst().sourcePackId())) selected.clear();
                } else selected.clear();
                selected.add(file);
            }
            for (var file : selected) {
                try {
                    var json = file.readJson().getAsJsonObject();
                    if (deferred.test(json)) continue;
                    file.filter(json, ops, report).ifPresent(body -> consumer.accept(file.id(), file.origin(), body.getAsJsonObject()));
                } catch (RuntimeException error) {
                    throw new IOException("Invalid " + directory + " " + file.origin() + ": " + error.getMessage(), error);
                }
            }
        }
    }

    public Map<Source, String> report() throws IOException {
        return report(Map.of(), "", id -> id.getPath().endsWith(".json"));
    }

    /** Only the selected paths were reloaded. Drop deleted layers and keep unrelated committed rows. */
    public Map<Source, String> report(Map<Source, String> previous, String directory,
                                      ResourceManager.Selector refreshed) throws IOException {
        var result = new LinkedHashMap<Source, String>();
        previous.forEach((source, row) -> {
            if (!refreshed.isIncluded(source.location)) result.put(source, row);
        });
        for (var entry : resources.listResourceStacks(directory, refreshed).entrySet()) {
            for (var resource : entry.getValue()) {
                var source = new Source(resource.sourcePackId(), entry.getKey());
                result.put(source, decisions.getOrDefault(source, "indexed") + " " + hash(resource));
            }
        }
        return Collections.unmodifiableMap(result);
    }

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
        var context = new ReloadConditions(lookup, Loader.getInstance()::hasMod, tagsAvailable);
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
