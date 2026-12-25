package org.moddedmite.fishloader.builtin.highway.api;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LegacyBindingsTest {
    private record Content(String label) {}
    private static final class Allocated {}
    private static final class Closed {}

    @Test
    void closingPreservesLookupsAndRejectsLaterBindings() {
        var bindings = LegacyBindings.of(Closed.class);
        var registry = new MappedRegistry<>(ResourceKey.<Closed>createRegistryKey(Identifier.parse("test:closed")));
        var value = new Closed();
        var key = Identifier.parse("example:existing");
        bindings.attach(registry);
        bindings.bind(value, key);
        assertFalse(bindings.eventsComplete());
        bindings.markEventsComplete();
        bindings.close();
        assertTrue(bindings.eventsComplete());
        assertEquals(key, bindings.modKey(value));
        assertThrows(IllegalStateException.class, () -> bindings.markOriginal(0));
        assertThrows(IllegalStateException.class, () -> bindings.bind(new Closed(), Identifier.parse("example:late")));
        bindings.reserveSlot(42);
        assertFalse(bindings.reserved(42));
    }

    @Test
    void queuesByIdentityAndProtectsOriginalNamesAcrossReplays() {
        var bindings = LegacyBindings.of(Content.class);
        var type = ResourceKey.<Content>createRegistryKey(Identifier.parse("test:content"));
        var registry = new MappedRegistry<>(type);
        var original = new Content("same");
        var custom = new Content("same");
        var name = Identifier.parse("example:custom");
        var other = Identifier.parse("example:other");
        bindings.bind(custom, name);
        assertNull(bindings.modKey(custom));
        assertThrows(IllegalArgumentException.class, () -> bindings.bind(custom, other));
        bindings.attach(registry);
        Registry.register(registry, "mite:original", original);
        bindings.markOriginal(registry.getId(original));
        assertNull(bindings.modKey(original));
        assertEquals(name, bindings.modKey(custom));
        bindings.bind(original, other);
        assertEquals(Identifier.parse("mite:original"), registry.getKey(original));
        registry.freeze();
        bindings.bind(custom, name);
        assertThrows(IllegalArgumentException.class, () -> bindings.bind(custom, other));
        assertThrows(IllegalStateException.class, () -> bindings.bind(new Content("late"), other));
    }

    @Test
    void acceptsOnlyUnambiguousAllocationsMatchingTheEventNamespace() {
        var bindings = LegacyBindings.of(Allocated.class);
        var name = Identifier.parse("example:ingot");
        bindings.reserveSlot(4096);
        assertTrue(bindings.reserved(4096));
        assertNull(bindings.resolve("example", 4096, slot -> false));
        bindings.reserve(4096, name, 4352);
        bindings.reserve(4096, name, 4352);
        assertEquals(name, bindings.resolve("Example", 4096, slot -> false));
        assertNull(bindings.resolve("another", 4096, slot -> false));
        assertNull(bindings.resolve("example", 4096, slot -> slot == 4352));
        bindings.reserve(4096, Identifier.parse("example:other"), 4352);
        assertNull(bindings.resolve("example", 4096, slot -> false));
    }
}
