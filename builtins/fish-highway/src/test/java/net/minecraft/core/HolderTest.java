package net.minecraft.core;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HolderTest {
    private static final ResourceKey<Registry<String>> TYPE = ResourceKey.createRegistryKey(Identifier.parse("test:item"));
    private static final ResourceKey<Registry<String>> OTHER = ResourceKey.createRegistryKey(Identifier.parse("test:block"));
    private static final Identifier NAME = Identifier.parse("test:copper");
    private static final TagKey<String> COPPER = TagKey.create(TYPE, NAME);
    private static final TagKey<String> METALS = TagKey.create(TYPE, Identifier.parse("test:metals"));

    @Test
    void referencesUseIdentityAndRespectMissingSlots() {
        var registry = new MappedRegistry<>(TYPE) {
            protected int idForRegistration(String value) { return 70000; }
        };
        var key = ResourceKey.create(TYPE, NAME);
        var value = Registry.register(registry, key, new String("copper"));
        var ref = registry.getHolderOrThrow(key);
        assertSame(ref, registry.getHolder(NAME).orElseThrow());
        assertSame(ref, registry.getHolder(70000).orElseThrow());
        assertSame(ref, registry.wrapAsHolder(value));
        assertSame(value, ref.value());
        assertTrue(ref.is(NAME));
        assertTrue(ref.is(key));
        assertTrue(registry.getHolder(0).isEmpty());
        assertTrue(registry.getHolder(ResourceKey.create(OTHER, NAME)).isEmpty());
        var direct = registry.wrapAsHolder(new String("copper"));
        assertEquals(Holder.Kind.DIRECT, direct.kind());
        assertFalse(direct.is(COPPER));
        assertTrue(direct.unwrapKey().isEmpty());
        assertEquals(List.of(ref, direct), HolderSet.direct(ref, direct).contents());
    }

    @Test
    void bothDirectionsAgreeAndEmptyDiffersFromMissing() {
        var registry = new MappedRegistry<>(TYPE);
        var first = registry.wrapAsHolder(Registry.register(registry, NAME, "a"));
        Registry.register(registry, "test:second", "b");
        var a = registry.getHolder(0).orElseThrow();
        var b = registry.getHolder(1).orElseThrow();
        var empty = TagKey.create(TYPE, Identifier.parse("test:empty"));
        registry.freeze();
        registry.bindTags(Map.of(COPPER, List.of(b, a, b), METALS, List.of(a), empty, List.of()));
        var named = registry.getTag(TagKey.create(TYPE, NAME)).orElseThrow();
        assertEquals(List.of(b, a), named.contents());
        assertTrue(named.contains(first));
        assertTrue(a.is(COPPER));
        assertFalse(b.is(METALS));
        assertEquals(Set.of(COPPER, METALS), Set.copyOf(a.tags().toList()));
        assertEquals(0, registry.getTag(empty).orElseThrow().size());
        var other = TagKey.create(OTHER, NAME);
        assertTrue(COPPER.cast(OTHER).isEmpty());
        assertFalse(a.is(other));
        assertTrue(registry.getTag(other).isEmpty());
        assertFalse(registry.getTagOrEmpty(other).iterator().hasNext());
        assertThrows(UnsupportedOperationException.class, named.contents()::clear);
        assertThrows(UnsupportedOperationException.class, registry.getTagNames()::clear);
        assertThrows(IllegalStateException.class, () -> registry.bindTags(Map.of()));
    }

    @Test
    void invalidBindingDoesNotPublishAndInstancesStayIsolated() {
        var left = new MappedRegistry<>(TYPE);
        var right = new MappedRegistry<>(TYPE);
        Registry.register(left, NAME, "same");
        Registry.register(right, NAME, "same");
        var a = left.getHolder(0).orElseThrow();
        var b = right.getHolder(0).orElseThrow();
        assertThrows(IllegalStateException.class, () -> left.bindTags(Map.of()));
        left.freeze();
        right.freeze();
        right.bindTags(Map.of(COPPER, List.of(b)));
        assertThrows(IllegalArgumentException.class, () -> left.bindTags(Map.of(COPPER, List.of(a, b))));
        assertThrows(IllegalArgumentException.class, () -> left.bindTags(Map.of(TagKey.create(OTHER, NAME), List.of(a))));
        assertThrows(IllegalStateException.class, () -> a.is(COPPER));
        assertThrows(IllegalStateException.class, () -> left.getTag(COPPER));
        left.bindTags(Map.of(COPPER, List.of(a)));
        assertFalse(left.getTag(COPPER).orElseThrow().contains(b));
    }
}
