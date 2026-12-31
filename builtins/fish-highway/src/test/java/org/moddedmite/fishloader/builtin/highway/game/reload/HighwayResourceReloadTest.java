package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.registries.datamaps.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class HighwayResourceReloadTest {
    @TempDir Path root;
    private final ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(Identifier.parse("test:magic"));
    private final MappedRegistry<String> registry = new MappedRegistry<>(key);
    private final HolderLookup.Provider lookup = HolderLookup.Provider.create(registry);
    private final Map<String, List<Path>> packs = new LinkedHashMap<>();
    private final List<DataMapsUpdatedEvent> events = new ArrayList<>();
    private final DataMapType<String, List<String>> type = AdvancedDataMapType
            .builder(Identifier.parse("test:effects"), key, Codec.STRING.listOf())
            .merger(DataMapValueMerger.listMerger()).remover(Codec.STRING.xmap(Drop::new, Drop::name)).build();

    record Drop(String name) implements DataMapValueRemover<String, List<String>> {
        public Optional<List<String>> remove(List<String> data, Registry<String> registry,
                Either<TagKey<String>, ResourceKey<String>> source, String value) {
            return Optional.of(data.stream().filter(s -> !name.equals(s)).toList());
        }
    }

    private void write(String mod, String json) throws IOException {
        var dir = root.resolve(mod);
        packs.put(mod, List.of(dir));
        Files.writeString(Files.createDirectories(dir.resolve("data/test/data_maps/test/magic")).resolve("effects.json"), json);
    }

    private void load(HighwayResourceReload loader) throws IOException {
        loader.load(packs, new ConditionalOps<>(JsonOps.INSTANCE, lookup, new ReloadConditions(lookup, packs::containsKey)),
                null, events::add);
    }

    @Test void layersAndRollback() throws IOException {
        Registry.register(registry, "test:fire", "fire");
        var fire = registry.get(Identifier.parse("test:fire")).orElseThrow();
        registry.bindTags(Map.of(TagKey.create(key, Identifier.parse("test:basic")), List.of(fire)));
        registry.freeze();
        var loader = new HighwayResourceReload(lookup, List.of(type));
        write("a", """
                {"values":{"test:fire":["b"],"#test:basic":["a","drop"]}}
                """);
        write("b", """
                {"values":{"test:fire":["c"]},"remove":[{"key":"test:fire","remover":"drop"}]}
                """);
        load(loader);
        assertEquals(List.of("a","b","c"), fire.getData(type));
        write("b", """
                {"replace":true,"values":{"test:missing":["bad"]}}
                """);
        assertTrue(assertThrows(IOException.class, () -> load(loader)).getMessage().contains("effects.json"));
        assertEquals(List.of("a","b","c"), fire.getData(type));
        assertEquals(1, events.size());
        write("b", """
                {"replace":true,"neoforge:conditions":[{"type":"neoforge:never"}],"values":{}}
                """);
        load(loader);
        assertEquals(List.of("a","drop","b"), fire.getData(type));
        write("b", """
                {"values":{"test:fire":{"replace":true,"value":["x","y"]}},"remove":{"test:fire":"x"}}
                """);
        load(loader);
        assertEquals(List.of("y"), fire.getData(type));
        write("b", """
                {"values":{},"remove":["#test:basic"]}
                """);
        load(loader);
        assertNull(fire.getData(type));
        assertEquals(4, events.size());
    }

    @Test void laterFailureDoesNotPublishEarlierRegistry() throws IOException {
        var itemKey = ResourceKey.<String>createRegistryKey(Identifier.parse("item"));
        var items = new MappedRegistry<>(itemKey);
        Registry.register(items, "test:wand", "wand");
        items.freeze();
        registry.freeze();
        var wand = items.get(Identifier.parse("test:wand")).orElseThrow();
        var cost = DataMapType.builder(Identifier.parse("test:cost"), itemKey, Codec.INT).build();
        var provider = HolderLookup.Provider.create(items, registry);
        var ops = new ConditionalOps<>(JsonOps.INSTANCE, provider, new ReloadConditions(provider, packs::containsKey));
        var loader = new HighwayResourceReload(provider, List.of(cost, type));
        write("a", "{\"values\":{}}");
        var file = Files.createDirectories(root.resolve("a/data/test/data_maps/item")).resolve("cost.json");
        Files.writeString(file, "{\"values\":{\"test:wand\":1}}");
        loader.load(packs, ops, null, events::add);
        Files.writeString(file, "{\"values\":{\"test:wand\":2}}");
        write("a", "{\"values\":{\"test:missing\":[]}}");
        assertThrows(IOException.class, () -> loader.load(packs, ops, null, events::add));
        assertEquals(1, wand.getData(cost));
        assertEquals(2, events.size());
        packs.clear();
        loader.load(packs, ops, null, events::add);
        assertNull(wand.getData(cost));
        assertEquals(4, events.size());
    }
}
