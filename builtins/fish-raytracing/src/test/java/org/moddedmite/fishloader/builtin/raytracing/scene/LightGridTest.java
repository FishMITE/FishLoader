package org.moddedmite.fishloader.builtin.raytracing.scene;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LightGridTest {
    private static final VoxelWindow.Sink DISCARD = (x,y,z,w) -> {};

    @Test void negativeBoundaryRebuildUnloadAndSlotReuse() {
        var window = new VoxelWindow(true, true);
        var center = new SectionKey(-1, 4, -1);
        VoxelWindow.Reader reader = (key, page) -> {
            if (center.equals(key)) page.emit(15, 2, 15, 3, 13, LightGrid.TORCH);
            return true;
        };
        window.update(center, reader, DISCARD, 512, Long.MAX_VALUE);
        int[] first = window.lightGrid();
        int index = LightGrid.cell(0, 8, 0) * LightGrid.CAPACITY;
        int light = first[index];
        assertEquals(-1, (light & 63) - 16);
        assertEquals(2, (light >> 6 & 63) - 16);
        assertEquals(-1, (light >> 12 & 63) - 16);
        assertEquals(3, light >> 18 & 7);
        assertEquals(13, light >> 21 & 15);
        assertEquals(LightGrid.TORCH, light >>> 25);
        assertSame(first, window.lightGrid());
        window.changed(-1, -1, 1 << 4, true);
        window.update(center, reader, DISCARD, 1, Long.MAX_VALUE);
        assertSame(first, window.lightGrid());
        window.changed(-1, -1, 1 << 4, true);
        window.update(center, (k, p) -> false, DISCARD, 1, Long.MAX_VALUE);
        assertEquals(0, window.lightGrid()[index]);
        assertEquals(light, first[index]);
        window.changed(-1, -1, 1 << 4, true);
        window.update(center, reader, DISCARD, 1, Long.MAX_VALUE);
        assertEquals(light, window.lightGrid()[index]);
        window.update(new SectionKey(7,4,-1), reader, DISCARD, 0, 0);
        assertEquals(0, window.lightGrid()[index]);
    }

    @Test void coalesceLavaAndKeepMoreThanFourCandidates() {
        var window = new VoxelWindow(true, true);
        var center = new SectionKey(0, 4, 0);
        window.update(center, (key, page) -> {
            if (!key.equals(center)) return true;
            for (int i = 0; i < 4; i++) page.emit(i, 0, 0, 0, 15, LightGrid.LAVA);
            for (int i = 0; i < 8; i++) page.emit(i, 1, 1, 5, 14, LightGrid.TORCH);
            page.emit(0, 1, 2, 0, 0, LightGrid.LAMP);
            return true;
        }, DISCARD, 512, Long.MAX_VALUE);
        int[] table = window.lightGrid();
        int near = LightGrid.cell(0, 8, 0) * LightGrid.CAPACITY;
        int count = 0, lava = 0;
        for (int i = 0; i < LightGrid.CAPACITY; i++) {
            if (table[near + i] != 0) count++;
            if (table[near + i] >>> 25 == LightGrid.LAVA) lava++;
        }
        assertEquals(9, count);
        assertEquals(1, lava);
        assertEquals(0, table[LightGrid.cell(4, 8, 0) * LightGrid.CAPACITY]);
    }
}
