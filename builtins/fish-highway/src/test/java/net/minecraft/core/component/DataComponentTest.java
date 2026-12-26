package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

import java.io.DataInput;
import java.io.DataOutput;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DataComponentTest {
    private static final DataComponentType<Integer> LEVEL = DataComponentType.<Integer>builder()
            .persistent(Codec.INT).build();
    private static final DataComponentType<String> OWNER = DataComponentType.<String>builder()
            .persistent(Codec.STRING).build();
    private static final DataComponentMap DEFAULTS = DataComponentMap.builder().set(LEVEL, 1).build();

    @Test
    void registrationUsesIdentityAndFreezes() {
        var registry = new MappedRegistry<DataComponentType<?>>(ResourceKey.createRegistryKey(
                Identifier.parse("minecraft:data_component_type")));
        var other = DataComponentType.<Integer>builder().persistent(Codec.INT).build();
        Registry.register(registry, "example:level", LEVEL);
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "example:level", other));
        assertThrows(IllegalArgumentException.class, () -> Registry.register(registry, "example:other", LEVEL));
        registry.freeze();
        assertThrows(IllegalStateException.class, () -> Registry.register(registry, "example:other", other));
        assertFalse(DEFAULTS.has(other));
    }

    @Test
    void codecDeclarationsAreIndependent() {
        assertThrows(IllegalStateException.class, () -> DataComponentType.builder().build());
        var wire = StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);
        var builder = DataComponentType.<Integer>builder().networkSynchronized(wire);
        var transientType = builder.build();
        var both = builder.persistent(Codec.INT).build();
        assertTrue(transientType.isTransient());
        assertSame(wire, both.streamCodec());
        assertSame(Codec.INT, both.codec());
        assertNull(LEVEL.streamCodec());
    }

    @Test
    void removalAndRestoringDefaultsNormalizeThePatch() {
        var map = new PatchedDataComponentMap(DEFAULTS);
        assertNull(map.asPatch().get(LEVEL));
        assertEquals(1, map.remove(LEVEL));
        assertEquals(Optional.empty(), map.asPatch().get(LEVEL));
        assertTrue(map.isEmpty());
        assertEquals(9, map.getOrDefault(LEVEL, 9));
        assertNull(map.set(LEVEL, 1));
        map.remove(OWNER);
        assertSame(DataComponentPatch.EMPTY, map.asPatch());
        assertThrows(NullPointerException.class, () -> map.set(LEVEL, null));
    }

    @Test
    void snapshotsCopiesAndNestedPrototypesAreIsolated() {
        var builder = DataComponentMap.builder().set(LEVEL, 2);
        var original = new PatchedDataComponentMap(builder.build());
        builder.set(LEVEL, 9);
        original.set(OWNER, "Alex");
        var copy = original.copy();
        var nested = new PatchedDataComponentMap(original);
        var patch = original.asPatch();
        original.remove(OWNER);
        copy.set(LEVEL, 4);
        assertEquals(2, original.get(LEVEL));
        assertEquals("Alex", copy.get(OWNER));
        assertEquals("Alex", nested.get(OWNER));
        assertEquals(Optional.of("Alex"), patch.get(OWNER));
        assertThrows(UnsupportedOperationException.class, () -> patch.entrySet().clear());
        assertThrows(UnsupportedOperationException.class, () -> copy.keySet().clear());
    }

    @Test
    void applyMergesAndRestoreReplaces() {
        var map = new PatchedDataComponentMap(DEFAULTS);
        DataComponentHolder holder = () -> map;
        map.set(OWNER, "Alex");
        var patch = DataComponentPatch.builder().remove(LEVEL).build();
        map.applyPatch(patch);
        assertEquals(Set.of(OWNER), map.keySet());
        assertEquals(new TypedDataComponent<>(OWNER, "Alex"), map.iterator().next());
        map.restorePatch(patch);
        assertFalse(holder.has(OWNER));
        assertEquals(patch, map.asPatch());
        map.restorePatch(DataComponentPatch.EMPTY);
        assertEquals(1, holder.get(LEVEL));
    }
}
