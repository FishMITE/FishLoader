package net.neoforged.neoforge.common;

import com.google.gson.*;
import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.*;
import net.xiaoyu233.fml.config.ModConfig;
import net.xiaoyu233.fml.config.ValueCodec;
import org.moddedmite.fishloader.config.ConfigRegistries;

/** A frozen schema with a single published view for all running values. */
public final class ModConfigSpec {
    public enum RestartType {
        NONE, WORLD, GAME;
        public RestartType with(RestartType other) { return compareTo(other) >= 0 ? this : other; }
    }
    private final List<ConfigValue<?>> keys;
    private final Map<List<String>, String> comments, translations;
    public String getLevelComment(List<String> path) { return comments.get(path); }
    public String getLevelTranslationKey(List<String> path) { return translations.get(path); }
    private final ModConfig storage;
    private final Map<net.xiaoyu233.fml.config.ConfigValue<?>, JsonElement> edits = new HashMap<>();
    private volatile Map<ConfigValue<?>, Object> running;
    private Path path;
    private net.xiaoyu233.fml.config.ConfigRegistry editor;
    private boolean synced;
    private volatile String lastErrorKey = "";
    public String lastErrorKey() { return lastErrorKey; }

    private void recordFailure(Exception failure) {
        String message = String.valueOf(failure.getMessage());
        lastErrorKey = keys.stream().map(k -> k.key)
                .filter(key -> message.startsWith("Invalid setting " + key + ":")).findFirst().orElse("<file>");
    }
    private Runnable changed;

    private ModConfigSpec(Builder builder) {
        storage = ModConfig.create("schema.json", builder.version);
        comments = Map.copyOf(builder.comments);
        translations = Map.copyOf(builder.translations);
        keys = List.copyOf(builder.keys);
        keys.forEach(k -> k.attach(this));
        applyComments(storage.editorRoot(), new ArrayList<>());
    }

    private void applyComments(net.xiaoyu233.fml.config.ConfigCategory group, List<String> path) {
        for (var entry : group.getChild()) {
            if (!(entry instanceof net.xiaoyu233.fml.config.ConfigCategory child)) continue;
            path.add(child.getName());
            var text = comments.get(path);
            if (text != null) child.withComment(text);
            applyComments(child, path);
            path.removeLast();
        }
    }

    public boolean isCorrect(JsonObject document) { return correct(document.deepCopy()) == 0; }
    public int correct(JsonObject document) { return correct(document, (path, oldValue, newValue) -> {}); }

    @FunctionalInterface
    public interface CorrectionListener {
        void onCorrect(List<String> path, JsonElement previous, JsonElement replacement);
    }

    /** Repair only a caller-supplied document. Preserve unknown settings and never publish partial edits. */
    public int correct(JsonObject document, CorrectionListener listener) {
        return correct(document, listener, listener);
    }
    public int correct(JsonObject document, CorrectionListener listener, CorrectionListener commentListener) {
        var defaults = storage.editorRoot().writeDefault();
        int changes = 0;
        for (var key : keys) {
            var path = key.getPath();
            var group = document;
            var schema = defaults;
            for (int i = 0; i < path.size() - 1; i++) {
                var part = path.get(i);
                var prefix = path.subList(0, i + 1);
                schema = schema.getAsJsonObject(part);
                if (!group.has(part) || !group.get(part).isJsonObject())
                    changes += replace(group, part, prefix, new JsonObject(), listener);
                group = group.getAsJsonObject(part);
                if (schema.has("_comment"))
                    changes += replace(group, "_comment", prefix, schema.get("_comment"), commentListener);
            }
            String name = path.getLast();
            var current = group.get(name);
            var wrapper = current != null && current.isJsonObject() ? current.getAsJsonObject() : null;
            var raw = wrapper == null ? current : wrapper.get("value");
            var fixed = key.correctJson(raw);
            if (key.comment != null && wrapper == null) {
                wrapper = new JsonObject();
                wrapper.add("value", fixed);
                changes += replace(group, name, path, wrapper, listener);
            } else if (wrapper != null) changes += replace(wrapper, "value", path, fixed, listener);
            else changes += replace(group, name, path, fixed, listener);
            if (key.comment != null)
                changes += replace(wrapper, "_comment", path, new JsonPrimitive(key.comment), commentListener);
        }
        return changes;
    }
    private static int replace(JsonObject group, String key, List<String> path, JsonElement next, CorrectionListener listener) {
        var old = group.get(key);
        if (old != null && old.toString().equals(next.toString())) return 0;
        listener.onCorrect(path, old, next.deepCopy());
        group.add(key, next);
        return 1;
    }

    public boolean isEmpty() { return keys.isEmpty(); }
    public Map<List<String>, ValueSpec> getSpec() {
        var result = new LinkedHashMap<List<String>, ValueSpec>();
        keys.forEach(k -> result.put(k.getPath(), k.getSpec()));
        return Collections.unmodifiableMap(result);
    }

    public synchronized void bind(Path file, boolean synced, Runnable callback) {
        bind(file, synced, false, callback);
    }

    public synchronized void bind(Path file, boolean synced, boolean startup, Runnable callback) {
        if (changed != null) throw new IllegalStateException("Spec already registered");
        if (synced && keys.stream().anyMatch(k -> k.restart == RestartType.GAME))
            throw new IllegalArgumentException("SERVER cannot require game restart");
        Objects.requireNonNull(callback);
        ConfigRegistries.reserve(file);
        if (startup) for (var key : keys) key.restart = RestartType.GAME;
        this.synced = synced;
        changed = callback;
    }

    // One publication for the entire remote connection, including cross-file readers.
    private static volatile Map<ModConfigSpec, Map<ConfigValue<?>, Object>> remote = Map.of();

    public static void installRemote(Map<ModConfigSpec, Map<ConfigValue<?>, Object>> batch) {
        remote = Map.copyOf(batch);
    }

    public List<ConfigValue<?>> getValues() { return keys; }

    public boolean isLoaded() { return running != null || remote.containsKey(this); }

    private String wireKey(ConfigValue<?> key) {
        return key.key + ":" + key.restart + ":" + (key.initial instanceof List ? "list" : key.initial.getClass().getName());
    }

    /** Reject oversize changes before ConfigRoot writes or publishes the candidate. */
    public void limitSync(IntSupplier available) {
        storage.editorRoot().beforeCommit(data -> {
            if (keys.size() > 512) throw new IllegalArgumentException("Too many synced settings");
            try (var out = new DataOutputStream(OutputStream.nullOutputStream())) {
                out.writeInt(keys.size());
                int limit = available.getAsInt();
                for (var key : keys) {
                    JsonElement value = data;
                    for (String part : key.getPath()) value = value.getAsJsonObject().get(part);
                    if (value.isJsonObject()) value = value.getAsJsonObject().get("value");
                    if (value.isJsonArray() && value.getAsJsonArray().size() > 1024)
                        throw new IllegalArgumentException("Invalid setting " + key.key + ": list too long");
                    out.writeUTF(wireKey(key));
                    String encoded = value.toString();
                    // Reserve enough for either the current or the next world.
                    if (running != null && key.restart == RestartType.WORLD) {
                        var old = new DataOutputStream(OutputStream.nullOutputStream());
                        old.writeUTF(key.encoded());
                        var next = new DataOutputStream(OutputStream.nullOutputStream());
                        next.writeUTF(encoded);
                        if (old.size() > next.size()) encoded = key.encoded();
                    }
                    out.writeUTF(encoded);
                    if (out.size() > limit) throw new IllegalArgumentException("Invalid setting " + key.key + ": sync size limit");
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
        });
    }

    public void writeSync(DataOutput out) throws IOException {
        var view = running;
        if (!synced || view == null || keys.size() > 512) throw new IOException("Unavailable synced config");
        out.writeInt(keys.size());
        for (var key : keys) {
            out.writeUTF(wireKey(key));
            out.writeUTF(key.encodeObject(view.get(key)));
        }
    }

    public Map<ConfigValue<?>, Object> readSync(DataInput in) throws IOException {
        if (!synced || running != null || keys.size() > 512 || in.readInt() != keys.size())
            throw new IOException("Config declaration mismatch");
        var values = new HashMap<ConfigValue<?>, Object>();
        for (var key : keys) {
            if (!wireKey(key).equals(in.readUTF())) throw new IOException("Config key mismatch");
            var text = in.readUTF();
            var json = JsonParser.parseString(text);
            if (json.isJsonArray() && json.getAsJsonArray().size() > 1024) throw new IOException("List too long");
            Object value = key.codec.decode(json);
            if (!text.equals(key.encodeObject(value))) throw new IOException("Noncanonical value");
            values.put(key, value);
        }
        return Map.copyOf(values);
    }

    private void writable() {
        if (running == null) throw new IllegalStateException("Config not loaded locally or read-only");
    }

    public synchronized void load(Path file) {
        if (isLoaded()) throw new IllegalStateException("Already loaded");
        path = file;
        apply(false);
        if (changed != null) editor = org.moddedmite.fishloader.config.ConfigAccess.attach(this, file, storage.editorRoot(), synced);
    }

    public synchronized int pendingRestarts() {
        if (running == null) return 0;
        var view = requireLoaded();
        return (int) keys.stream().filter(k -> !Objects.equals(view.get(k), k.entry.get())).count();
    }

    public void edit(net.xiaoyu233.fml.config.ConfigRegistry source,
                     Map<net.xiaoyu233.fml.config.ConfigEntry<?>, JsonElement> batch) throws IOException {
        synchronized (this) {
            writable();
            if (editor != source || !edits.isEmpty()) throw new IllegalStateException("Stale or conflicting edit");
            try {
                storage.editorRoot().apply(path, batch, true);
                lastErrorKey = "";
            } catch (IOException | RuntimeException ex) {
                recordFailure(ex);
                throw ex;
            }
            publish(false);
        }
        changed.run();
    }

    public void reload() { commit(false); }
    public void save() { commit(true); }

    private void commit(boolean saving) {
        synchronized (this) {
            writable();
            apply(saving);
        }
        if (changed != null) changed.run();
    }

    private void apply(boolean saving) {
        try {
            if (!saving && changed != null) storage.editorRoot().apply(path, Map.of(), false, this::correct);
            else storage.applyAt(path, saving ? edits : Map.of(), saving);
            lastErrorKey = "";
        } catch (IOException e) {
            recordFailure(e);
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            recordFailure(e);
            throw e;
        }
        edits.clear();
        publish(false);
    }

    private void publish(boolean world) {
        var next = new HashMap<ConfigValue<?>, Object>();
        for (var key : keys) {
            boolean update = running == null || key.restart == RestartType.NONE || world && key.restart == RestartType.WORLD;
            next.put(key, update ? key.entry.get() : running.get(key));
        }
        running = Map.copyOf(next);
    }

    public synchronized void worldStarted() { if (running != null) publish(true); }

    public synchronized void unload() {
        if (editor != null) org.moddedmite.fishloader.config.ConfigAccess.detach(editor);
        editor = null;
        running = null;
        path = null;
        edits.clear();
    }

    private Map<ConfigValue<?>, Object> requireLoaded() {
        var view = remote.getOrDefault(this, running);
        if (view == null) throw new IllegalStateException("Configuration not loaded");
        return view;
    }

    public record Range<V extends Comparable<? super V>>(Class<V> getClazz, V getMin, V getMax)
            implements Predicate<Object> {
        public Range {
            if (getClazz.cast(getMin).compareTo(getClazz.cast(getMax)) > 0)
                throw new IllegalArgumentException("Reversed range");
        }
        public static Range<Integer> of(int min, int max) { return new Range<>(Integer.class, min, max); }
        public boolean test(Object value) {
            return getClazz.isInstance(value) && getMin.compareTo(getClazz.cast(value)) <= 0
                    && getMax.compareTo(getClazz.cast(value)) >= 0;
        }
        public Object correct(Object value, Object fallback) {
            if (!getClazz.isInstance(value)) return fallback;
            V candidate = getClazz.cast(value);
            return getMin.compareTo(candidate) > 0 ? getMin : getMax.compareTo(candidate) < 0 ? getMax : candidate;
        }
        @Override public String toString() { return getMin + " .. " + getMax; }
    }

    public static class ValueSpec implements Predicate<Object> {
        private final ConfigValue<?> key;
        private final Range<?> range;
        ValueSpec(ConfigValue<?> key, Range<?> range) { this.key = key; this.range = range; }
        public Object getDefault() { return key.initial; }
        public Class<?> getClazz() { return key.initial instanceof List ? List.class : key.initial.getClass(); }
        public Range<?> getRange() { return range; }
        public String getComment() { return key.comment; }
        public String getTranslationKey() { return key.translation; }
        public RestartType restartType() { return key.restart; }
        public boolean test(Object value) {
            if (!getClazz().isInstance(value)) return false;
            try { return Objects.equals(value, key.codec.decode(JsonParser.parseString(key.encodeObject(value)))); }
            catch (RuntimeException invalid) { return false; }
        }
        public Object correct(Object value) {
            if (test(value)) return value;
            var candidate = range == null ? null : range.correct(value, getDefault());
            return test(candidate) ? candidate : getDefault();
        }
    }

    public static final class ListValueSpec extends ValueSpec {
        private final Supplier<?> factory;
        private final Predicate<Object> valid;
        private final Range<Integer> size;
        ListValueSpec(ConfigValue<?> key, Supplier<?> factory, Predicate<Object> valid, Range<Integer> size) {
            super(key, null);
            this.factory = factory;
            this.valid = valid;
            this.size = size;
        }
        public Supplier<?> getNewElementSupplier() { return factory; }
        public boolean testElement(Object value) { return valid.test(value); }
        public Range<Integer> getSizeRange() { return size; }
        @Override public Object correct(Object value) {
            if (!(value instanceof List<?> list)) return getDefault();
            var filtered = list.stream().filter(this::testElement).limit(size.getMax()).toList();
            return test(filtered) ? filtered : getDefault();
        }
    }

    public static class ConfigValue<T> implements Supplier<T> {
        private final String key, comment, translation;
        private RestartType restart;
        private final ValueCodec<T> codec;
        private final T initial;
        String range;
        ValueSpec metadata;
        private Builder builder;
        public ValueSpec getSpec() { return metadata; }
        public Builder next() {
            if (builder == null) throw new IllegalStateException("Builder frozen");
            return builder;
        }
        void range(Range<?> bounds) {
            range = bounds.toString();
            metadata = new ValueSpec(this, bounds);
        }
        private Object elementExample;
        public String getRange() { return range; }
        public Object getElementExample() { return elementExample; }
        private ModConfigSpec spec;
        private net.xiaoyu233.fml.config.ConfigValue<T> entry;

        ConfigValue(Builder b, String name, T value, ValueCodec<T> codec) {
            b.check();
            key = String.join(".", b.groups) + (b.groups.isEmpty() ? "" : ".") + name;
            this.codec = codec;
            initial = codec.decode(codec.encode(value));
            comment = b.comment;
            translation = b.translation;
            restart = b.restart;
            metadata = new ValueSpec(this, null);
            builder = b;
            b.reset();
            b.keys.add(this);
        }

        private void attach(ModConfigSpec owner) {
            entry = owner.storage.define(key, initial, codec);
            if (comment != null) entry.comment(comment);
            builder = null;
            spec = owner;
        }

        public List<String> getPath() { return List.of(key.split("\\.")); }
        public String getComment() { return comment; }
        public String getTranslationKey() { return translation; }
        public RestartType restartType() { return restart; }
        public T getDefault() { return initial; }
        @SuppressWarnings("unchecked")
        public T get() { return (T) spec.requireLoaded().get(this); }
        private JsonElement correctJson(JsonElement raw) {
            if (raw != null && !raw.isJsonNull()) {
                try { return codec.encode(codec.decode(raw)); }
                catch (RuntimeException invalid) {
                    if (metadata instanceof ListValueSpec list && raw.isJsonArray()) {
                        var items = new ArrayList<>();
                        for (var element : raw.getAsJsonArray()) {
                            try {
                                Object item = elementExample == null ? Builder.infer(element) : Builder.scalar(elementExample).decode(element);
                                if (list.testElement(item)) items.add(item);
                            } catch (RuntimeException ignored) { /* discard malformed elements */ }
                        }
                        return JsonParser.parseString(encodeObject(list.correct(items)));
                    }
                    if (metadata.getRange() != null) {
                        try {
                            var value = Builder.scalar(initial).decode(raw);
                            return JsonParser.parseString(encodeObject(metadata.correct(value)));
                        } catch (RuntimeException ignored) { /* wrong type, use the default */ }
                    }
                }
            }
            return codec.encode(initial);
        }
        private String encoded() { return codec.encode(get()).toString(); }
        @SuppressWarnings("unchecked")
        private String encodeObject(Object value) { return codec.encode((T) value).toString(); }
        public T getRaw() {
            synchronized (spec) {
                if (spec.running == null) return get();
                var edit = spec.edits.get(entry);
                return edit == null ? entry.get() : codec.decode(edit);
            }
        }
        public void set(T value) {
            synchronized (spec) {
                spec.writable();
                spec.edits.put(entry, codec.encode(codec.decode(codec.encode(value))));
            }
        }
        public void save() { spec.save(); }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> implements BooleanSupplier {
        BooleanValue(Builder b, String name, boolean value) { super(b, name, value, ValueCodec.BOOLEAN); }
        public boolean getAsBoolean() { return get(); }
        public boolean isTrue() { return get(); }
        public boolean isFalse() { return !get(); }
    }
    public static final class IntValue extends ConfigValue<Integer> implements IntSupplier {
        IntValue(Builder b, String name, int value, int min, int max) {
            super(b, name, value, checked(ValueCodec.INT, v -> v >= min && v <= max));
            range(new Range<>(Integer.class, min, max));
        }
        public int getAsInt() { return get(); }
    }
    public static final class LongValue extends ConfigValue<Long> implements LongSupplier {
        LongValue(Builder b, String name, long value, long min, long max) {
            super(b, name, value, checked(ValueCodec.LONG, v -> v >= min && v <= max));
            range(new Range<>(Long.class, min, max));
        }
        public long getAsLong() { return get(); }
    }
    public static final class DoubleValue extends ConfigValue<Double> implements DoubleSupplier {
        DoubleValue(Builder b, String name, double value, double min, double max) {
            super(b, name, value, checked(ValueCodec.DOUBLE, v -> v >= min && v <= max));
            range(new Range<>(Double.class, min, max));
        }
        public double getAsDouble() { return get(); }
    }
    public static final class EnumValue<T extends Enum<T>> extends ConfigValue<T> {
        EnumValue(Builder b, String name, T value, Predicate<Object> valid) {
            super(b, name, value, checked(ValueCodec.ofEnum(value.getDeclaringClass()), valid::test));
        }
    }

    private static <T> ValueCodec<T> checked(ValueCodec<T> codec, Predicate<T> valid) {
        return new ValueCodec<>(json -> {
            T result = codec.decode(json);
            if (!valid.test(result)) throw new IllegalArgumentException("Invalid configuration value");
            return result;
        }, codec::encode);
    }

    public static final class Builder {
        private final List<ConfigValue<?>> keys = new ArrayList<>();
        private final Deque<String> groups = new ArrayDeque<>();
        private final Map<List<String>, String> comments = new HashMap<>(), translations = new HashMap<>();
        private int version = 1;
        private String comment, translation;
        private RestartType restart = RestartType.NONE;
        private boolean built;
        private void check() { if (built) throw new IllegalStateException("Builder frozen"); }
        private void reset() { comment = translation = null; restart = RestartType.NONE; }

        public Builder schemaVersion(int value) { check(); version = value; return this; }
        private static String join(List<String> path) {
            if (path.isEmpty() || path.stream().anyMatch(s -> s.isBlank() || s.contains(".")))
                throw new IllegalArgumentException("Invalid config path " + path);
            return String.join(".", path);
        }
        public Builder push(String name) { return push(List.of(name.split("\\.", -1))); }
        public Builder push(List<String> path) {
            check();
            join(path);
            groups.addAll(path);
            var full = List.copyOf(groups);
            if (comment != null) comments.put(full, comment);
            if (translation != null) translations.put(full, translation);
            reset();
            return this;
        }
        public Builder pop() { return pop(1); }
        public Builder pop(int count) {
            check();
            if (count < 0 || count > groups.size()) throw new IllegalArgumentException("Invalid pop count " + count);
            while (count-- > 0) groups.removeLast();
            return this;
        }
        public Builder comment(String... lines) { check(); comment = String.join("\n", lines); return this; }
        public Builder translation(String key) { check(); translation = key; return this; }
        public Builder worldRestart() { check(); restart = restart.with(RestartType.WORLD); return this; }
        public Builder gameRestart() { check(); restart = RestartType.GAME; return this; }
        public BooleanValue define(String name, boolean value) { return new BooleanValue(this, name, value); }
        public <T extends Enum<T>> EnumValue<T> defineEnum(String name, T value) { return new EnumValue<>(this, name, value, ignored -> true); }
        public IntValue defineInRange(String name, int value, int min, int max) {
            return new IntValue(this, name, value, min, max);
        }
        public LongValue defineInRange(String name, long value, long min, long max) {
            return new LongValue(this, name, value, min, max);
        }
        public DoubleValue defineInRange(String name, double value, double min, double max) {
            return new DoubleValue(this, name, value, min, max);
        }
        @SuppressWarnings("unchecked")
        private static <T> ValueCodec<T> scalar(T example) {
            ValueCodec<?> codec = switch (example) {
                case String s -> ValueCodec.STRING;
                case Boolean b -> ValueCodec.BOOLEAN;
                case Integer i -> ValueCodec.INT;
                case Long l -> ValueCodec.LONG;
                case Double d -> ValueCodec.DOUBLE;
                case Float f -> ValueCodec.FLOAT;
                case Enum<?> e -> ValueCodec.ofEnum(e.getDeclaringClass());
                default -> throw new IllegalArgumentException("Unsupported scalar");
            };
            return (ValueCodec<T>) codec;
        }
        public <T> ConfigValue<T> define(String name, T value) {
            return new ConfigValue<>(this, name, value, scalar(value));
        }
        public <T> ConfigValue<T> define(String name, T value, Predicate<Object> valid) {
            return new ConfigValue<>(this, name, value, checked(scalar(value), valid::test));
        }
        public <T> ConfigValue<List<? extends T>> defineList(String name, List<? extends T> values, Predicate<Object> valid) {
            if (values.isEmpty()) throw new IllegalArgumentException("Empty list");
            return list(name, values, () -> values.getFirst(), valid, Range.of(1, Integer.MAX_VALUE));
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, List<? extends T> values, Predicate<Object> valid) {
            return list(name, values, values.isEmpty() ? null : () -> values.getFirst(), valid, Range.of(0, Integer.MAX_VALUE));
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, List<? extends T> values, Supplier<T> example, Predicate<Object> valid) {
            return list(name, values, example, valid, Range.of(0, Integer.MAX_VALUE));
        }
        private <T> ConfigValue<List<? extends T>> list(String name, List<? extends T> values, Supplier<T> factory, Predicate<Object> valid, Range<Integer> size) {
            if (size.getMin() < 0) throw new IllegalArgumentException("Negative list size");
            T example = factory == null ? (values.isEmpty() ? null : values.getFirst()) : factory.get();
            ValueCodec<T> element = example == null ? null : scalar(example);
            ValueCodec<List<? extends T>> codec = new ValueCodec<>(json -> {
                var result = new ArrayList<T>();
                for (var item : json.getAsJsonArray()) {
                    T value = element == null ? infer(item) : element.decode(item);
                    if (!valid.test(value)) throw new IllegalArgumentException("Invalid list element");
                    result.add(value);
                }
                if (!size.test(result.size())) throw new IllegalArgumentException("Expected list size " + size);
                return List.copyOf(result);
            }, items -> {
                var array = new JsonArray();
                for (T item : items) array.add(scalar(item).encode(item));
                return array;
            });
            var list = new ConfigValue<List<? extends T>>(this, name, values, codec);
            list.elementExample = example;
            list.metadata = new ListValueSpec(list, factory, item -> {
                if (item == null || example != null && !example.getClass().isInstance(item)) return false;
                try { scalar(item); return valid.test(item); }
                catch (RuntimeException invalid) { return false; }
            }, size);
            return list;
        }
        @SuppressWarnings("unchecked")
        private static <T> T infer(JsonElement item) {
            var p = item.getAsJsonPrimitive();
            if (p.isBoolean()) return (T) ValueCodec.BOOLEAN.decode(p);
            if (p.isString()) return (T) ValueCodec.STRING.decode(p);
            try { return (T) ValueCodec.INT.decode(p); }
            catch (ArithmeticException ex) { return (T) ValueCodec.DOUBLE.decode(p); }
        }
        public <T> ConfigValue<T> defineInList(String name, T value, Collection<? extends T> allowed) {
            var choices = List.copyOf(allowed);
            var result = define(name, value, choices::contains);
            result.range = choices.toString();
            return result;
        }
        public <T> ConfigValue<List<? extends T>> defineList(String name, List<? extends T> values, Supplier<T> example, Predicate<Object> valid) {
            return list(name, values, example, valid, Range.of(1, Integer.MAX_VALUE));
        }
        public BooleanValue define(String name, Supplier<Boolean> value) {
            return define(name, value.get().booleanValue());
        }
        public BooleanValue define(List<String> name, boolean value) {
            return define(join(name), value);
        }
        public BooleanValue define(List<String> name, Supplier<Boolean> value) {
            return define(join(name), value.get().booleanValue());
        }
        public <T> ConfigValue<T> define(List<String> name, T value) {
            return define(join(name), value);
        }
        public <T> ConfigValue<T> define(String name, Supplier<T> value, Predicate<Object> valid) {
            return define(name, value.get(), valid);
        }
        public <T> ConfigValue<T> define(List<String> name, T value, Predicate<Object> valid) {
            return define(join(name), value, valid);
        }
        public <T> ConfigValue<T> define(List<String> name, Supplier<T> value, Predicate<Object> valid) {
            return define(join(name), value.get(), valid);
        }
        public <T> ConfigValue<T> defineInList(String name, Supplier<T> value, Collection<? extends T> allowed) {
            return defineInList(name, value.get(), allowed);
        }
        public <T> ConfigValue<T> defineInList(List<String> name, T value, Collection<? extends T> allowed) {
            return defineInList(join(name), value, allowed);
        }
        public <T> ConfigValue<T> defineInList(List<String> name, Supplier<T> value, Collection<? extends T> allowed) {
            return defineInList(join(name), value.get(), allowed);
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(List<String> name, T value) {
            return defineEnum(join(name), value);
        }
        public IntValue defineInRange(String name, Supplier<Integer> value, int min, int max) {
            return defineInRange(name, value.get(), min, max);
        }
        public IntValue defineInRange(List<String> name, int value, int min, int max) {
            return defineInRange(join(name), value, min, max);
        }
        public IntValue defineInRange(List<String> name, Supplier<Integer> value, int min, int max) {
            return defineInRange(join(name), value.get(), min, max);
        }
        public LongValue defineInRange(String name, Supplier<Long> value, long min, long max) {
            return defineInRange(name, value.get(), min, max);
        }
        public LongValue defineInRange(List<String> name, long value, long min, long max) {
            return defineInRange(join(name), value, min, max);
        }
        public LongValue defineInRange(List<String> name, Supplier<Long> value, long min, long max) {
            return defineInRange(join(name), value.get(), min, max);
        }
        public DoubleValue defineInRange(String name, Supplier<Double> value, double min, double max) {
            return defineInRange(name, value.get(), min, max);
        }
        public DoubleValue defineInRange(List<String> name, double value, double min, double max) {
            return defineInRange(join(name), value, min, max);
        }
        public DoubleValue defineInRange(List<String> name, Supplier<Double> value, double min, double max) {
            return defineInRange(join(name), value.get(), min, max);
        }
        public <T> ConfigValue<List<? extends T>> defineList(String name, Supplier<List<? extends T>> value, Predicate<Object> valid) {
            return defineList(name, value.get(), valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> name, List<? extends T> value, Predicate<Object> valid) {
            return defineList(join(name), value, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> name, Supplier<List<? extends T>> value, Predicate<Object> valid) {
            return defineList(join(name), value.get(), valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(String name, Supplier<List<? extends T>> value, Supplier<T> example, Predicate<Object> valid) {
            return defineList(name, value.get(), example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> name, List<? extends T> value, Supplier<T> example, Predicate<Object> valid) {
            return defineList(join(name), value, example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> name, Supplier<List<? extends T>> value, Supplier<T> example, Predicate<Object> valid) {
            return defineList(join(name), value.get(), example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, Supplier<List<? extends T>> value, Predicate<Object> valid) {
            return defineListAllowEmpty(name, value.get(), valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> name, List<? extends T> value, Predicate<Object> valid) {
            return defineListAllowEmpty(join(name), value, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> name, Supplier<List<? extends T>> value, Predicate<Object> valid) {
            return defineListAllowEmpty(join(name), value.get(), valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, Supplier<List<? extends T>> value, Supplier<T> example, Predicate<Object> valid) {
            return defineListAllowEmpty(name, value.get(), example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> name, List<? extends T> value, Supplier<T> example, Predicate<Object> valid) {
            return defineListAllowEmpty(join(name), value, example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> name, Supplier<List<? extends T>> value, Supplier<T> example, Predicate<Object> valid) {
            return defineListAllowEmpty(join(name), value.get(), example, valid);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> path, Supplier<List<? extends T>> defaults,
                Supplier<T> factory, Predicate<Object> valid, Range<Integer> size) {
            return list(join(path), defaults.get(), factory, valid, size == null ? Range.of(1, Integer.MAX_VALUE) : size);
        }
        public <T> ConfigValue<T> define(List<String> path, Supplier<T> defaults, Predicate<Object> valid, Class<?> type) {
            return define(join(path), defaults.get(), v -> type.isInstance(v) && valid.test(v));
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(String name, T value, Predicate<Object> valid) {
            return new EnumValue<>(this, name, value, valid);
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(String name, T value, Collection<T> allowed) {
            var choices = List.copyOf(allowed);
            var result = defineEnum(name, value, choices::contains);
            result.range = choices.toString();
            return result;
        }
        @SafeVarargs public final <T extends Enum<T>> EnumValue<T> defineEnum(String name, T value, T... allowed) {
            return defineEnum(name, value, List.of(allowed));
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(String name, Supplier<T> value, Predicate<Object> valid, Class<T> type) {
            return defineEnum(name, type.cast(value.get()), valid);
        }
        public <T extends Comparable<? super T>> ConfigValue<T> defineInRange(String name, T value, T min, T max, Class<T> type) {
            var bounds = new Range<>(type, min, max);
            var result = define(name, value, bounds);
            result.range(bounds);
            return result;
        }
        public <T extends Comparable<? super T>> ConfigValue<T> defineInRange(String name, Supplier<T> value, T min, T max, Class<T> type) {
            return defineInRange(name, value.get(), min, max, type);
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(List<String> name, T value, Predicate<Object> valid) {
            return new EnumValue<>(this, join(name), value, valid);
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(List<String> name, T value, Collection<T> allowed) {
            var choices = List.copyOf(allowed);
            var result = defineEnum(join(name), value, choices::contains);
            result.range = choices.toString();
            return result;
        }
        @SafeVarargs public final <T extends Enum<T>> EnumValue<T> defineEnum(List<String> name, T value, T... allowed) {
            return defineEnum(join(name), value, List.of(allowed));
        }
        public <T extends Enum<T>> EnumValue<T> defineEnum(List<String> name, Supplier<T> value, Predicate<Object> valid, Class<T> type) {
            return defineEnum(join(name), type.cast(value.get()), valid);
        }
        public <T extends Comparable<? super T>> ConfigValue<T> defineInRange(List<String> name, T value, T min, T max, Class<T> type) {
            return defineInRange(join(name), value, min, max, type);
        }
        public <T extends Comparable<? super T>> ConfigValue<T> defineInRange(List<String> name, Supplier<T> value, T min, T max, Class<T> type) {
            return defineInRange(join(name), value.get(), min, max, type);
        }
        public <T> org.apache.commons.lang3.tuple.Pair<T, ModConfigSpec> configure(Function<Builder,T> factory) {
            return org.apache.commons.lang3.tuple.Pair.of(factory.apply(this), build());
        }
        public ModConfigSpec build() {
            check();
            built = true;
            return new ModConfigSpec(this);
        }
    }
}
