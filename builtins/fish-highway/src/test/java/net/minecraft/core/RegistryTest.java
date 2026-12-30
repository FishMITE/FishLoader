package net.minecraft.core;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import net.neoforged.neoforge.registries.holdersets.*;
import java.util.Set;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;

class RegistryTest {
    private static final ResourceKey<Registry<String>> TYPE = ResourceKey.createRegistryKey(Identifier.parse("test:strings"));
    private static final ResourceKey<Registry<String>> OTHER = ResourceKey.createRegistryKey(Identifier.parse("test:other"));
    private static final Identifier NAME = Identifier.parse("test:first");

    @Test
    void keysAreCanonicalAndScoped() {
        var key = ResourceKey.create(TYPE, NAME);
        var other = ResourceKey.create(OTHER, NAME);
        assertSame(key, ResourceKey.create(TYPE, Identifier.parse("test:first")));
        assertSame(TYPE, key.registryKey());
        assertEquals(TYPE.identifier(), key.registry());
        assertNotEquals(key, other);
        assertSame(key, key.cast(TYPE).orElseThrow());
        assertTrue(key.cast(OTHER).isEmpty());

        Registry<String> registry = new MappedRegistry<>(TYPE);
        Registry.register(registry, key, "value");
        assertTrue(registry.containsKey(key));
        assertFalse(registry.containsKey(other));
        assertTrue(registry.getOptional(other).isEmpty());
        assertThrows(IllegalStateException.class, () -> registry.getValueOrThrow(other));
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, other, "other"));
        assertEquals("value", registry.getValueOrThrow(key));
    }

    @Test
    void reverseLookupUsesIdentityEvenForEqualValues() {
        Registry<String> registry = new MappedRegistry<>(TYPE);
        String first = Registry.register(registry, NAME, new String("value"));
        String second = Registry.register(registry, "test:second", new String("value"));
        assertSame(first, registry.getValue(NAME));
        assertSame(second, registry.byIdOrThrow(1));
        assertEquals(0, registry.getIdOrThrow(first));
        assertEquals(1, registry.getId(second));
        assertSame(ResourceKey.create(TYPE, NAME), registry.getResourceKey(first).orElseThrow());
        assertEquals(NAME, registry.getKey(first));
        assertNull(registry.getKey("value"));
        assertEquals(-1, registry.getId("value"));
        assertThrows(IllegalArgumentException.class, () -> registry.getIdOrThrow("value"));
        assertTrue(registry.getResourceKey("value").isEmpty());
        assertNull(registry.byId(-1));
        assertThrows(IllegalArgumentException.class, () -> registry.byIdOrThrow(2));
    }

    @Test
    void conflictsLeaveAllIndicesIntactAndFreezeClosesMutationPaths() {
        var registry = new MappedRegistry<>(TYPE);
        var keys = registry.keySet();
        Registry.register(registry, NAME, "first");
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, NAME, "second"));
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "test:second", "first"));
        assertThrows(NullPointerException.class, () -> Registry.register(registry, "test:null", null));
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "test:", "empty"));
        assertEquals(1, registry.size());
        assertEquals(Set.of(NAME), keys);
        assertEquals("first", registry.byId(0));
        assertEquals("first", registry.getOptional(NAME).orElseThrow());
        assertEquals(-1, registry.getId("second"));
        assertSame(registry, registry.freeze().freeze());
        assertThrows(IllegalStateException.class, () -> Registry.register(registry, "test:second", "second"));
        assertThrows(UnsupportedOperationException.class, keys::clear);
        var iterator = registry.iterator();
        assertEquals("first", iterator.next());
        assertThrows(UnsupportedOperationException.class, iterator::remove);
        assertFalse(iterator.hasNext());
    }

    @Test
    void sparseSlotsAreNotRenumberedOrCountedAsEntries() {
        var registry = new MappedRegistry<>(TYPE) {
            @Override protected int idForRegistration(String value) {
                return Integer.parseInt(value);
            }
        };
        Registry.register(registry, "test:high", "4095");
        Registry.register(registry, "test:low", "1");
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "test:conflict", "01"));
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "test:negative", "-1"));
        assertEquals(2, registry.size());
        assertFalse(registry.containsKey(Identifier.parse("test:conflict")));
        assertNull(registry.byId(0));
        assertNull(registry.byId(4094));
        assertEquals("4095", registry.byId(4095));
        assertEquals(List.of("1", "4095"), StreamSupport.stream(registry.spliterator(), false).toList());
    }

    @Test
    void defaultedRegistryKeepsHolderAndResourceKeyLookupsExact() {
        var registry = new RegistryBuilder<>(TYPE).defaultKey(NAME).withIntrusiveHolders()
                .disableRegistrationCheck().create();
        assertInstanceOf(DefaultedMappedRegistry.class, registry);
        assertEquals(NAME, ((DefaultedRegistry<?>) registry).getDefaultKey());
        var missing = Identifier.parse("test:missing");
        var key = ResourceKey.create(TYPE, missing);
        var first = registry.createIntrusiveHolder("first");
        Registry.register(registry, "test:other", first.value());
        assertTrue(registry.getAny().isEmpty());
        var fallback = registry.createIntrusiveHolder("fallback");
        Registry.register(registry, NAME, fallback.value());
        registry.freeze();

        assertSame(fallback, registry.getAny().orElseThrow());
        assertSame(fallback.value(), registry.getValue(missing));
        assertSame(fallback.value(), registry.getValue((Identifier) null));
        assertSame(fallback.value(), registry.byId(-1));
        assertSame(fallback.value(), registry.byId(999));
        assertEquals(1, registry.getId("absent"));
        assertEquals(1, registry.getId(key));
        assertEquals(NAME, registry.getKey("absent"));
        assertNull(registry.getKeyOrNull("absent"));
        assertNull(registry.getValue(key));
        assertTrue(registry.getOptional(key).isEmpty());
        assertTrue(registry.getOptional(missing).isEmpty());
        assertTrue(registry.get(key).isEmpty());
        assertTrue(registry.get(999).isEmpty());
        assertFalse(registry.containsKey(missing));
        assertThrows(IllegalStateException.class, () -> registry.getValueOrThrow(key));
    }

    @Test
    void synchronizedOrderAndAliasesFollowOnlyCommittedSnapshots() {
        var log = new java.util.ArrayList<String>();
        var registry = new RegistryBuilder<>(TYPE).defaultKey(NAME).sync(true)
                .onClear(r -> log.add("clear")).onAdd((r,i,k,v) -> log.add(i + v)).onBake(r -> log.add("bake"))
                .create(Set.of());
        var second = Identifier.parse("test:second");
        var old = Identifier.parse("test:old");
        registry.addAlias(old, NAME);
        assertThrows(IllegalArgumentException.class, () -> registry.addAlias(NAME, old));
        Registry.register(registry, NAME, "a");
        Registry.register(registry, second, "b");
        registry.freeze();
        assertEquals("a", registry.getValue(Identifier.parse("absent")));
        assertTrue(registry.getOptional(Identifier.parse("absent")).isEmpty());
        assertEquals(List.of("0a","1b","bake"),log);
        var storage = new MappedRegistry.DataMaps<Void>(List.of(registry));
        var batch = new MappedRegistry.DataMaps.Batch();
        batch.order(registry, new RegistrySnapshot(List.of(second,NAME), Map.of(old,second)));
        assertEquals("b",storage.prepareMaps(batch, () -> registry.byId(0)));
        assertEquals("a",registry.getValue(old));
        storage.publish(batch);
        assertEquals(0, registry.getId(old));
        assertEquals("b", registry.getValue(old));
        assertEquals(1, registry.getId("unknown"));
        assertSame(registry.get(NAME).orElseThrow(), registry.getAny().orElseThrow());
        assertEquals("b",registry.get(0).orElseThrow().value());
        storage.publish(new MappedRegistry.DataMaps.Batch());
        assertEquals("a",registry.getValue(old));
        assertEquals(List.of("0a","1b","bake","clear","0b","1a","bake","clear","0a","1b","bake"),log);
    }

    @Test
    void compositeSetsStayLiveThroughBothCodecs() throws Exception {
        var registry = new MappedRegistry<>(TYPE);
        Registry.register(registry, NAME, "a");
        Registry.register(registry, "test:second", "b");
        var tag = TagKey.create(TYPE, NAME);
        registry.bindTags(Map.of(tag,List.of(registry.get(0).orElseThrow())));
        registry.freeze();
        var storage = new MappedRegistry.DataMaps<Void>(List.of(registry));
        var provider = HolderLookup.Provider.create(registry);
        var set = new AndHolderSet<>(new AnyHolderSet<>(registry), new OrHolderSet<>(
                new NotHolderSet<>(registry,registry.get(tag).orElseThrow()), HolderSet.<String>direct()));
        var codec = RegistryCodecs.holderSet(TYPE);
        var ops = provider.jsonOps();
        var json = codec.encodeStart(ops,set).getOrThrow();
        var bytes = new java.io.ByteArrayOutputStream();
        var stream = ByteBufCodecs.holderSet(TYPE);
        stream.encode(new RegistryFriendlyByteBuf(new java.io.DataOutputStream(bytes),provider),codec.parse(ops,json).getOrThrow());
        var decoded = stream.decode(new RegistryFriendlyByteBuf(new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(bytes.toByteArray())),provider));
        assertEquals("b",decoded.get(0).value());
        registry.prepareTagReload(new net.minecraft.tags.TagLoader.LoadResult<>(TYPE,
                Map.of(tag, List.of(registry.get(1).orElseThrow())))).apply();
        assertEquals("a",decoded.get(0).value());
        assertEquals(json,codec.encodeStart(ops,decoded).getOrThrow());
    }
}
