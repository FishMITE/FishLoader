package org.moddedmite.fishloader.config;

import net.xiaoyu233.fml.config.ConfigCategory;
import net.xiaoyu233.fml.config.ConfigEntry;
import net.xiaoyu233.fml.config.ConfigRegistry;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;

/** A single file's private editing session. Only save() publishes to the registry. */
@SuppressWarnings("deprecation")
public final class ConfigDraft {
    public static final class Item {
        public final String path, group, translation, range, groupTranslation, groupComment;
        public final ConfigEntry<?> entry;
        public final RestartType restart;
        public final Object elementExample;
        private final JsonElement defaults;
        private JsonElement initial;
        private final ModConfigSpec.ConfigValue<?> definition;
        public ModConfigSpec.ConfigValue<?> definition() { return definition; }
        public ModConfigSpec.Range<?> bounds() {
            return definition == null ? null : definition.getSpec().getRange();
        }

        private Item(ModConfigSpec schema, String group, ConfigEntry<?> entry, ModConfigSpec.ConfigValue<?> spec) {
            this.entry = entry;
            definition = spec;
            this.group = group;
            var parts = List.of(group.split("\\."));
            groupTranslation = schema == null ? null : schema.getLevelTranslationKey(parts);
            groupComment = schema == null ? null : schema.getLevelComment(parts);
            path = group.isEmpty() ? entry.getName() : group + "." + entry.getName();
            translation = spec == null ? null : spec.getTranslationKey();
            range = spec == null ? null : spec.getRange();
            elementExample = spec == null ? null : spec.getElementExample();
            restart = spec != null ? spec.restartType() : entry.requiresRestart() ? RestartType.GAME : RestartType.NONE;
            initial = unwrap(entry.write());
            defaults = unwrap(entry.writeDefault());
        }

        private static JsonElement unwrap(JsonElement value) {
            return (value.isJsonObject() ? value.getAsJsonObject().get("value") : value).deepCopy();
        }

        private boolean pending(JsonElement value) {
            if (restart == RestartType.NONE) return false;
            Object running = definition == null ? entry.getCurrentValue() : definition.get();
            return !Objects.equals(running, entry.getCodec().read(value));
        }

        public JsonElement defaults() { return defaults.deepCopy(); }

        public JsonElement parse(String text) {
            if (initial.isJsonPrimitive() && initial.getAsJsonPrimitive().isString()) return new JsonPrimitive(text);
            if (initial.isJsonPrimitive() && initial.getAsJsonPrimitive().isNumber())
                return new JsonPrimitive(new java.math.BigDecimal(text.strip()));
            return JsonParser.parseString(text);
        }

        public JsonElement parseElement(String text, JsonElement previous) {
            if (elementExample instanceof String || previous != null && previous.isJsonPrimitive()
                    && previous.getAsJsonPrimitive().isString()) return new JsonPrimitive(text);
            if (elementExample instanceof Number) return new JsonPrimitive(new java.math.BigDecimal(text.strip()));
            if (elementExample == null && previous == null) {
                try {
                    var parsed = JsonParser.parseString(text);
                    if (parsed.isJsonPrimitive() && !parsed.getAsJsonPrimitive().isString()) return parsed;
                } catch (JsonParseException ignored) {}
                return new JsonPrimitive(text);
            }
            return JsonParser.parseString(text);
        }
    }

    private final ConfigRegistry file;
    private final List<Item> items = new ArrayList<>();
    private final Deque<Map<Item, JsonElement>> undo = new ArrayDeque<>();
    private Map<Item, JsonElement> changes = Map.of();

    public ConfigDraft(ConfigRegistry file, ModConfigSpec spec) {
        this.file = Objects.requireNonNull(file);
        var definitions = new HashMap<String, ModConfigSpec.ConfigValue<?>>();
        if (spec != null) {
            if (ConfigAccess.clientFile(spec).orElse(null) != file) throw new IllegalStateException("Inactive config");
            for (var value : spec.getValues()) definitions.put(String.join(".", value.getPath()), value);
        }
        collect(spec, file.getRoot(), "", definitions);
    }

    private void collect(ModConfigSpec schema, ConfigCategory category, String group, Map<String, ModConfigSpec.ConfigValue<?>> definitions) {
        for (var child : category.getChild()) {
            String path = group.isEmpty() ? child.getName() : group + "." + child.getName();
            if (child instanceof ConfigCategory sub) collect(schema, sub, path, definitions);
            else if (child instanceof ConfigEntry<?> entry) items.add(new Item(schema, group, entry, definitions.get(path)));
        }
    }

    public List<Item> items() { return List.copyOf(items); }
    public boolean dirty(Item item) { return changes.containsKey(item); }
    public boolean dirty() { return !changes.isEmpty(); }
    public boolean canUndo() { return !undo.isEmpty(); }
    public void undo() { if (canUndo()) changes = undo.pop(); }
    public JsonElement value(Item item) { return changes.getOrDefault(item, item.initial).deepCopy(); }

    private static <T> JsonElement validate(ConfigEntry<T> entry, JsonElement input) {
        T decoded = entry.getCodec().read(input);
        T normalized = entry.normalize(decoded);
        var encoded = entry.getCodec().write(normalized);
        if (!Objects.equals(decoded, normalized) || input.isJsonPrimitive() && input.getAsJsonPrimitive().isNumber()
                && input.getAsBigDecimal().compareTo(encoded.getAsBigDecimal()) != 0)
            throw new IllegalArgumentException("Out of range");
        return encoded;
    }

    public void set(Item item, JsonElement input) {
        if (!items.contains(item)) throw new IllegalArgumentException("Foreign setting");
        var next = new LinkedHashMap<>(changes);
        put(next, item, validate(item.entry, input));
        replace(next);
    }

    private void put(Map<Item, JsonElement> next, Item item, JsonElement value) {
        // JsonElement.equals may round large longs.
        if (item.initial.toString().equals(value.toString())) next.remove(item);
        else next.put(item, value);
    }

    private void replace(Map<Item, JsonElement> next) {
        if (next.keySet().equals(changes.keySet()) && next.entrySet().stream()
                .allMatch(e -> changes.get(e.getKey()).toString().equals(e.getValue().toString()))) return;
        undo.push(changes);
        changes = next;
    }

    public void resetAll() {
        resetGroup("");
    }

    public void resetGroup(String group) {
        var next = new LinkedHashMap<>(changes);
        for (var item : items) if (group.isEmpty() || item.group.equals(group) || item.group.startsWith(group + "."))
            put(next, item, item.defaults);
        replace(next);
    }

    public RestartType restart() {
        return items.stream().filter(i -> i.pending(changes.getOrDefault(i, i.initial)))
                .map(i -> i.restart).max(Comparator.naturalOrder()).orElse(RestartType.NONE);
    }

    public java.util.concurrent.CompletableFuture<RestartType> savePrivateWorld() {
        var copy = changes;
        return ConfigAccess.submitLocalWorld(() -> commit(copy));
    }

    /** Local files save synchronously. A private world commits on its server thread. */
    public RestartType save() throws IOException {
        var pending = commit(changes);
        for (var item : items) item.initial = Item.unwrap(item.entry.write());
        changes = Map.of();
        undo.clear();
        return pending;
    }

    private RestartType commit(Map<Item,JsonElement> values) throws IOException {
        if (values.isEmpty()) return RestartType.NONE;
        var batch = new LinkedHashMap<ConfigEntry<?>, JsonElement>();
        for (var item : values.keySet()) {
            if (!Item.unwrap(item.entry.write()).toString().equals(item.initial.toString()))
                throw new IllegalStateException("Setting changed since opening " + item.path);
            batch.put(item.entry, values.get(item));
        }
        var result = file.saveEdits(batch);
        if (!result.successful()) throw new IOException(result.error());
        return items.stream().filter(i -> i.pending(values.getOrDefault(i, i.initial)))
                .map(i -> i.restart).max(Comparator.naturalOrder()).orElse(RestartType.NONE);
    }
}
