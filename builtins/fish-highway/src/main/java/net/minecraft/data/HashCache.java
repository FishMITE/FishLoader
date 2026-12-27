package net.minecraft.data;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Buffer all providers before changing disk. Each manifest line records owner, SHA-256 and relative path. */
public final class HashCache {
    private final Path root, manifest;
    private final Map<Path,byte[]> writes = new TreeMap<>();
    private final Map<Path,String> owners = new HashMap<>();

    public HashCache(PackOutput output) {
        root = output.root();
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

    public CachedOutput forProvider(String owner) {
        if (owner.isBlank() || owner.matches("(?s).*[\\r\\n\\t].*")) throw new IllegalArgumentException(owner);
        return (path,bytes) -> {
            synchronized (this) {
                Path key = checked(path);
                String old = owners.putIfAbsent(key,owner);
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

    public synchronized void finish(Set<String> active, boolean check) throws IOException {
        finish(active, Set.of(), check);
    }

    synchronized void finish(Set<String> active, Set<String> complete, boolean check) throws IOException {
        if (Files.isSymbolicLink(manifest)) throw new IOException("Unsafe manifest");
        var lines = new TreeSet<String>();
        var changes = new LinkedHashMap<Path,byte[]>();
        var previous = new HashMap<Path,String>();
        if (Files.exists(manifest)) for (String line : Files.readAllLines(manifest)) {
            String[] fields = line.split("\\t",3);
            if (fields.length != 3) throw new IOException("Bad manifest " + manifest);
            Path path = checked(root.resolve(fields[2]));
            if (!fields[1].matches("[0-9a-f]{64}") || !root.relativize(path).toString().equals(fields[2])
                    || previous.put(path,fields[1]) != null) throw new IOException("Bad manifest entry " + line);
            if (!active.contains(fields[0]) && complete.stream().noneMatch(fields[0]::startsWith)) {
                if (writes.containsKey(path)) throw new IOException("Owned by " + fields[0] + ": " + path);
                lines.add(line);
            } else if (!writes.containsKey(path) && Files.exists(path)) {
                if (!hash(Files.readAllBytes(path)).equals(fields[1])) throw new IOException("Modified stale file " + path);
                changes.put(path,null);
            }
        }
        for (var entry : writes.entrySet()) {
            Path path = checked(entry.getKey());
            byte[] data = entry.getValue();
            lines.add(owners.get(path)+"\t"+hash(data)+"\t"+root.relativize(path));
            if (Files.exists(path)) {
                byte[] disk = Files.readAllBytes(path);
                if (Arrays.equals(data,disk)) {
                    // A matching hand-written file is valid, but must never become eligible for cleanup.
                    if (!previous.containsKey(path)) lines.remove(owners.get(path)+"\t"+hash(data)+"\t"+root.relativize(path));
                    continue;
                }
                if (!hash(disk).equals(previous.get(path))) throw new IOException("Unmanaged or edited output " + path);
            }
            changes.put(path,data);
        }
        if (check) {
            if (!changes.isEmpty()) throw new IOException("Outdated generated resources " + changes.keySet());
            return;
        }
        byte[] index = String.join("\n",lines).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (!Files.exists(manifest) || !Arrays.equals(index,Files.readAllBytes(manifest))) changes.put(manifest,index);
        var undo = new LinkedHashMap<Path,byte[]>();
        try {
            for (var entry : changes.entrySet()) {
                Path path = entry.getKey();
                undo.put(path,Files.exists(path) ? Files.readAllBytes(path) : null);
                replace(path,entry.getValue());
            }
        } catch (IOException failure) {
            for (var entry : undo.reversed().entrySet()) {
                try { replace(entry.getKey(),entry.getValue()); }
                catch (IOException rollback) { failure.addSuppressed(rollback); }
            }
            throw failure;
        }
    }

    private static void replace(Path path, byte[] bytes) throws IOException {
        if (bytes == null) { Files.deleteIfExists(path); return; }
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(),".datagen-", ".tmp");
        try {
            Files.write(tmp,bytes);
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }
}
