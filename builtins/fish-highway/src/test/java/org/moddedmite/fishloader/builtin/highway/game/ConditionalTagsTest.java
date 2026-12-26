package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConditionalTagsTest {
    @TempDir Path root;
    private final MappedRegistry<String> items = new MappedRegistry<>(ResourceKey.createRegistryKey(Identifier.parse("item")));
    private final LinkedHashMap<String, List<Path>> packs = new LinkedHashMap<>();

    private void write(String mod, String file, String json) throws IOException {
        var path = root.resolve(mod);
        packs.put(mod, List.of(path));
        Files.writeString(Files.createDirectories(path.resolve("test/tags/item")).resolve(file + ".json"), json);
    }

    @Test void inactiveReplacementCannotClearEarlierEntriesOrCreateEmptyTags() throws IOException {
        Registry.register(items, "test:ore", "ore");
        items.freeze();
        write("base", "ores", """
                {"neoforge:conditions":[{"type":"neoforge:registered","value":"test:ore"}],"values":["test:ore"]}
                """);
        write("extra", "ores", """
                {"replace":true,"values":["missing:ore"],"neoforge:conditions":[{"type":"neoforge:never"}]}
                """);
        write("extra", "absent", """
                {"unknown_field":42,"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"absent"}]}
                """);
        var result = TagLoader.load(items, packs);
        assertEquals(1, result.size());
        assertEquals("ore", result.get(TagKey.create(items.key(), Identifier.parse("test:ores"))).getFirst().value());
    }

    @Test void rejectsEarlyTagQueriesAndInvalidActiveDataWithOrigin() throws IOException {
        items.freeze();
        for (var json : List.of(
                """
                {"neoforge:conditions":[{"type":"neoforge:tag_empty","tag":"test:ores"}],"values":[]}
                """,
                """
                {"neoforge:conditions":[{"type":"unknown:condition"}],"values":[]}
                """,
                """
                {"neoforge:conditions":[],"neoforge:conditions":[],"values":[]}
                """,
                """
                {"neoforge:conditions":[],"values":[{"id":"test:ore","required":1}]}
                """,
                """
                {"neoforge:conditions":[],"values":[],"replace":1}
                """,
                """
                {"neoforge:conditions":[],"values":[],"unknown":true}
                """)) {
            write("base", "ores", json);
            var failure = assertThrows(IOException.class, () -> TagLoader.load(items, packs), json);
            assertTrue(failure.getMessage().contains("ores.json"));
            if (json.contains("tag_empty")) assertTrue(failure.getMessage().contains("before binding"));
        }
    }
}
