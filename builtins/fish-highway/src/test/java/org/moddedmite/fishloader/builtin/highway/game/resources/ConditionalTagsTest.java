package org.moddedmite.fishloader.builtin.highway.game.resources;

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
                {"fish:conditions":[{"type":"fish:registered","value":"test:ore"}],"values":["test:ore"]}
                """);
        write("extra", "ores", """
                {"replace":true,"values":["missing:ore"],"fish:conditions":[{"type":"fish:never"}]}
                """);
        write("extra", "absent", """
                {"unknown_field":42,"fish:conditions":[{"type":"fish:mod_loaded","modid":"absent"}]}
                """);
        var result = HighwayTags.load(items, packs);
        assertEquals(1, result.size());
        assertEquals("ore", result.get(TagKey.create(items.key(), Identifier.parse("test:ores"))).getFirst().value());
    }

    @Test void rejectsEarlyTagQueriesAndInvalidActiveDataWithOrigin() throws IOException {
        items.freeze();
        for (var json : List.of(
                """
                {"fish:conditions":[{"type":"fish:tag_empty","tag":"test:ores"}],"values":[]}
                """,
                """
                {"fish:conditions":[{"type":"unknown:condition"}],"values":[]}
                """,
                """
                {"fish:conditions":[],"fish:conditions":[],"values":[]}
                """,
                """
                {"fish:conditions":[],"values":[{"id":"test:ore","required":1}]}
                """,
                """
                {"fish:conditions":[],"values":[],"replace":1}
                """,
                """
                {"fish:conditions":[],"values":[],"unknown":true}
                """)) {
            write("base", "ores", json);
            var failure = assertThrows(IOException.class, () -> HighwayTags.load(items, packs), json);
            assertTrue(failure.getMessage().contains("ores.json"));
            if (json.contains("tag_empty")) assertTrue(failure.getMessage().contains("before binding"));
        }
    }
}
