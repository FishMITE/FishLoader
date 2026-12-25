package net.minecraft.core;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

import java.util.List;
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
}
