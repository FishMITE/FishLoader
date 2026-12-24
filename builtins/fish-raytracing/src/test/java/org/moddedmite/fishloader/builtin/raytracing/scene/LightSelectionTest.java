package org.moddedmite.fishloader.builtin.raytracing.scene;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LightSelectionTest {
    @Test void denseCellRetainsNearbyLightsAcrossSectionCrossing() {
        var window = new VoxelWindow(true, true);
        var center = new SectionKey(0, 4, 0);
        VoxelWindow.Reader reader = (key, page) -> {
            if (key.equals(center)) {
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
                    page.emit(x, y, 7, 5, 14, LightGrid.TORCH);
                page.emit(3, 3, 3, 0, 15, LightGrid.GLOW);
            }
            return true;
        };
        window.update(center, reader, (x,y,z,w) -> {}, 512, Long.MAX_VALUE);
        var cells = window.lightGrid();
        int i = LightGrid.cell(0, 8, 0) * LightGrid.CAPACITY;
        assertEquals(LightGrid.GLOW, cells[i] >>> 25);
        assertEquals(LightGrid.TORCH, cells[i + LightGrid.CAPACITY - 1] >>> 25);
        window.update(new SectionKey(1, 4, 0), reader, (x,y,z,w) -> {}, 512, Long.MAX_VALUE);
        assertArrayEquals(cells, window.lightGrid());
    }

    @Test void lavaSampleFollowsSurfaceAndResetsOnReuse() {
        var page = new VoxelPage(true);
        page.emit(0, 0, 0, 0, 15, LightGrid.LAVA);
        page.emit(1, 3, 1, 0, 15, LightGrid.LAVA);
        page.emit(0, 3, 0, 0, 15, LightGrid.LAVA);
        assertEquals(1, page.emitterCount);
        assertEquals(0x311, page.emitters[0] & 4095);
        page.clear();
        page.emit(0, 0, 0, 0, 15, LightGrid.LAVA);
        assertEquals(1, page.emitterCount);
        assertEquals(0, page.emitters[0] & 4095);
    }
}
