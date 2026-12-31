package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.tags.TagKey;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.conditions.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.repository.Pack.Position;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.registries.datamaps.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ServerDataReloadTest {
    @TempDir Path save;
    private static final String TAG = "test/tags/item/tools.json";
    private static final String MAP = "test/data_maps/item/cost.json";
    private final ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(Identifier.parse("item"));
    private final MappedRegistry<String> items = new MappedRegistry<>(key);
    private final HolderLookup.Provider lookup = HolderLookup.Provider.create(items);
    private final TagKey<String> tools = TagKey.create(items.key(), Identifier.parse("test:tools"));
    private final DataMapType<String,Integer> cost = DataMapType.builder(Identifier.parse("test:cost"), key, Codec.INT).build();
    private final List<Event> events = new ArrayList<>();

    private void onUpdate(Event event) {
        if (event instanceof TagsUpdatedEvent.ServerDataLoad tags)
            new net.neoforged.neoforge.common.NeoForgeEventHandler().tagsUpdated(tags);
        if (!(event instanceof AddServerReloadListenersEvent)) events.add(event);
    }

    private Path write(String key, String text) throws IOException {
        var path = save.resolve(key);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, text);
    }

    private Path zip(String name, String key, String text) throws IOException {
        var path = Files.createDirectories(save.resolve("datapacks")).resolve(name);
        try (var output = new ZipOutputStream(Files.newOutputStream(path))) {
            output.putNextEntry(new ZipEntry(key));
            output.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return path;
    }

    private HighwayResourceManager read() throws IOException { return HighwayResourceManager.read(Map.of(), List.of(), save); }

    private void reload(HighwayResourceReload maps, boolean tags, Runnable validate) throws IOException {
        var context = new ReloadConditions(lookup, id -> false);
        var before = ReloadConditions.beforeTags(lookup, id -> false);
        maps.apply(read(), tags ? new ConditionalOps<>(JsonOps.INSTANCE, lookup, before) : null,
                new ConditionalOps<>(JsonOps.INSTANCE, lookup, context), null, validate, this::onUpdate);
    }

    @Test void mapsApplyInsideTagEventAndRestoreAcrossSaves() throws IOException {
        Registry.register(items, "test:axe", "axe");
        Registry.register(items, "test:hoe", "hoe");
        var axe = items.get(Identifier.parse("test:axe")).orElseThrow();
        var hoe = items.get(Identifier.parse("test:hoe")).orElseThrow();
        items.bindTags(Map.of(tools, List.of(axe)));
        items.freeze();
        var retained = items.get(tools).orElseThrow();
        var maps = new HighwayResourceReload(lookup, List.of(cost), List.of(items));
        reload(maps, false, () -> {});
        events.clear();
        var file = write("datapacks/a/data/" + TAG, """
                {"values":["test:hoe"]}
                """);
        var data = write("datapacks/b/data/" + MAP, """
                {"neoforge:conditions":[{"type":"neoforge:not","value":{"type":"neoforge:tag_empty","tag":"test:tools"}}],
                 "values":{"#test:tools":4}}
                """);
        reload(maps, true, () -> {
            assertFalse(hoe.is(tools));
            assertTrue(CompletableFuture.supplyAsync(() -> axe.is(tools) && !hoe.is(tools) && hoe.getData(cost) == null).join());
        });
        assertEquals(1, maps.version());
        assertInstanceOf(TagsUpdatedEvent.ServerDataLoad.class, events.get(1));
        assertInstanceOf(DataMapsUpdatedEvent.class, events.getFirst());
        assertInstanceOf(net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent.class, events.getLast());
        assertEquals(List.of(hoe), retained.contents());
        assertTrue(retained.contains(hoe));
        assertFalse(axe.is(tools));
        assertEquals(4, hoe.getData(cost));

        Files.delete(file);
        write("datapacks/a/data/test/tags/item/other.json", "{\"values\":[]}");
        reload(maps, false, () -> {});
        assertTrue(hoe.is(tools), "maps-only reload keeps the last committed tags");
        assertEquals(4, hoe.getData(cost));
        events.clear();
        Files.writeString(data, "{\"values\":{\"test:missing\":2}}");
        assertThrows(IOException.class, () -> reload(maps, true, () -> {}));
        assertEquals(2, maps.version());
        assertTrue(events.isEmpty());
        assertEquals(4, hoe.getData(cost));
        assertTrue(hoe.is(tools));

        Files.writeString(data, """
                {"neoforge:conditions":[{"type":"neoforge:tag_empty","tag":"test:tools"}],"values":{"test:axe":8}}
                """);
        assertThrows(IllegalStateException.class, () -> reload(maps, true, () -> { throw new IllegalStateException("closed"); }));
        assertEquals(2, maps.version());
        reload(maps, true, () -> {});
        assertEquals(8, axe.getData(cost));
        assertNull(hoe.getData(cost));
        assertTrue(items.get(tools).isEmpty());
        assertFalse(hoe.is(tools));
        assertEquals(List.of(hoe), retained.contents());
        assertFalse(retained.contains(hoe));
        events.clear();
        maps.restore(events::add);
        assertTrue(events.stream().noneMatch(TagsUpdatedEvent.class::isInstance));
        assertEquals(0, maps.version());
        assertEquals(List.of(axe), retained.contents());
        assertTrue(axe.is(tools));
        assertNull(axe.getData(cost));
    }

    @Test void emptyBuildKeepsBoundTagsWhileExplicitEmptyReplacesMembers() throws IOException {
        Registry.register(items, "test:axe", "axe");
        items.freeze();
        var spells = new MappedRegistry<String>(ResourceKey.createRegistryKey(Identifier.parse("test:magic")));
        Registry.register(spells, "test:fire", "fire");
        spells.freeze();
        var fire = spells.get(Identifier.parse("test:fire")).orElseThrow();
        var key = TagKey.create(spells.key(), Identifier.parse("test:basic"));
        var provider = HolderLookup.Provider.create(items, spells);
        var maps = new HighwayResourceReload(provider, List.of(cost), List.of(items, spells));
        write("datapacks/a/data/" + TAG, "{\"values\":[\"test:axe\"]}");
        var custom = write("datapacks/a/data/test/tags/test/magic/basic.json", "{\"values\":[\"test:fire\"]}");
        write("datapacks/a/data/" + MAP, """
                {"neoforge:conditions":[{"type":"neoforge:not","value":{"type":"neoforge:tag_empty",
                 "registry":"test:magic","tag":"test:basic"}}],"values":{"#test:tools":7}}
                """);
        var before = new ConditionalOps<>(JsonOps.INSTANCE, provider, ReloadConditions.beforeTags(provider, id -> false));
        var after = new ConditionalOps<>(JsonOps.INSTANCE, provider, new ReloadConditions(provider, id -> false));
        assertThrows(IllegalArgumentException.class, () -> maps.apply(read(), before, after, null, () -> {}, event -> {
            onUpdate(event);
            if (event instanceof TagsUpdatedEvent) throw new IllegalArgumentException("Post-commit notification");
        }));
        var axe = items.get(Identifier.parse("test:axe")).orElseThrow();
        assertTrue(fire.is(key));
        assertEquals(7, axe.getData(cost));
        assertEquals(2, events.size());
        Files.writeString(custom, "{\"values\":[\"#test:basic\"]}");
        Files.delete(save.resolve("datapacks/a/data/" + TAG));
        events.clear();
        maps.apply(read(), before, after, null, () -> {}, this::onUpdate);
        assertTrue(fire.is(key));
        assertTrue(axe.is(tools));
        assertEquals(7, axe.getData(cost));
        assertInstanceOf(TagsUpdatedEvent.ServerDataLoad.class, events.get(1));

        Files.writeString(custom, "{\"values\":[]}");
        maps.apply(read(), before, after, null, () -> {}, this::onUpdate);
        assertTrue(spells.get(key).orElseThrow().contents().isEmpty());
        assertFalse(fire.is(key));
        assertNull(axe.getData(cost));
    }

    private RepositorySource source(String id, String root, Position position) {
        return accept -> {
            try {
                var supplier = ResourcePackLoader.createPackForMod(List.of(save.resolve(root)));
                accept.accept(ResourcePackLoader.readWithOptionalMeta(id, supplier, PackType.SERVER_DATA,
                        new PackSelectionConfig(true, position, false)));
            } catch (IOException error) {
                throw new java.io.UncheckedIOException(error);
            }
        };
    }

    @Test void filtersApplyToBusinessLayersAndReopenedPacks() throws IOException {
        write("base/data/" + TAG, "{}");
        write("base/data/test/raw/value.bin", "raw");
        var id = Identifier.parse("test:tags/item/tools.json");
        var roots = Map.of("base", List.of(save.resolve("base")));
        var previous = HighwayResourceManager.read(roots, List.of(), save);
        assertTrue(previous.getResource(id).isPresent());
        Files.createDirectories(save.resolve("datapacks/filter/data"));
        write("datapacks/filter/pack.mcmeta", """
                {"filter":{"block":[{"namespace":"test","path":"tags/.*"}]}}
                """);
        var filtered = HighwayResourceManager.read(roots, List.of(), save);
        for (var resources : List.of(filtered, HighwayResourceManager.reopen(filtered.selection()))) {
            assertTrue(resources.getResource(id).isEmpty());
            assertTrue(resources.getResourceStack(id).isEmpty());
            assertFalse(resources.listResourceStacks("tags", key -> true).containsKey(id));
            assertTrue(resources.data().winners("tags/item").isEmpty());
            assertTrue(resources.data().report().keySet().stream().noneMatch(key -> key.toString().contains(TAG)));
            assertTrue(resources.getResource(Identifier.parse("test:raw/value.bin")).isPresent());
            assertTrue(resources.data().winners("raw").isEmpty());
        }
        write("datapacks/filter/data/" + TAG, "{}");
        var reopened = HighwayResourceManager.reopen(filtered.selection());
        assertEquals("file/filter", reopened.data().winners("tags/item").getFirst().sourcePackId());
        assertEquals(1, reopened.getResourceStack(id).size());
        assertTrue(filtered.getResource(id).isEmpty());
        assertTrue(previous.getResource(id).isPresent());
    }

    @Test void reopeningRechecksModPaths() throws IOException {
        write("base/data/" + TAG, "{}");
        var original = HighwayResourceManager.read(Map.of("base", List.of(save.resolve("base"))), List.of(), save);
        Files.createSymbolicLink(save.resolve("base/data/linked"), save);
        assertThrows(IOException.class, () -> HighwayResourceManager.reopen(original.selection()));
        assertEquals(1, original.data().winners("tags/item").size());
    }

    @Test void archiveOverlaysAreOneLayerAndCanBeReplaced() throws IOException {
        var path = Files.createDirectories(save.resolve("datapacks")).resolve("layer.zip");
        try (var output = new ZipOutputStream(Files.newOutputStream(path))) {
            output.putNextEntry(new ZipEntry("pack.mcmeta"));
            output.write("""
                    {"overlays":{"entries":[{"directory":"extra","min_format":129,"max_format":129}]}}
                    """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.putNextEntry(new ZipEntry("data/" + TAG));
            output.write("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.putNextEntry(new ZipEntry("extra/data/" + TAG));
            output.write("{\"extra\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        var original = read();
        var stack = original.data().winners("tags/item");
        assertEquals(1, stack.size());
        assertTrue(stack.getFirst().readJson().getAsJsonObject().has("extra"));
        Files.delete(path);
        zip("layer.zip", "data/" + TAG, "{}");
        assertFalse(read().data().winners("tags/item").getFirst().readJson().getAsJsonObject().has("extra"));
        assertTrue(stack.getFirst().readJson().getAsJsonObject().has("extra"));
    }

    @Test void priorityAndSelection() throws IOException {
        for (String name : List.of("before", "base", "after", "datapacks/a"))
            write(name + "/data/" + TAG, "{}");
        var archive = zip("z.zip", "data/" + TAG, "{}");
        var id = Identifier.parse("test:tags/item/tools.json");
        var sources = List.of(source("test:top", "after", Position.TOP),
                source("test:bottom", "before", Position.BOTTOM));
        var roots = Map.of("base", List.of(save.resolve("base")));
        var packs = HighwayResourceManager.read(roots, sources, save);
        assertEquals(List.of("test:bottom", "mod/base", "test:top", "file/a", "file/z.zip"),
                packs.getResourceStack(id).stream().map(resource -> resource.sourcePackId()).toList());

        write("fish-datapacks.json", "{\"enabled\":[\"z.zip\",\"a\"]}");
        assertEquals("file/a", read().getResource(id).orElseThrow().sourcePackId());
        Files.delete(archive);
        assertThrows(IOException.class, this::read);
        write("fish-datapacks.json", "{\"enabled\":[]}");
        assertTrue(read().getResourceStack(id).isEmpty());
        for (String names : List.of("\"a\",\"a\"", "\"../base\"", "\"/tmp\"", "42")) {
            write("fish-datapacks.json", "{\"enabled\":[" + names + "]}");
            assertThrows(IOException.class, this::read);
        }
    }

    @Test void invalidArchiveAndLinkedFoldersAreRejected() throws IOException {
        for (String path : List.of("data/../escape", "data/test//bad.json", "data/Test/bad.json", "missing/data.json")) {
            zip("bad.zip", path, "{}");
            assertThrows(IOException.class, this::read);
        }
        zip("bad.zip", "data/" + TAG, "x".repeat((8 << 20) + 1));
        assertThrows(IOException.class, this::read);
        zip("bad.zip", "data/" + TAG, "{}");
        assertEquals(1, read().data().winners("tags/item").size());
        var link = Files.createDirectories(save.resolve("datapacks/dir/data")).resolve("test");
        Files.createSymbolicLink(link, save);
        assertThrows(IOException.class, this::read);
    }
}
