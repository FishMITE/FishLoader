package net.minecraft.core;

import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapFile;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataMapTest {
    private static final ResourceKey<Registry<String>> MAGIC = ResourceKey.createRegistryKey(Identifier.parse("example:magic"));
    private static final ResourceKey<Registry<String>> OTHER = ResourceKey.createRegistryKey(Identifier.parse("example:other"));
    private static final ResourceKey<String> FIRE = ResourceKey.create(MAGIC, Identifier.parse("example:fire"));
    private static final Identifier ID = Identifier.parse("example:cost");
    private static final DataMapType<String, Integer> COST = DataMapType.builder(ID, MAGIC, Codec.INT).build();
    private static final Codec<DataMapFile<Integer, String>> FILE = DataMapFile.codec(MAGIC, COST);

    @Test
    void roundTrip() {
        var json = JsonParser.parseString("""
                {"replace":true,"values":{
                  "#example:base":3,
                  "example:fire":{"value":9,"replace":true},
                  "example:ice":{"neoforge:conditions":[{"type":"neoforge:always"}],"neoforge:value":4}
                },"remove":["example:air","#example:bad"]}
                """);
        var file = FILE.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(file.replace());
        var fire = file.values().get(Either.right(FIRE)).orElseThrow().carrier();
        assertTrue(fire.replace());
        assertEquals(9, fire.value());
        assertEquals(3, file.values().size());
        assertTrue(file.removals().get(1).key().left().isPresent());
        assertEquals(json, FILE.encodeStart(JsonOps.INSTANCE, file).getOrThrow());
    }

    @Test
    void skipBeforeDecodeAndRejectInvalidTargets() {
        var file = FILE.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"values":{"example:fire":{"neoforge:conditions":[{"type":"neoforge:never"}],"value":"bad"}}}
                """)).getOrThrow();
        assertTrue(file.values().get(Either.right(FIRE)).isEmpty());
        for (String key : new String[]{"#bad ID", "bad ID", "example:A"})
            assertTrue(FILE.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"values\":{\"" + key + "\":5}}")).isError());
        // Identifier.read accepts empty paths for both element and tag references.
        var targets = FILE.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"values":{"#":5,"example:":6}}
                """)).getOrThrow().values();
        assertEquals(2, targets.size());
        assertTrue(targets.keySet().stream().anyMatch(k -> k.left().isPresent()));
        assertThrows(IllegalArgumentException.class, () -> DataMapFile.codec(OTHER, COST));
    }

    @Test
    void bindingIsLocalAndReadOnly() {
        var registry = new MappedRegistry<>(MAGIC);
        Registry.register(registry, FIRE, "fire");
        var holder = registry.getOrThrow(FIRE);
        assertNull(holder.getData(COST));
        var data = new HashMap<>(Map.of(FIRE, 3));
        assertThrows(IllegalStateException.class, () -> registry.bindDataMap(COST, data));
        registry.freeze();
        registry.bindDataMap(COST, data);
        data.clear();
        assertEquals(3, holder.getData(COST));
        assertNull(Holder.direct("fire").getData(COST));
        assertNull(holder.getData(DataMapType.builder(ID, MAGIC, Codec.STRING).build()));
        assertTrue(new MappedRegistry<>(MAGIC).getDataMap(COST).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> registry.getDataMap(COST).clear());
        assertThrows(IllegalArgumentException.class, () -> new MappedRegistry<>(OTHER).getDataMap(COST));
        assertThrows(IllegalArgumentException.class, () -> registry.bindDataMap(COST, Map.of(ResourceKey.create(MAGIC, ID), 5)));
        assertEquals(3, holder.getData(COST));
    }
}
