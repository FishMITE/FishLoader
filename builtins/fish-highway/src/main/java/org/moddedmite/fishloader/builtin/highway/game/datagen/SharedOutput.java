package org.moddedmite.fishloader.builtin.highway.game.datagen;

import net.minecraft.data.CachedOutput;
import net.minecraft.data.PackOutput;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Buffer all providers before changing disk. Each manifest line records owner, SHA-256 and relative path. */
final class SharedOutput {
    private final Path root, manifest;
    private final Map<Path,byte[]> writes = new TreeMap<>();
    private final Map<Path,Set<String>> owners = new HashMap<>();

    SharedOutput(PackOutput output) {
        root = output.getOutputFolder().toAbsolutePath().normalize();
        manifest = root.resolveSibling("."+root.getFileName()+".datagen-cache");
    }

    private Path checked(Path path) {
        path = path.toAbsolutePath().normalize();
        if (!path.startsWith(root) || path.equals(root) || path.toString().matches("(?s).*[\\r\\n\\t].*"))
            throw new IllegalArgumentException("Unsafe output " + path);
        for (Path p = path; p != null && p.startsWith(root); p = p.getParent())
            if (Files.isSymbolicLink(p)) throw new IllegalArgumentException("Symbolic link " + p);
        return path;
    }

    CachedOutput forProvider(String owner) {
        if (owner.isBlank() || owner.matches("(?s).*[\\r\\n\\t].*")) throw new IllegalArgumentException(owner);
        return (path, bytes, hash) -> {
            synchronized (this) {
                Path key = checked(path);
                var old = owners.putIfAbsent(key, new TreeSet<>(Set.of(owner)));
                if (old != null) throw new IllegalStateException("Duplicate output " + key + " by " + old + " and " + owner);
                writes.put(key,bytes.clone());
            }
        };
    }

    private static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    synchronized Set<Path> generated() { return Set.copyOf(writes.keySet()); }

    private record Entry(String owner, String digest, Path path) {}

    private List<Entry> entries() throws IOException {
        if (Files.isSymbolicLink(manifest)) throw new IOException("Unsafe manifest " + manifest);
        if (!Files.exists(manifest)) return List.of();
        var result = new ArrayList<Entry>();
        var seen = new HashSet<String>();
        var digests = new HashMap<Path,String>();
        for (String line : Files.readAllLines(manifest)) {
            String[] fields = line.split("\t", 3);
            if (fields.length != 3 || fields[0].isBlank() || !fields[1].matches("[0-9a-f]{64}") || !seen.add(line))
                throw new IOException("Bad manifest entry " + line);
            Path path = checked(root.resolve(fields[2]));
            String old = digests.putIfAbsent(path, fields[1]);
            if (!root.relativize(path).toString().equals(fields[2]) || old != null && !old.equals(fields[1]))
                throw new IOException("Inconsistent manifest entry " + line);
            result.add(new Entry(fields[0], fields[1], path));
        }
        return result;
    }

    private void include(SharedOutput source, String side, String mod) throws IOException {
        if (root.startsWith(source.root) || source.root.startsWith(root))
            throw new IOException("Overlapping generation and publication directories: " + source.root + " and " + root);
        if (!Files.isRegularFile(source.manifest)) throw new IOException("Missing generated manifest " + source.manifest);
        for (Entry entry : source.entries()) {
            String[] parts = entry.owner.split("/", 3);
            if (parts.length != 3 || !parts[1].equals(side) || mod != null && !mod.equals(parts[0]))
                throw new IOException("Unexpected provider in " + source.root + ": " + entry.owner);
            Path path = checked(root.resolve(source.root.relativize(entry.path)));
            byte[] bytes = Files.readAllBytes(entry.path);
            if (!hash(bytes).equals(entry.digest)) throw new IOException("Changed generated file " + entry.path);
            byte[] previous = writes.putIfAbsent(path, bytes);
            var sources = owners.computeIfAbsent(path, ignored -> new TreeSet<>());
            if (previous != null && !Arrays.equals(previous, bytes))
                throw new IOException("Conflicting output " + path + " by " + sources + " and " + entry.owner);
            sources.add(entry.owner);
        }
    }

    // Each worker finishes first. A failed side or a conflict must leave the published tree untouched.
    public static void main(String[] args) throws IOException {
        var options = new ArrayDeque<>(List.of(args));
        var inputs = new LinkedHashMap<String,Path>();
        Path output = null;
        String mod = null;
        boolean validate = false;
        while (!options.isEmpty()) {
            String option = options.remove();
            switch (option) {
                case "--server", "--client" -> inputs.put(option.substring(2), Path.of(options.remove()));
                case "--output" -> output = Path.of(options.remove());
                case "--mod" -> mod = options.remove();
                case "--validate" -> validate = true;
                default -> throw new IllegalArgumentException("Unknown option " + option);
            }
        }
        if (inputs.isEmpty()) throw new IllegalArgumentException("Missing generation inputs");
        var batch = new SharedOutput(new PackOutput(Objects.requireNonNull(output, "--output")));
        for (var input : inputs.entrySet())
            batch.include(new SharedOutput(new PackOutput(input.getValue())), input.getKey(), mod);
        String target = mod;
        batch.publish(owner -> {
            String[] parts = owner.split("/", 3);
            return parts.length == 3 && inputs.containsKey(parts[1]) && (target == null || target.equals(parts[0]));
        }, validate);
    }

    synchronized void finish(Set<String> active, Set<String> complete, boolean check) throws IOException {
        publish(owner -> active.contains(owner) || complete.stream().anyMatch(owner::startsWith), check);
    }

    private void publish(java.util.function.Predicate<String> selected, boolean check) throws IOException {
        var lines = new TreeSet<String>();
        var changes = new LinkedHashMap<Path,byte[]>();
        var previous = new HashMap<Path,String>();
        var retained = new HashSet<Path>();
        for (var entry : entries()) {
            previous.put(entry.path, entry.digest);
            if (selected.test(entry.owner)) continue;
            retained.add(entry.path);
            if (writes.containsKey(entry.path) && !hash(writes.get(entry.path)).equals(entry.digest))
                throw new IOException("Conflicting output " + entry.path + " by " + entry.owner + " and " + owners.get(entry.path));
            lines.add(entry.owner + "\t" + entry.digest + "\t" + root.relativize(entry.path));
        }
        for (var path : previous.keySet()) {
            if (!retained.contains(path) && !writes.containsKey(path) && Files.exists(path)) {
                if (!hash(Files.readAllBytes(path)).equals(previous.get(path))) throw new IOException("Modified stale file " + path);
                changes.put(path, null);
            }
        }
        for (var entry : writes.entrySet()) {
            Path path = checked(entry.getKey());
            byte[] data = entry.getValue();
            if (Files.exists(path)) {
                byte[] disk = Files.readAllBytes(path);
                if (Arrays.equals(data, disk)) {
                    // An identical hand-written file must never become eligible for cleanup.
                    if (!previous.containsKey(path)) continue;
                } else {
                    if (!hash(disk).equals(previous.get(path))) throw new IOException("Unmanaged or edited output " + path);
                    changes.put(path, data);
                }
            } else {
                changes.put(path, data);
            }
            String suffix = "\t" + hash(data) + "\t" + root.relativize(path);
            for (var owner : owners.get(path)) lines.add(owner + suffix);
        }
        if (check) {
            if (!changes.isEmpty()) throw new IOException("Outdated generated resources " + changes.keySet());
            return;
        }
        byte[] index = String.join("\n",lines).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (!Files.exists(manifest) || !Arrays.equals(index,Files.readAllBytes(manifest))) changes.put(manifest,index);
        var undo = new ArrayDeque<Rollback>();
        try {
            for (var entry : changes.entrySet()) {
                Path path = entry.getKey();
                byte[] before = Files.exists(path) ? Files.readAllBytes(path) : null;
                if (entry.getValue() != null) createParents(path.getParent(), undo);
                replace(path, entry.getValue());
                undo.push(() -> replace(path, before));
            }
        } catch (IOException | RuntimeException failure) {
            for (var action : undo) {
                try { action.run(); }
                catch (IOException | RuntimeException rollback) { failure.addSuppressed(rollback); }
            }
            throw failure;
        }
    }

    @FunctionalInterface
    private interface Rollback {
        void run() throws IOException;
    }

    // Record only directories we created. Undo children before restoring a stale file at the same path.
    private static void createParents(Path directory, Deque<Rollback> undo) throws IOException {
        if (directory == null || Files.exists(directory)) return;
        createParents(directory.getParent(), undo);
        Files.createDirectory(directory);
        undo.push(() -> Files.delete(directory));
    }

    private static void replace(Path path, byte[] bytes) throws IOException {
        if (bytes == null) { Files.deleteIfExists(path); return; }
        Path tmp = Files.createTempFile(path.getParent(),".datagen-", ".tmp");
        try {
            Files.write(tmp,bytes);
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }
}
