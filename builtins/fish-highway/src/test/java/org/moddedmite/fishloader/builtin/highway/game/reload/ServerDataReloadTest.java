package org.moddedmite.fishloader.builtin.highway.game.reload;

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
import net.neoforged.neoforge.event.AddPackFindersEvent.*;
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
        var context = new ConditionContext(lookup, id -> false);
        var before = ConditionContext.beforeTags(lookup, id -> false);
        maps.apply(read(), tags ? new ConditionalOps<>(JsonOps.INSTANCE, lookup, before) : null,
                new ConditionalOps<>(JsonOps.INSTANCE, lookup, context), null, validate, this::onUpdate);
    }

    @Test void tagsAndMapsCommitTogetherAndRestoreAcrossSaves() throws IOException {
        Registry.register(items, "test:axe", "axe");
        Registry.register(items, "test:hoe", "hoe");
        items.freeze();
        var axe = items.getHolder(Identifier.parse("test:axe")).orElseThrow();
        var hoe = items.getHolder(Identifier.parse("test:hoe")).orElseThrow();
        items.bindStartupTags(Map.of(tools, List.of(axe)));
        var retained = items.getTag(tools).orElseThrow();
        var maps = new HighwayResourceReload(lookup, List.of(cost), List.of(items));
        reload(maps, false, () -> {});
        events.clear();
        var file = write("datapacks/a/data/" + TAG, """
                {"values":["test:hoe"]}
                """);
        var data = write("datapacks/b/data/" + MAP, """
                {"fish:conditions":[{"type":"fish:not","value":{"type":"fish:tag_empty","tag":"test:tools"}}],
                 "values":{"#test:tools":4}}
                """);
        reload(maps, true, () -> {
            assertTrue(hoe.is(tools));
            assertTrue(CompletableFuture.supplyAsync(() -> axe.is(tools) && !hoe.is(tools) && hoe.getData(cost) == null).join());
        });
        assertEquals(1, maps.version());
        assertInstanceOf(TagsUpdatedEvent.ServerDataLoad.class, events.getFirst());
        assertInstanceOf(DataMapsUpdatedEvent.class, events.getLast());
        assertEquals(List.of(hoe), retained.contents());
        assertTrue(retained.contains(hoe));
        assertFalse(axe.is(tools));
        assertEquals(4, hoe.getData(cost));

        Files.delete(file);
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
                {"fish:conditions":[{"type":"fish:tag_empty","tag":"test:tools"}],"values":{"test:axe":8}}
                """);
        assertThrows(IllegalStateException.class, () -> reload(maps, true, () -> { throw new IllegalStateException("closed"); }));
        assertEquals(2, maps.version());
        reload(maps, true, () -> {});
        assertEquals(8, axe.getData(cost));
        assertNull(hoe.getData(cost));
        assertTrue(items.getTag(tools).isEmpty());
        assertFalse(hoe.is(tools));
        assertTrue(retained.contents().isEmpty());
        maps.restore(events::add);
        assertEquals(0, maps.version());
        assertEquals(List.of(axe), retained.contents());
        assertTrue(axe.is(tools));
        assertNull(axe.getData(cost));
    }

    @Test void customTagOnlyRegistrySharesTheCommitAndSurvivesFailedResolution() throws IOException {
        Registry.register(items, "test:axe", "axe");
        items.freeze();
        items.bindStartupTags(Map.of());
        var spells = new MappedRegistry<String>(ResourceKey.createRegistryKey(Identifier.parse("test:magic")));
        Registry.register(spells, "test:fire", "fire");
        spells.freeze();
        spells.bindStartupTags(Map.of());
        var fire = spells.getHolder(Identifier.parse("test:fire")).orElseThrow();
        var key = TagKey.create(spells.key(), Identifier.parse("test:basic"));
        var provider = HolderLookup.Provider.create(items, spells);
        var maps = new HighwayResourceReload(provider, List.of(cost), List.of(items, spells));
        write("datapacks/a/data/" + TAG, "{\"values\":[\"test:axe\"]}");
        var custom = write("datapacks/a/data/test/tags/test/magic/basic.json", "{\"values\":[\"test:fire\"]}");
        write("datapacks/a/data/" + MAP, """
                {"fish:conditions":[{"type":"fish:not","value":{"type":"fish:tag_empty",
                 "registry":"test:magic","tag":"test:basic"}}],"values":{"#test:tools":7}}
                """);
        var before = new ConditionalOps<>(JsonOps.INSTANCE, provider, ConditionContext.beforeTags(provider, id -> false));
        var after = new ConditionalOps<>(JsonOps.INSTANCE, provider, new ConditionContext(provider, id -> false));
        maps.apply(read(), before, after, null, () -> {}, event -> {
            if (event instanceof TagsUpdatedEvent) throw new IllegalArgumentException("Post-commit notification");
            onUpdate(event);
        });
        var axe = items.getHolder(Identifier.parse("test:axe")).orElseThrow();
        assertTrue(fire.is(key));
        assertEquals(7, axe.getData(cost));
        assertEquals(1, events.size());
        Files.writeString(custom, "{\"values\":[\"#test:basic\"]}");
        Files.delete(save.resolve("datapacks/a/data/" + TAG));
        assertThrows(IllegalArgumentException.class, () -> maps.apply(read(), before, after, null, () -> {}, events::add));
        assertTrue(fire.is(key));
        assertTrue(axe.is(tools));
        assertEquals(7, axe.getData(cost));
        assertEquals(1, events.size());
    }

    @Test void priorityAndSelection() throws IOException {
        for (String name : List.of("before", "base", "after", "datapacks/a"))
            write(name + "/data/" + TAG, "{}");
        var archive = zip("z.zip", "data/" + TAG, "{}");
        var id = Identifier.parse("test:tags/item/tools.json");
        var sources = List.of(new Source(Identifier.parse("test:top"), save.resolve("after"), Position.TOP),
                new Source(Identifier.parse("test:bottom"), save.resolve("before"), Position.BOTTOM));
        var roots = Map.of("base", List.of(save.resolve("base/data")));
        var packs = HighwayResourceManager.read(roots, sources, save);
        assertEquals(List.of("test:bottom", "base", "test:top", "file/a", "file/z.zip"),
                packs.getResourceStack(id).stream().map(resource -> resource.sourcePackId()).toList());
        assertThrows(IOException.class, () -> HighwayResourceManager.read(roots, List.of(sources.getFirst(), sources.getFirst()), save));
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
        assertEquals(1, read().list("tags/item").size());
        var link = Files.createDirectories(save.resolve("datapacks/dir/data")).resolve("test");
        Files.createSymbolicLink(link, save);
        assertThrows(IOException.class, this::read);
    }
}
