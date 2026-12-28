package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.client.renderer.RenderSections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClientSectionTest {
    @Test void rayGridRequiresClassicSections() {
        assertFalse(RenderSections.fixedRayGrid("opengl","grid"));
        assertFalse(RenderSections.fixedRayGrid("vulkan","off"));
        assertTrue(RenderSections.fixedRayGrid("vulkan","grid"));
        assertTrue(RenderSections.fixedRayGrid("Auto"," CINEMATIC "));
    }

    @Test void absoluteOriginsAndClippedNeighbors() {
        for (var range : new HeightRange[]{new HeightRange(-64,384),new HeightRange(0,256),new HeightRange(16,512)}) {
            var view = new RenderSections(range);
            for (int i=0;i<range.sectionCount();i++)
                assertEquals(range.getSectionYFromSectionIndex(i)*16,view.origin(i*16));
            for (int y=range.minY()-2;y<=range.endY()+1;y++) {
                int first = view.first(y-1)>>4, last = view.last(y+1)>>4;
                assertTrue(first>=0 && last<range.sectionCount());
                for (int i=0;i<range.sectionCount();i++) {
                    int origin = view.origin(i*16);
                    assertEquals(origin<=y+1 && origin+15>=y-1,i>=first && i<=last);
                }
            }
        }
    }
}
