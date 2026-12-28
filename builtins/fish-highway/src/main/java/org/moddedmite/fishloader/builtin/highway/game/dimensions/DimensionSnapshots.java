package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import net.minecraft.resources.Identifier;

/** Immutable content-addressed blobs. Publish before the manifest so a failed commit never changes a live binding. */
final class DimensionSnapshots {
    private static final int LIMIT = 64 << 20;
    private final Path directory;
    private final Map<String,byte[]> staged = new LinkedHashMap<>();

    DimensionSnapshots(Path save) {
        directory = save.resolve("fish-worldgen");
    }

    private static String digest(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    String stage(DimensionDefinition definition) throws IOException {
        byte[] data = DimensionDefinition.CODEC.encodeStart(JsonOps.INSTANCE,definition)
                .getOrThrow(IOException::new).toString().getBytes(StandardCharsets.UTF_8);
        if (data.length>LIMIT) throw new IOException("Oversized worldgen snapshot "+definition.key());
        String hash = digest(data);
        staged.put(hash,data);
        return hash;
    }

    private byte[] read(String hash) throws IOException {
        if (!hash.matches("[0-9a-f]{64}") || !Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid snapshot directory or name "+hash);
        Path file = directory.resolve(hash+".json");
        if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)>LIMIT)
            throw new IOException("Missing or unsafe worldgen snapshot "+file);
        byte[] data = Files.readAllBytes(file);
        if (!digest(data).equals(hash)) throw new IOException("Damaged worldgen snapshot "+file);
        return data;
    }

    DimensionDefinition load(Identifier key,String hash) throws IOException {
        var data = staged.get(hash);
        if (data==null) data = read(hash);
        try {
            var json = JsonParser.parseString(new String(data,StandardCharsets.UTF_8));
            var definition = DimensionDefinition.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow(IOException::new);
            if (!key.equals(definition.key())) throw new IOException("Wrong dimension in snapshot for "+key);
            return definition;
        } catch (RuntimeException failure) {
            throw new IOException("Invalid worldgen snapshot for "+key,failure);
        }
    }

    void publish() throws IOException {
        if (staged.isEmpty()) return;
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe snapshot directory");
        for (var pair : staged.entrySet()) {
            var file = directory.resolve(pair.getKey()+".json");
            if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) {
                read(pair.getKey());
                continue;
            }
            var temp = Files.createTempFile(directory,"snapshot-",".tmp");
            try {
                Files.write(temp,pair.getValue());
                Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        staged.clear();
    }
}
