package org.moddedmite.fishloader.builtin.highway.game.resources;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagsProvider;
import java.util.concurrent.CompletableFuture;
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
        Files.writeString(Files.createDirectories(path.resolve("data/test/tags/item")).resolve(file + ".json"), json);
    }

    private List<String> members(String tag) throws IOException {
        var resources = HighwayResourceManager.read(packs, List.of(), null);
        var result = StartupTags.read(items, resources, null);
        var key = TagKey.create(items.key(), Identifier.parse("test:" + tag));
        return result.containsKey(key) ? result.get(key).stream().map(h -> h.value()).toList() : null;
    }

    @Test void customRegistryRoundTripsThroughPackOutputAndTheResourceStack() throws IOException {
        var registry = new MappedRegistry<String>(ResourceKey.createRegistryKey(Identifier.parse("example:magic")));
        Registry.register(registry, "demo:fire", "fire");
        registry.freeze();
        var key = TagKey.create(registry.key(), Identifier.parse("demo:basic"));
        var second = new MappedRegistry<String>(ResourceKey.createRegistryKey(Identifier.parse("other:magic")));
        Registry.register(second, "demo:ice", "ice");
        second.freeze();
        var secondKey = TagKey.create(second.key(), key.location());
        var output = new PackOutput(root.resolve("generated")).withModId("demo");
        var generator = new DataGenerator.Uncached(output.getOutputFolder(), "demo");
        generator.getPackGenerator(true, "demo").addProvider(pack -> new TagsProvider<String>(output, registry.key(),
                CompletableFuture.completedFuture(HolderLookup.Provider.create(registry))) {
            @Override protected void addTags(HolderLookup.Provider lookup) {
                tag(key).add(net.minecraft.resources.ResourceKey.create(registryKey, Identifier.parse("demo:fire")));
            }
        });
        generator.getPackGenerator(true, "demo").addProvider(pack -> new TagsProvider<String>(output, second.key(),
                CompletableFuture.completedFuture(HolderLookup.Provider.create(second))) {
            @Override protected void addTags(HolderLookup.Provider lookup) {
                tag(secondKey).add(ResourceKey.create(registryKey, Identifier.parse("demo:ice")));
            }
        });
        generator.run();
        var data = root.resolve("generated/data");
        assertTrue(Files.isRegularFile(data.resolve("demo/tags/example/magic/basic.json")));
        var resources = HighwayResourceManager.read(java.util.Map.of("demo", List.of(data.getParent())), List.of(), null);
        assertEquals("ice", StartupTags.read(second, resources, null).get(secondKey).getFirst().value());
        assertEquals("fire", StartupTags.read(registry, resources, null).get(key).getFirst().value());
    }

    @Test void tagFilesUseJsonOpsWithoutConditionFiltering() throws IOException {
        Registry.register(items, "test:ore", "ore");
        items.freeze();
        write("base", "ores", """
                {"values":["test:ore"]}
                """);
        write("extra", "ores", """
                {"replace":true,"values":[],"neoforge:conditions":[{"type":"neoforge:never"}],"unknown":42}
                """);
        assertEquals(List.of(), members("ores"));
    }

    @Test void removalsAreOptionalOrderedAndClearedByReplacement() throws IOException {
        Registry.register(items, "test:a", "a");
        Registry.register(items, "test:b", "b");
        items.freeze();
        write("base", "nested", """
                {"values":["test:a"]}
                """);
        write("base", "ores", """
                {"values":["test:a","test:b","test:a"]}
                """);
        write("remove", "ores", """
                {"values":["test:a"],"remove":["#test:nested","test:missing","#test:unknown"]}
                """);
        assertEquals(List.of("b"), members("ores"));
        write("restore", "ores", """
                {"values":["test:a"]}
                """);
        assertEquals(List.of("b", "a"), members("ores"));
        write("replace", "ores", """
                {"replace":true,"values":["test:a","test:b"],"remove":["test:b"]}
                """);
        assertEquals(List.of("a"), members("ores"));
    }

    @Test void invalidLayersDoNotClearLowerPacksAndMissingDependenciesStayLocal() throws IOException {
        Registry.register(items, "test:a", "a");
        items.freeze();
        write("base", "good", "{\"values\":[\"test:a\"]}");
        write("extra", "good", "{\"replace\":true,\"values\":42}");
        write("extra", "invalid", "{'values':[]}");
        write("base", "bad", "{\"values\":[\"test:missing\"]}");
        write("base", "dependent", "{\"values\":[\"#test:bad\"]}");
        write("base", "self", """
                {"values":[{"id":"#test:self","required":false},"#test:good"]}
                """);
        var result = StartupTags.read(items, HighwayResourceManager.read(packs, List.of(), null), null);
        assertEquals(2, result.size());
        for (String tag : List.of("good", "self")) {
            assertEquals("a", result.get(TagKey.create(items.key(), Identifier.parse("test:" + tag))).getFirst().value());
        }
    }
}
