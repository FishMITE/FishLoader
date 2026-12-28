package org.moddedmite.fishloader.builtin.highway.game.reload;

import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.*;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import static org.junit.jupiter.api.Assertions.*;

class DataMapSyncTest {
    @Test void admission() {
        var hello = RegistryHandshake.of(DataMapSyncTest.class);
        hello.maps(Set.of("price", "cost"), Set.of("price"));
        hello.publish("test");
        assertFalse(hello.accepts(List.of(hello.signature(), "cost")));
        assertTrue(hello.accepts(List.of(hello.signature(), "price")));
    }

    @Test void roundTripAndClientDefaults() {
        var key = ResourceKey.<String>createRegistryKey(Identifier.parse("test:magic"));
        var registry = new MappedRegistry<>(key);
        var id = ResourceKey.create(key, Identifier.parse("test:fire"));
        Registry.register(registry, id, "fire");
        registry.freeze();
        var lookup = HolderLookup.Provider.create(registry);
        var type = DataMapType.builder(Identifier.parse("test:name"), key, Codec.STRING).synced(Codec.STRING, true).build();
        var other = AdvancedDataMapType.builder(Identifier.parse("test:extra"), key, Codec.STRING)
                .synced(Codec.STRING, false).clientDefaults(add -> add.accept(id, "client")).build();
        var server = new MappedRegistry.DataMaps.Batch();
        String value = "火".repeat(25000);
        server.put(registry, type, Map.of(id, value));
        var frames = new ArrayList<byte[]>();
        DataMapSync.frames(DataMapSync.encode(lookup, List.of(type), server), frames::add);
        var receiver = new DataMapSync();
        assertThrows(IllegalArgumentException.class, () -> receiver.append(frames.get(1)));
        for (var frame : frames.subList(0,frames.size()-1)) assertNull(receiver.append(frame));
        var bytes = receiver.append(frames.getLast());
        var local = new MappedRegistry.DataMaps.Batch();
        local.put(registry, type, Map.of(id, "local"));
        var decoded = DataMapSync.decode(lookup, List.of(type,other), local, bytes);
        assertEquals(value, decoded.get(type).get(id));
        assertEquals("client", decoded.get(other).get(id));
        assertEquals("local", local.get(type).get(id));
        assertThrows(IllegalArgumentException.class, () -> DataMapSync.decode(lookup, List.of(type), local, "{}".getBytes()));
    }
}
