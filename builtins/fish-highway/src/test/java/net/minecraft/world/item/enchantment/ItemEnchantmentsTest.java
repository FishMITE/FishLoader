package net.minecraft.world.item.enchantment;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class ItemEnchantmentsTest {
    private final Identifier id = Identifier.parse("absent:test");

    @Test void unknownKeysSurviveDiskAndWire() throws IOException {
        var value = ItemEnchantments.EMPTY.with(id, 4);
        var bytes = new ByteArrayOutputStream();
        var out = StreamCodec.IO.writing(new DataOutputStream(bytes));
        ItemEnchantments.STREAM_CODEC.encode(out, value);
        var in = StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(value, ItemEnchantments.STREAM_CODEC.decode(in));
        var json = ItemEnchantments.CODEC.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        assertEquals(value, ItemEnchantments.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertEquals(ItemEnchantments.EMPTY, value.with(id, 0));
        assertThrows(UnsupportedOperationException.class, () -> value.levels().clear());
    }

    @Test void rejectInvalidLevelsAndDuplicates() throws IOException {
        for (int level : new int[]{-1, 0, 32768}) {
            var invalid = JsonParser.parseString("{\"absent:test\":" + level + "}");
            assertTrue(ItemEnchantments.CODEC.parse(JsonOps.INSTANCE, invalid).isError());
        }
        var bytes = new ByteArrayOutputStream();
        var out = StreamCodec.IO.writing(new DataOutputStream(bytes));
        out.output().writeByte(2);
        for (int i = 0; i < 2; i++) {
            Identifier.IO_CODEC.encode(out, id);
            out.output().writeByte(1);
        }
        var in = StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertThrows(java.io.UncheckedIOException.class, () -> ItemEnchantments.STREAM_CODEC.decode(in));
    }
}
