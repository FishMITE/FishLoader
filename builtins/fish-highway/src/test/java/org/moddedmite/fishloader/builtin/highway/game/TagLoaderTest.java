package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.stream.JsonReader;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TagLoaderTest {
    private static final ResourceKey<Registry<String>> ITEM = ResourceKey.createRegistryKey(Identifier.parse("item"));
    private final Registry<String> registry = new MappedRegistry<>(ITEM);
    @TempDir Path temp;

    TagLoaderTest() {
        Registry.register(registry, "example:copper_ingot", "external");
        Registry.register(registry, "mite:copper_ingot", "internal");
        registry.freeze();
    }

    private static void write(Path root, String name, String json) throws IOException {
        var file = root.resolve("mite/tags/item/" + name + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private static TagKey<String> tag(String name) {
        return TagKey.create(ITEM, Identifier.parse("mite:" + name));
    }

    @Test
    void directoryAndJarGiveIdenticalResults() throws IOException {
        var base = temp.resolve("base");
        write(base, "ingots/copper", """
                {"values":["mite:copper_ingot"]}
                """);
        write(base, "all", """
                {"values":["#mite:ingots/copper","mite:copper_ingot",
                  {"id":"#test:missing","required":false},{"id":"test:missing","required":false}]}
                """);
        var mod = temp.resolve("mod");
        String json = """
                {"values":[{"id":"example:copper_ingot"}],"replace":false}
                """;
        write(mod, "ingots/copper", json);
        var result = TagLoader.load(registry, Map.of("test", List.of(base, mod)));
        assertEquals(List.of("internal", "external"), result.get(tag("all")).stream().map(Holder::value).toList());
        try (var jar = FileSystems.newFileSystem(temp.resolve("example.jar"), Map.of("create", "true"))) {
            write(jar.getPath("/data"), "ingots/copper", json);
        }
        try (var jar = FileSystems.newFileSystem(temp.resolve("example.jar"))) {
            assertEquals(result, TagLoader.load(registry, Map.of("test", List.of(base, jar.getPath("/data")))));
        }
    }

    @Test
    void replacementDiscardsUnresolvedReferences() throws IOException {
        write(temp, "a", """
                {"values":["#mite:a","missing"]}
                """);
        var override = temp.resolve("override");
        write(override, "a", """
                {"values":[],"replace":true}
                """);
        assertEquals(List.of(), TagLoader.load(registry, Map.of("test", List.of(temp, override))).get(tag("a")));
    }

    @Test
    void errorsIdentifySourceAndChain() throws IOException {
        write(temp, "a", """
                {"values":["#mite:b"]}
                """);
        var roots = Map.of("example", List.of(temp));
        var missing = assertThrows(IllegalArgumentException.class, () -> TagLoader.load(registry, roots));
        assertTrue(missing.getMessage().contains("#mite:b"));
        assertTrue(missing.getMessage().contains("example"));
        assertTrue(missing.getMessage().contains("$.values[0]"));
        write(temp, "b", """
                {"values":[{"id":"#mite:a","required":false}]}
                """);
        var cycle = assertThrows(IllegalArgumentException.class, () -> TagLoader.load(registry, roots));
        assertTrue(cycle.getMessage().contains("[mite:a, mite:b] -> #mite:a"));
    }

    @Test
    void unresolvedFileRoundTrip() throws IOException {
        var file = TagFileReader.read(new JsonReader(new StringReader("""
                {"replace":true,"values":["mite:copper_ingot",{"id":"#test:missing","required":false}]}
                """)));
        assertTrue(file.replace());
        assertEquals(List.of(new TagFile.TagEntry(Identifier.parse("mite:copper_ingot"), false, true),
                new TagFile.TagEntry(Identifier.parse("test:missing"), true, false)), file.values());
        var saved = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, file).getOrThrow();
        assertEquals(file, TagFileReader.read(new JsonReader(new StringReader(saved.toString()))));
    }

    @Test
    void invalidSecondEntryIncludesSourceAndIndex() throws IOException {
        write(temp, "bad", """
                {"values":["mite:copper_ingot",{"id":"#"}]}
                """);
        var failure = assertThrows(IOException.class, () -> TagLoader.load(registry, Map.of("example", List.of(temp))));
        for (String detail : List.of("example", "bad.json", "$.values[1]")) {
            assertTrue(failure.getMessage().contains(detail), failure.getMessage());
        }
    }

    @Test
    void malformedTagsFailBeforeResolution() throws IOException {
        for (String json : List.of("{\"values\":[],\"other\":true}", "{\"values\":[]} {}",
                "{\"values\":[{\"id\":\"x\",\"id\":\"y\"}]}", "{\"values\":[{\"id\":\"x\",\"other\":false}]}",
                "{\"values\":[{\"id\":\"x\",\"required\":1}]}", "{\"values\":[{}]}", "{\"values\":[\"BAD\"]}",
                "{\"values\":[],\"replace\":null}", "{}", "{'values':[]}", "{\"values\":[1]}", "{\"values\":[],\"values\":[]}",
                "{\"values\":[{\"id\":1}]}", "{\"values\":[\"#\"]}", "{\"replace\":\"true\",\"values\":[]}")) {
            write(temp, "bad", json);
            var failure = assertThrows(IOException.class, () -> TagLoader.load(registry, Map.of("test", List.of(temp))), json);
            assertTrue(failure.getMessage().contains("bad.json"));
        }
    }
}
