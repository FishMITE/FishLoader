package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Test-only logical snapshots. Callers supply stable keys and explicit indices for ordered values. */
final class WorldgenDigest {
    private final SortedMap<String,String> fields = new TreeMap<>();

    void put(String path, String value) {
        if (fields.putIfAbsent(path, Objects.requireNonNull(value)) != null)
            throw new IllegalArgumentException("Duplicate field " + path);
    }

    String sha256() {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            fields.forEach((path, value) -> {
                update(hash, path);
                update(hash, value);
            });
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static void update(MessageDigest hash, String value) {
        var bytes = value.getBytes(StandardCharsets.UTF_8);
        hash.update(Integer.toString(bytes.length).getBytes(StandardCharsets.US_ASCII));
        hash.update((byte)':');
        hash.update(bytes);
    }

    Optional<String> firstDifference(WorldgenDigest other) {
        var keys = new TreeSet<>(fields.keySet());
        keys.addAll(other.fields.keySet());
        return keys.stream().filter(k -> !Objects.equals(fields.get(k), other.fields.get(k))).findFirst();
    }
}
