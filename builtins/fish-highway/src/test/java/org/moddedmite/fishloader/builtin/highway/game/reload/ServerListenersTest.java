package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.resources.*;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.resource.ContextAwareReloadListener;
import net.neoforged.neoforge.resource.ListenerKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static net.neoforged.neoforge.resource.NeoForgeReloadListeners.DATA_MAPS;
import static org.junit.jupiter.api.Assertions.*;

class ServerListenersTest {
    @TempDir Path save;
    static final Identifier A = Identifier.parse("test:a"), B = Identifier.parse("test:b"), C = Identifier.parse("test:c");
    static final Identifier FILE = Identifier.parse("test:rules/cost.json");
    static final ListenerKey<Index> INDEX = ListenerKey.create(A);

    static final class Index implements PreparableReloadListener {
        int value;
        public void reload(ResourceManager manager) throws IOException {
            var file = manager.getResource(FILE).orElseThrow();
            try (var reader = new com.google.gson.stream.JsonReader(file.openAsReader())) {
                value = org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.readObject(reader)
                        .get("value").getAsInt();
            } catch (IOException | RuntimeException failure) {
                throw new IOException(file.sourcePackId() + " data/" + FILE.getNamespace() + "/" + FILE.getPath(), failure);
            }
        }
    }

    private final ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(Identifier.parse("item"));
    private final MappedRegistry<String> items = new MappedRegistry<>(key);
    private final TagKey<String> tag = TagKey.create(key, Identifier.parse("test:ores"));
    private final DataMapType<String, Integer> cost = DataMapType.builder(Identifier.parse("test:cost"), key, Codec.INT).build();
    private final HolderLookup.Provider lookup = HolderLookup.Provider.create(items);
    private final HighwayResourceReload loader;
    private final Holder.Reference<String> ore;
    private int updates;

    ServerListenersTest() {
        Registry.register(items, "test:ore", "ore");
        items.freeze();
        ore = items.get(Identifier.parse("test:ore")).orElseThrow();
        loader = new HighwayResourceReload(lookup, List.of(cost), List.of(items));
    }

    private void write(String name, String body) throws IOException {
        var file = save.resolve("datapacks/" + name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, body);
    }

    private void load(Consumer<AddServerReloadListenersEvent> register) throws IOException {
        var before = new ConditionalOps<>(JsonOps.INSTANCE, lookup, ReloadConditions.beforeTags(lookup, id -> false));
        var after = new ConditionalOps<>(JsonOps.INSTANCE, lookup, new ReloadConditions(lookup, id -> false));
        loader.apply(HighwayResourceManager.read(Map.of(), List.of(), save), before, after, null, () -> {}, event -> {
            if (event instanceof AddServerReloadListenersEvent add) register.accept(add);
            if (event instanceof TagsUpdatedEvent.ServerDataLoad tags) {
                assertSame(loader.listeners(), tags.getServerResources());
                new net.neoforged.neoforge.common.NeoForgeEventHandler().tagsUpdated(tags);
                updates++;
            }
        });
    }

    @Test void sortedListenersSeePendingTagsAndCommittedMapsAndReadOnlyResources() throws IOException {
        write("a/data/test/rules/cost.json", "{\"value\":1}");
        write("z/data/test/rules/cost.json", "{\"value\":6}");
        write("a/data/test/tags/item/ores.json", "{\"values\":[\"test:ore\"]}");
        write("a/data/test/data_maps/item/cost.json", "{\"values\":{\"#test:ores\":3}}");
        var order = new ArrayList<Identifier>();
        load(event -> {
            assertTrue(event.getConditionContext().isTagLoaded(tag));
            var candidate = event.getServerResources();
            assertThrows(IllegalArgumentException.class, () -> candidate.getListener(INDEX));
            event.addListener(B, resources -> {
                assertEquals(6, candidate.getListener(INDEX).value);
                assertNull(ore.getData(cost));
                order.add(B);
            });
            event.addRetainedListener(INDEX, new Index());
            event.addDependency(A, B);
            event.addDependency(A, B);
            event.addListener(C, resources -> {
                assertFalse(ore.is(tag));
                assertNull(ore.getData(cost));
                var stack = resources.getResourceStack(FILE);
                assertEquals(List.of("file/a", "file/z"), stack.stream().map(Resource::sourcePackId).toList());
                var listed = resources.listResourceStacks("rules", id -> true).get(FILE);
                assertEquals(stack.stream().map(Resource::sourcePackId).toList(), listed.stream().map(Resource::sourcePackId).toList());
                var winner = resources.listResources("rules", FILE::equals).get(FILE);
                assertSame(stack.getLast().source(), winner.source());
                assertEquals(stack.getLast().readAllAsString(), winner.readAllAsString());
                listed.clear();
                assertEquals(2, resources.getResourceStack(FILE).size());
                assertTrue(resources.listResources("rule", id -> true).isEmpty());
                assertEquals(1, net.minecraft.util.StrictJsonParser.parse(stack.getFirst().readAllAsString()).getAsJsonObject().get("value").getAsInt());
                order.add(C);
            });
            event.addDependency(C, DATA_MAPS);
            assertEquals(C, event.getNameLookup().apply(event.getRegistry().get(C)));
            assertThrows(UnsupportedOperationException.class, () -> event.getRegistry().clear());
        });
        assertEquals(List.of(C, B), order);
        assertEquals(6, loader.listeners().getListener(INDEX).value);
        assertThrows(IllegalArgumentException.class, () -> loader.listeners().getListener(ListenerKey.create(B)));
        assertEquals(1, updates);
    }

    @Test void listenerFailureRetainsLastCommittedSessionAndAllowsRetry() throws IOException {
        write("a/data/test/rules/cost.json", "{\"value\":1}");
        write("a/data/test/data_maps/item/cost.json", "{\"values\":{\"test:ore\":3}}");
        load(event -> event.addRetainedListener(INDEX, new Index()));
        var first = loader.listeners();
        write("a/data/test/rules/cost.json", "{\"value\":2}");
        write("a/data/test/tags/item/ores.json", "{\"values\":[\"test:ore\"]}");
        write("a/data/test/data_maps/item/cost.json", "{\"values\":{\"#test:ores\":4}}");
        var failure = assertThrows(IOException.class, () -> load(event -> {
            var candidate = event.getServerResources();
            event.addRetainedListener(INDEX, new Index());
            event.addListener(B, resources -> {
                assertEquals(2, candidate.getListener(INDEX).value);
                assertEquals(3, ore.getData(cost));
                assertFalse(ore.is(tag));
                assertTrue(CompletableFuture.supplyAsync(() ->
                        !ore.is(tag) && ore.getData(cost) == 3 && loader.listeners() == first).join());
                throw new IOException("bad rules");
            });
            event.addDependency(A, B);
            event.addListener(C, ignored -> fail("ran after a failed listener"));
        }));
        assertTrue(failure.getMessage().contains("test:b"));
        assertSame(first, loader.listeners());
        assertEquals(1, first.getListener(INDEX).value);
        assertEquals(3, ore.getData(cost));
        assertFalse(ore.is(tag));
        assertEquals(1, updates);
        assertThrows(IllegalArgumentException.class, () -> load(e -> e.addRetainedListener(INDEX, first.getListener(INDEX))));
        write("a/data/test/rules/cost.json", "{\"value\":2,\"value\":2}");
        var parse = assertThrows(IOException.class, () -> load(e -> e.addRetainedListener(INDEX, new Index())));
        assertTrue(parse.getMessage().contains("file/a data/test/rules/cost.json"));
        write("a/data/test/rules/cost.json", "{\"value\":2}");
        load(e -> e.addRetainedListener(INDEX, new Index()));
        assertNotSame(first, loader.listeners());
        assertEquals(2, loader.listeners().getListener(INDEX).value);
        assertEquals(4, ore.getData(cost));
        assertTrue(ore.is(tag));
        assertEquals(2, updates);
    }

    @Test void conditionalContextIsScopedToEachAttempt() throws IOException {
        class Conditional extends ContextAwareReloadListener {
            boolean found;
            boolean cleared() { return getContext() == ICondition.IContext.EMPTY; }
            public void reload(ResourceManager manager) throws IOException {
                assertSame(ore, getRegistryLookup().getOrThrow(ore.key()));
                assertEquals(getContext().isTagLoaded(tag), getRegistryLookup().get(tag).isPresent());
                var json = net.minecraft.util.StrictJsonParser.parse(manager.getResource(FILE).orElseThrow().readAllAsString()).getAsJsonObject();
                found = makeConditionalOps().filter(json).isPresent();
                if (!found) throw new IOException("Condition rejected");
            }
        }
        var listener = new Conditional();
        write("a/data/test/rules/cost.json", """
                {"neoforge:conditions":[{"type":"neoforge:tag_empty","tag":"test:ores"}],"value":1}
                """);
        load(event -> event.addListener(A, listener));
        assertTrue(listener.found);
        assertTrue(listener.cleared());
        write("a/data/test/tags/item/ores.json", "{\"values\":[\"test:ore\"]}");
        assertThrows(IOException.class, () -> load(event -> event.addListener(A, listener)));
        assertFalse(listener.found);
        assertTrue(listener.cleared());
        assertFalse(ore.is(tag));
    }

    @Test void tagEventSurroundsMapApplicationAndPrecedesComponentBinding() throws IOException {
        write("a/data/test/tags/item/ores.json", "{\"values\":[\"test:ore\"]}");
        write("a/data/test/data_maps/item/cost.json", "{\"values\":{\"#test:ores\":3}}");
        var order = new ArrayList<String>();
        var before = new ConditionalOps<>(JsonOps.INSTANCE, lookup, ReloadConditions.beforeTags(lookup, id -> false));
        var after = new ConditionalOps<>(JsonOps.INSTANCE, lookup, new ReloadConditions(lookup, id -> false));
        loader.apply(HighwayResourceManager.read(Map.of(), List.of(), save), before, after, null, () -> {}, event -> {
            if (event instanceof AddServerReloadListenersEvent add) {
                assertEquals(List.of(ore), add.getConditionContext().getTag(tag));
                assertFalse(ore.is(tag));
                order.add("prepare");
            } else if (event instanceof TagsUpdatedEvent.ServerDataLoad tags) {
                assertSame(items, tags.getRegistries().lookupOrThrow(key));
                assertTrue(ore.is(tag));
                assertNull(ore.getData(cost));
                assertFalse(ore.areComponentsBound());
                order.add("tags");
                new net.neoforged.neoforge.common.NeoForgeEventHandler().tagsUpdated(tags);
                order.add("after maps");
            } else if (event instanceof net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent) {
                assertEquals(3, ore.getData(cost));
                assertFalse(ore.areComponentsBound());
                order.add("maps");
            } else if (event instanceof net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent bound) {
                assertTrue(bound.shouldUpdateStaticData());
                assertTrue(ore.areComponentsBound());
                order.add("components");
            }
        });
        assertEquals(List.of("prepare", "tags", "maps", "after maps", "components"), order);
        assertThrows(IllegalStateException.class, () -> loader.listeners().updateComponentsAndStaticRegistryTags());
    }

    @Test void graphErrorsPrecedeExecutionAndRegistrationCannotEscape() throws IOException {
        PreparableReloadListener never = resources -> fail("Invalid graph executed");
        assertThrows(IllegalArgumentException.class, () -> load(e -> {
            e.addListener(A, never);
            e.addListener(B, never);
        }));
        assertThrows(IllegalArgumentException.class, () -> load(e -> e.addListener(DATA_MAPS, never)));
        assertThrows(IllegalArgumentException.class, () -> load(e -> e.addDependency(A, DATA_MAPS)));
        var captured = new ArrayList<AddServerReloadListenersEvent>();
        var failure = assertThrows(IllegalArgumentException.class, () -> load(e -> {
            captured.add(e);
            e.addListener(C, never);
            e.addListener(B, ignored -> {});
            e.addListener(A, ignored -> {});
            e.addDependency(B, C);
            e.addDependency(A, B);
            e.addDependency(B, A);
        }));
        assertTrue(failure.getMessage().contains("test:b -> test:a -> test:b"), failure::getMessage);
        assertThrows(IllegalStateException.class, () -> captured.getFirst().addListener(A, never));
        assertEquals(0, updates);
        var order = new ArrayList<Identifier>();
        load(e -> {
            CompletableFuture.runAsync(() -> assertThrows(IllegalStateException.class, () -> e.addListener(A, never))).join();
            e.addListener(A, ignored -> order.add(A));
            e.addListener(B, ignored -> order.add(B));
            e.addListener(C, ignored -> order.add(C));
            e.addDependency(B, A);
        });
        assertEquals(List.of(B, A, C), order);
    }
}
