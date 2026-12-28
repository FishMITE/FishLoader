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
    public enum RestartType { NONE, WORLD, GAME }
    private final List<ConfigValue<?>> keys;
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
        keys = List.copyOf(builder.keys);
        keys.forEach(k -> k.attach(this));
    }

    public synchronized void bind(Path file, boolean synced, Runnable callback) {
        if (changed != null) throw new IllegalStateException("Spec already registered");
        if (synced && keys.stream().anyMatch(k -> k.restart == RestartType.GAME))
            throw new IllegalArgumentException("SYNCED cannot require game restart");
        Objects.requireNonNull(callback);
        ConfigRegistries.reserve(file);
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
            storage.applyAt(path, saving ? edits : Map.of(), saving);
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

    public static class ConfigValue<T> implements Supplier<T> {
        private final String key, comment, translation;
        private final RestartType restart;
        private final ValueCodec<T> codec;
        private final T initial;
        String range;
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
            b.reset();
            b.keys.add(this);
        }

        private void attach(ModConfigSpec owner) {
            entry = owner.storage.define(key, initial, codec);
            if (comment != null) entry.comment(comment);
            spec = owner;
        }

        public List<String> getPath() { return List.of(key.split("\\.")); }
        public String getTranslationKey() { return translation; }
        public RestartType restartType() { return restart; }
        public T getDefault() { return initial; }
        @SuppressWarnings("unchecked")
        public T get() { return (T) spec.requireLoaded().get(this); }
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
    }
    public static final class IntValue extends ConfigValue<Integer> implements IntSupplier {
        IntValue(Builder b, String name, int value, int min, int max) {
            super(b, name, value, checked(ValueCodec.INT, v -> v >= min && v <= max));
            range = min + " .. " + max;
        }
        public int getAsInt() { return get(); }
    }
    public static final class LongValue extends ConfigValue<Long> implements LongSupplier {
        LongValue(Builder b, String name, long value, long min, long max) {
            super(b, name, value, checked(ValueCodec.LONG, v -> v >= min && v <= max));
            range = min + " .. " + max;
        }
        public long getAsLong() { return get(); }
    }
    public static final class DoubleValue extends ConfigValue<Double> implements DoubleSupplier {
        DoubleValue(Builder b, String name, double value, double min, double max) {
            super(b, name, value, checked(ValueCodec.DOUBLE, v -> v >= min && v <= max));
            range = min + " .. " + max;
        }
        public double getAsDouble() { return get(); }
    }
    public static final class EnumValue<T extends Enum<T>> extends ConfigValue<T> {
        EnumValue(Builder b, String name, T value) { super(b, name, value, ValueCodec.ofEnum(value.getDeclaringClass())); }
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
        private int version = 1;
        private String comment, translation;
        private RestartType restart = RestartType.NONE;
        private boolean built;
        private void check() { if (built) throw new IllegalStateException("Builder frozen"); }
        private void reset() { comment = translation = null; restart = RestartType.NONE; }

        public Builder schemaVersion(int value) { check(); version = value; return this; }
        public Builder push(String name) { check(); groups.addLast(name); reset(); return this; }
        public Builder pop() { check(); groups.removeLast(); return this; }
        public Builder comment(String... lines) { check(); comment = String.join("\n", lines); return this; }
        public Builder translation(String key) { check(); translation = key; return this; }
        public Builder worldRestart() { check(); restart = RestartType.WORLD; return this; }
        public Builder gameRestart() { check(); restart = RestartType.GAME; return this; }
        public BooleanValue define(String name, boolean value) { return new BooleanValue(this, name, value); }
        public <T extends Enum<T>> EnumValue<T> defineEnum(String name, T value) { return new EnumValue<>(this, name, value); }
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
            return list(name, values, values.getFirst(), valid, false);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, List<? extends T> values, Predicate<Object> valid) {
            return list(name, values, values.isEmpty() ? null : values.getFirst(), valid, true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, List<? extends T> values, Supplier<T> example, Predicate<Object> valid) {
            return list(name, values, example.get(), valid, true);
        }
        private <T> ConfigValue<List<? extends T>> list(String name, List<? extends T> values, T example, Predicate<Object> valid, boolean empty) {
            ValueCodec<T> element = example == null ? null : scalar(example);
            ValueCodec<List<? extends T>> codec = new ValueCodec<>(json -> {
                var result = new ArrayList<T>();
                for (var item : json.getAsJsonArray()) {
                    T value = element == null ? infer(item) : element.decode(item);
                    if (!valid.test(value)) throw new IllegalArgumentException("Invalid list element");
                    result.add(value);
                }
                if (!empty && result.isEmpty()) throw new IllegalArgumentException("Empty list");
                return List.copyOf(result);
            }, items -> {
                var array = new JsonArray();
                for (T item : items) array.add(scalar(item).encode(item));
                return array;
            });
            var list = new ConfigValue<List<? extends T>>(this, name, values, codec);
            list.elementExample = example;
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
