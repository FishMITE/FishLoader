package net.neoforged.fml.config;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class ModConfig {
    public enum Type { CLIENT, LOCAL, SYNCED }
    private static final List<ModConfig> configs = new ArrayList<>();
    private static boolean frozen;
    private static Object server;
    private static List<ModConfig> synced = List.of();
    private static volatile boolean dirty;
    private static Snapshot snapshot;
    private static long epoch;
    private static Object connection;
    private static long remoteVersion;
    private static Map<ModConfigSpec, Map<ModConfigSpec.ConfigValue<?>, Object>> remote = Map.of();

    public record Snapshot(long epoch, long version, byte[] bytes) {}

    public static boolean needsSync() { return !synced.isEmpty(); }

    private static int available(ModConfig editing) {
        try (var counter = new DataOutputStream(OutputStream.nullOutputStream())) {
            counter.writeInt(synced.size());
            for (var file : synced) {
                counter.writeUTF(file.getModId());
                counter.writeUTF(file.getFileName());
                if (file != editing && file.spec.isLoaded()) file.spec.writeSync(counter);
            }
            return 28000 - counter.size();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static Snapshot current() {
        if (!dirty && snapshot != null) return snapshot;
        dirty = false;
        var buffer = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(buffer)) {
            out.writeInt(synced.size());
            for (var c : synced) {
                out.writeUTF(c.getModId());
                out.writeUTF(c.getFileName());
                c.spec.writeSync(out);
                if (buffer.size() > 28000) throw new IOException("Synced configuration exceeds 28000 bytes");
            }
        } catch (IOException e) {
            dirty = true;
            throw new UncheckedIOException(e);
        }
        var bytes = buffer.toByteArray();
        if (snapshot == null || !Arrays.equals(snapshot.bytes, bytes))
            snapshot = new Snapshot(epoch, snapshot == null ? 1 : snapshot.version + 1, bytes);
        return snapshot;
    }

    public static synchronized void receive(Object owner, Snapshot update, boolean login) {
        if (server != null || !needsSync() || update.version <= 0 ||
                (connection == null ? !login : connection != owner || epoch != update.epoch))
            throw new IllegalStateException("Unexpected configuration session");
        if (update.version <= remoteVersion) return;
        var next = new HashMap<ModConfigSpec, Map<ModConfigSpec.ConfigValue<?>, Object>>();
        try (var in = new DataInputStream(new ByteArrayInputStream(update.bytes))) {
            if (in.readInt() != synced.size()) throw new IOException("Config count mismatch");
            for (var c : synced) {
                if (!c.getModId().equals(in.readUTF()) || !c.getFileName().equals(in.readUTF()))
                    throw new IOException("Config identity mismatch");
                next.put(c.spec, c.spec.readSync(in));
            }
            if (in.read() != -1) throw new IOException("Trailing config data");
        } catch (IOException e) { throw new UncheckedIOException(e); }
        var previous = remote;
        connection = owner;
        epoch = update.epoch;
        remoteVersion = update.version;
        remote = Map.copyOf(next);
        ModConfigSpec.installRemote(remote);
        for (var c : synced) {
            if (previous.isEmpty()) c.post(new ModConfigEvent.Loading(c));
            else if (!previous.get(c.spec).equals(next.get(c.spec))) c.post(new ModConfigEvent.Reloading(c));
        }
    }

    public static synchronized void disconnect(Object owner) {
        if (connection != owner) return;
        connection = null;
        try {
            for (var c : synced.reversed()) c.post(new ModConfigEvent.Unloading(c));
        } finally {
            remoteVersion = 0;
            remote = Map.of();
            ModConfigSpec.installRemote(remote);
        }
    }

    /** Includes declared but inactive SYNCED files. Listing never loads or creates files. */
    public static synchronized List<ModConfig> forMod(String id) {
        return configs.stream().filter(file -> file.getModId().equals(id)).toList();
    }

    public static List<String> describe(String target) {
        var lines = new ArrayList<String>();
        for (var c : configs) {
            if (!target.isEmpty() && !target.equals(c.getModId()) && !target.equals(c.getFileName())) continue;
            String source = c.path == null ? (c.spec.isLoaded() ? "remote" : "inactive")
                    : c.path.equals(c.base()) ? "config" : "syncedconfig";
            lines.add(c.getModId() + " " + c.type + " " + c.name + " " + source
                    + (c.spec.lastErrorKey().isEmpty() ? "" : " failedKey=" + c.spec.lastErrorKey())
                    + " pending=" + (c.path == null ? 0 : c.spec.pendingRestarts())
                    + (c.type == Type.SYNCED ? " version=" + (snapshot == null ? remoteVersion : snapshot.version) : ""));
        }
        return lines;
    }
    private final Type type;
    private final ModContainer owner;
    private final ModConfigSpec spec;
    private final Path name;
    private Path path;

    private ModConfig(ModContainer owner, Type type, ModConfigSpec spec, Path name) {
        this.owner = Objects.requireNonNull(owner);
        this.type = Objects.requireNonNull(type);
        this.spec = spec;
        this.name = name;
    }

    public String getModId() { return owner.getModId(); }
    public Type getType() { return type; }
    public ModConfigSpec getSpec() { return spec; }
    public String getFileName() { return name.toString().replace(java.io.File.separatorChar, '/'); }
    public Path getFullPath() { return path; }
    private Path base() { return Path.of("config").resolve(name); }

    public static synchronized void register(ModContainer owner, Type type, ModConfigSpec spec, String file) {
        if (frozen) throw new IllegalStateException("Config registration closed");
        Path name = Path.of(file).normalize();
        if (name.isAbsolute() || name.startsWith("..") || name.toString().isBlank())
            throw new IllegalArgumentException("Invalid config file " + file);
        var config = new ModConfig(owner, type, spec, name);
        spec.bind(config.base(), type == Type.SYNCED, () -> {
            if (type == Type.SYNCED) dirty = true;
            config.post(new ModConfigEvent.Reloading(config));
        });
        configs.add(config);
    }

    private void post(ModConfigEvent event) {
        try { owner.getEventBus().post(event); }
        catch (RuntimeException ex) {
            System.getLogger("fish-config").log(System.Logger.Level.ERROR, "Config listener failed for " + name, ex);
        }
    }

    private void load(Path file) {
        spec.load(file);
        path = file;
        post(new ModConfigEvent.Loading(this));
    }

    public static synchronized void freeze() {
        frozen = true;
        synced = configs.stream().filter(c -> c.type == Type.SYNCED)
                .sorted(Comparator.comparing(ModConfig::getModId).thenComparing(ModConfig::getFileName)).toList();
        for (var file : synced) file.spec.limitSync(() -> available(file));
        if (synced.size() > 128) throw new IllegalStateException("Too many synced configs");
    }

    public static void loadLocal(boolean client) {
        for (var c : configs)
            if (c.type == Type.LOCAL || client && c.type == Type.CLIENT) c.load(c.base());
    }

    public static void open(Object instance, Path save) {
        if (server == instance) return;
        if (server != null) throw new IllegalStateException("Another server active");
        server = instance;
        epoch = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        try {
            for (var c : configs) {
                if (c.type == Type.SYNCED) {
                    var override = save.resolve("syncedconfig").resolve(c.name);
                    c.load(Files.notExists(override) ? c.base() : override);
                } else c.spec.worldStarted();
            }
            if (needsSync()) current();
        } catch (RuntimeException | Error ex) {
            close(instance);
            throw ex;
        }
    }

    public static void close(Object instance) {
        if (server != instance) return;
        server = null;
        snapshot = null;
        for (var c : configs.reversed()) {
            if (c.type != Type.SYNCED || !c.spec.isLoaded()) continue;
            try { c.post(new ModConfigEvent.Unloading(c)); }
            finally { c.spec.unload(); c.path = null; }
        }
    }
}
