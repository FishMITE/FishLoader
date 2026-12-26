package net.minecraft.core;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegistryCodecTest {
    private static final ResourceKey<Registry<String>> TYPE = ResourceKey.createRegistryKey(Identifier.parse("test:item"));
    private static final Identifier ID = Identifier.parse("mite:copper_ingot");
    private static final TagKey<String> COPPER = TagKey.create(TYPE, Identifier.parse("mite:ingots/copper"));
    private static final TagKey<String> EMPTY = TagKey.create(TYPE, Identifier.parse("test:empty"));
    private static final JsonPrimitive TAG = new JsonPrimitive("#mite:ingots/copper");
    private static final JsonPrimitive NAME = new JsonPrimitive(ID.toString());

    private static MappedRegistry<String> items(boolean extra) {
        var items = new MappedRegistry<>(TYPE);
        Registry.register(items, ID.toString(), new String("copper"));
        if (extra) Registry.register(items, "example:copper_ingot", "extra");
        items.freeze();
        items.bindTags(Map.of(COPPER, items.keySet().stream().map(id -> items.getHolder(id).orElseThrow()).toList(),
                EMPTY, List.of()));
        return items;
    }

    @Test
    void namesBeforeBootstrap() {
        var ops = JsonOps.INSTANCE;
        assertEquals("minecraft:stone", Identifier.CODEC.parse(ops, new JsonPrimitive("stone")).getOrThrow().toString());
        assertTrue(Identifier.CODEC.parse(ops, new JsonPrimitive("INVALID")).isError());
        assertSame(ResourceKey.create(TYPE, ID), ResourceKey.codec(TYPE).parse(ops, NAME).getOrThrow());
        assertEquals(COPPER, TagKey.hashedCodec(TYPE).parse(ops, TAG).getOrThrow());
        assertTrue(TagKey.codec(TYPE).parse(ops, TAG).isError());
        for (String invalid : List.of("#", "##abc", "#test:", "abc")) {
            assertTrue(TagKey.hashedCodec(TYPE).parse(ops, new JsonPrimitive(invalid)).isError());
        }
    }

    @Test
    void referencesBelongToOneRegistryInstance() {
        var items = items(false);
        var ops = JsonOps.INSTANCE;
        var ref = items.getHolder(ID).orElseThrow();
        assertSame(ref.value(), items.byNameCodec().parse(ops, NAME).getOrThrow());
        assertTrue(items.byNameCodec().encodeStart(ops, new String("copper")).isError());
        assertSame(ref, items.holderByNameCodec().parse(ops, NAME).getOrThrow());
        assertEquals(NAME, items.holderByNameCodec().encodeStart(ops, ref).getOrThrow());
        assertTrue(items.holderByNameCodec().encodeStart(ops, Holder.direct(ref.value())).isError());
        assertTrue(items(false).holderByNameCodec().encodeStart(ops, ref).isError());
        assertSame(ref, RegistryFixedCodec.create(TYPE).parse(RegistryOps.json(items), NAME).getOrThrow());
    }

    @Test
    void namedSetsRebindAcrossSnapshots() {
        var codec = RegistryCodecs.homogeneousList(TYPE);
        var base = items(false);
        var first = RegistryOps.json(base);
        var second = RegistryOps.json(items(true));
        var set = codec.parse(first, TAG).getOrThrow();
        assertSame(base.getTag(COPPER).orElseThrow(), set);
        assertEquals(1, set.size());
        var saved = codec.encodeStart(first, set).getOrThrow();
        assertEquals(TAG, saved);
        assertEquals(2, codec.parse(second, saved).getOrThrow().size());
        assertTrue(codec.encodeStart(second, set).isError());
        assertEquals(0, codec.parse(first, new JsonPrimitive("#test:empty")).getOrThrow().size());
        assertTrue(codec.parse(first, new JsonPrimitive("#test:missing")).isError());
        assertTrue(codec.parse(JsonOps.INSTANCE, TAG).isError());
        assertTrue(codec.parse(RegistryOps.json(), NAME).isError());
        assertThrows(IllegalStateException.class, () -> RegistryOps.json(new MappedRegistry<>(TYPE)));
        assertThrows(IllegalArgumentException.class, () -> RegistryOps.json(base, base));
    }

    @Test
    void explicitListsPreserveOrderAndRejectBadMembers() {
        var codec = RegistryCodecs.homogeneousList(TYPE);
        var ops = RegistryOps.json(items(true));
        var list = JsonParser.parseString("[\"example:copper_ingot\",\"mite:copper_ingot\"]");
        var set = codec.parse(ops, list).getOrThrow();
        assertEquals("extra", set.get(0).value());
        assertEquals(list, codec.encodeStart(ops, set).getOrThrow());
        assertEquals(1, codec.parse(ops, NAME).getOrThrow().size());
        for (String bad : List.of("test:missing", "#mite:ingots/copper")) {
            var invalid = list.deepCopy().getAsJsonArray();
            invalid.set(1, new JsonPrimitive(bad));
            var result = codec.parse(ops, invalid);
            assertTrue(result.isError());
            if (bad.equals("test:missing")) assertTrue(result.error().orElseThrow().message().contains("[1]"));
        }
    }
}
