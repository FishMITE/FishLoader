package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.nio.file.*;
import net.minecraft.resources.Identifier;

final class DataFiles {
    interface Consumer {
        void accept(Identifier id, String origin, com.google.gson.JsonObject json);
    }

    static void read(String mod, Path root, String directory, Consumer consumer) throws IOException {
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
                            reader.setStrictness(Strictness.STRICT);
                            var json = JsonParser.parseReader(reader).getAsJsonObject();
                            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing JSON");
                            consumer.accept(id, origin, json);
                        } catch (RuntimeException e) {
                            throw new IOException("Invalid " + directory + " " + origin + ": " + e.getMessage(), e);
                        }
                    }
                }
            }
        }
    }

}
