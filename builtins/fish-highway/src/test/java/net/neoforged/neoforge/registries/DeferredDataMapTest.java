package net.neoforged.neoforge.registries;

import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeferredDataMapTest {
    @Test
    void deferredHolderReadsCurrentBinding() {
        ResourceKey<Registry<String>> magic = ResourceKey.createRegistryKey(Identifier.parse("example:magic"));
        var cost = DataMapType.builder(Identifier.parse("example:cost"), magic, Codec.INT).build();
        var fire = ResourceKey.create(magic, Identifier.parse("example:fire"));
        var registry = new MappedRegistry<String>(magic) {
            void publish(int value) { bindDataMap(cost, Map.of(fire, value)); }
        };
        var absent = DeferredHolder.create(magic, fire);
        assertThrows(IllegalStateException.class, absent::get);
        var holder = new DeferredHolder<String, String>(magic, fire) {
            @Override public Registry<String> unwrapLookup() { return registry; }
        };
        assertThrows(NullPointerException.class, holder::get);
        assertNull(holder.getData(cost));
        Registry.register(registry, fire, "fire");
        assertSame(registry.getOrThrow(fire), holder.getDelegate());
        assertSame("fire", holder.get());
        registry.freeze();
        assertNull(holder.getData(cost));
        registry.publish(3);
        var first = registry.getDataMap(cost);
        assertEquals(3, holder.getData(cost));
        registry.publish(5);
        assertEquals(5, holder.getData(cost));
        assertEquals(3, first.get(fire));
    }
}
