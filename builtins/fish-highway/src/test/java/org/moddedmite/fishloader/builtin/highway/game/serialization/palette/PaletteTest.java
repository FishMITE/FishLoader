package org.moddedmite.fishloader.builtin.highway.game.serialization.palette;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaletteTest {
    @Test
    void adaptiveSectionStorage() {
        var storage = new SectionIntStorage(0);
        assertEquals(6, storage.payloadBytes());
        for (int i = 1; i <= 1000; i++) storage.set(4095, 70000 + i);
        assertEquals(524, storage.payloadBytes());
        assertEquals(71000, storage.get(4095));
        storage.set(4095, 0);
        assertTrue(storage.uniformZero());

        int[] expected = new int[4096];
        for (int i = 0; i < expected.length; i++) storage.set(i, expected[i] = 70000 + i % 256);
        assertArrayEquals(expected, storage.snapshot());
        // The initial zero coexisted with 256 nonzero values during construction.
        assertEquals(16384, storage.payloadBytes());
        storage = SectionIntStorage.copyOf(storage.snapshot());
        assertArrayEquals(expected, storage.snapshot());
        assertEquals(5632, storage.payloadBytes());
        storage.set(17, expected[17] = Integer.MAX_VALUE);
        assertEquals(16384, storage.payloadBytes());
        assertArrayEquals(expected, storage.snapshot());
        var copy = SectionIntStorage.copyOf(expected);
        expected[17] = 0;
        assertEquals(Integer.MAX_VALUE, copy.get(17));
    }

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
