package org.moddedmite.fishloader.builtin.highway.game.serialization.palette;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaletteTest {
    @Test
    void roundTripsEveryBitWidthAndPartialWord() {
        for (int count : new int[]{1, 2, 3, 5, 9, 17, 33, 65, 129, 257, 513, 1025, 2049, 4096}) {
            var storage = new SimpleBitStorage(count, null);
            for (int i = 0; i < 4096; i++) storage.set(i, count - 1);
            for (int i = 0; i < 4096; i++) storage.set(i, i % count);
            var copy = new SimpleBitStorage(count, storage.getRaw().clone());
            for (int i = 0; i < 4096; i++) assertEquals(i % count, copy.get(i));
        }
    }

    @Test
    void preservesAllTwelveBitsInBothNibblePositions() {
        int[] slots = java.util.stream.IntStream.range(0, 4096).toArray();
        var storage = new SimpleBitStorage(4096, null);
        for (int i : slots) storage.set(i, i);
        var blocks = Palette.unpack(slots, storage.getRaw());
        assertEquals((byte) 255, blocks.low()[255]);
        assertEquals((byte) 0x11, blocks.high()[128]);
        assertEquals((byte) 0xff, blocks.high()[2047]);
        var palette = Palette.pack(blocks.low(), blocks.high(), Integer::toString);
        for (int i : slots) assertEquals(Integer.toString(i), palette.names().get(palette.indices().get(i)));
    }

    @Test
    void mergesAliasesAndOmitsSingleValueStorage() {
        byte[] low = new byte[4096];
        low[3] = 4;
        var palette = Palette.pack(low, null, slot -> "test:stone");
        assertEquals(1, palette.names().size());
        assertEquals(0, palette.indices().getRaw().length);
        assertNull(Palette.unpack(new int[]{1}, new int[0]).high());
    }

    @Test
    void rejectsMalformedData() {
        assertThrows(IllegalArgumentException.class, () -> new SimpleBitStorage(0, null));
        assertThrows(IllegalArgumentException.class, () -> new SimpleBitStorage(4097, null));
        assertThrows(IllegalArgumentException.class, () -> new SimpleBitStorage(2, new int[127]));
        int[] words = new int[410];
        words[409] = 1 << 18;
        assertThrows(IllegalArgumentException.class, () -> new SimpleBitStorage(5, words));
        words[409] = 7;
        assertThrows(IllegalArgumentException.class, () -> Palette.unpack(new int[5], words));
        assertThrows(IllegalArgumentException.class, () -> Palette.unpack(new int[]{4096}, new int[0]));
    }
}
