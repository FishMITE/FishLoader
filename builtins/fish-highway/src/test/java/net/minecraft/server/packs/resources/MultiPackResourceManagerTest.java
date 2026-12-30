package net.minecraft.server.packs.resources;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.KnownPack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MultiPackResourceManagerTest {
    private static final MetadataSectionType<String> LABEL = new MetadataSectionType<>("label", Codec.STRING);

    @Test void singleLookupUsesHigherMetadataWhileStacksKeepEachPacksMetadata() throws IOException {
        var key = Identifier.parse("a:dir/file");
        var meta = key.withPath("dir/file.mcmeta");
        var base = new Pack("base", Map.of(key, "base", meta, "{\"label\":\"base\"}"));
        var top = new Pack("top", Map.of(key, "top"));
        var overlay = new Pack("meta", Map.of(meta, "{\"label\":\"overlay\"}"));
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(base, top, overlay))) {
            var resource = manager.getResourceOrThrow(key);
            assertEquals("top", resource.readAllAsString());
            assertEquals("overlay", resource.metadata().getSection(LABEL).orElseThrow());
            var files = manager.listResources("dir", id -> true);
            assertEquals(Set.of(key), files.keySet());
            assertEquals("overlay", files.get(key).metadata().getSection(LABEL).orElseThrow());
            for (var stack : List.of(manager.getResourceStack(key), manager.listResourceStacks("dir", key::equals).get(key))) {
                assertEquals(List.of("base", "top"), stack.stream().map(Resource::sourcePackId).toList());
                assertEquals("base", stack.getFirst().metadata().getSection(LABEL).orElseThrow());
                assertTrue(stack.getLast().metadata().getSection(LABEL).isEmpty());
            }
            assertThrows(IllegalArgumentException.class, () -> manager.listResources("dir/", id -> true));
        }
        assertTrue(base.closed && top.closed && overlay.closed);
    }

    @Test void filterOnlyPackPairsNamespaceAndPathWithinOneRule() {
        var ax = Identifier.parse("a:dir/x");
        var ay = Identifier.parse("a:dir/y");
        var bx = Identifier.parse("b:dir/x");
        var by = Identifier.parse("b:dir/y");
        var base = new Pack("base", Map.of(ax, "x", ay, "y", bx, "x", by, "y"));
        var filter = new Pack("filter", Map.of());
        filter.filter = """
                {"block":[{"namespace":"a","path":"dir/x"},{"namespace":"b","path":"dir/y"}]}
                """;
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(base, filter))) {
            assertEquals(Set.of(ay, bx), manager.listResources("dir", id -> true).keySet());
            assertEquals(Set.of(ay, bx), manager.listResourceStacks("dir", id -> true).keySet());
            assertTrue(manager.getResource(ax).isEmpty());
            assertTrue(manager.getResourceStack(by).isEmpty());
            assertTrue(manager.getResource(ay).isPresent());
            assertEquals(1, manager.getResourceStack(bx).size());
        }
    }

    @Test void overlaysAreOnePackWithPrimaryMetadataAndLastOverlayFirst() throws IOException {
        var key = Identifier.parse("a:dir/file");
        var other = Identifier.parse("b:dir/other");
        var base = new Pack("base", Map.of(key, "base"));
        base.filter = """
                {"block":[{"namespace":"a","path":"dir/hidden"}]}
                """;
        var first = new Pack("first", Map.of(key, "first", other, "other"));
        var last = new Pack("last", Map.of(key, "last"));
        var pack = new OverlayedPackResources(base, List.of(first, last));
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            assertEquals(Set.of("a", "b"), manager.getNamespaces());
            assertTrue(pack.getMetadataSection(ResourceFilterSection.TYPE).isFiltered(Identifier.parse("a:dir/hidden")));
            assertEquals("last", manager.getResourceOrThrow(key).readAllAsString());
            assertEquals("base", manager.getResourceOrThrow(key).sourcePackId());
            assertEquals(1, manager.getResourceStack(key).size());
            var files = manager.listResources("dir", id -> true);
            assertEquals("last", files.get(key).readAllAsString());
            assertEquals("other", files.get(other).readAllAsString());
        }
        assertTrue(base.closed && first.closed && last.closed);
    }

    private static final class Pack implements PackResources {
        final String id;
        final Map<Identifier, String> files;
        String filter;
        boolean closed;

        Pack(String id, Map<Identifier, String> files) {
            this.id = id;
            this.files = files;
        }

        public String packId() { return id; }
        public void close() { closed = true; }
        public Optional<KnownPack> knownPackInfo() { return Optional.empty(); }
        public IoSupplier<InputStream> getRootResource(String... path) { return null; }
        public Set<String> getNamespaces(PackType type) {
            return files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet());
        }
        public IoSupplier<InputStream> getResource(PackType type, Identifier key) {
            String value = files.get(key);
            return value == null ? null : () -> new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
        }
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
            for (var key : files.keySet())
                if (key.getNamespace().equals(namespace) && key.getPath().startsWith(directory + "/"))
                    output.accept(key, getResource(type, key));
        }
        public <T> T getMetadataSection(MetadataSectionType<T> section) {
            return filter == null || !section.name().equals("filter") ? null
                    : section.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(filter)).getOrThrow();
        }
    }
}
