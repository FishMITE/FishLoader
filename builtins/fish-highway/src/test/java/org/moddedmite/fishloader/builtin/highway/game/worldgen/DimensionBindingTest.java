package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;
import static org.junit.jupiter.api.Assertions.*;

class DimensionBindingTest {
    @TempDir Path save;
    private final HeightRange heights = new HeightRange(-64,384);
    private final DimensionManifest.Layout layout = new DimensionManifest.Layout(heights,heights,
            384,true,false,64,"test:noise",1,1,"a".repeat(64));

    @Test void planAndRefuseConflicts() throws IOException {
        var file = save.resolve("fish-dimensions.tsv");
        var layouts = Map.of("test:a",layout,"test:b",layout);
        var plan = DimensionManifest.plan(save,layouts,Set.of(),s->s);
        assertEquals(Map.of("test:a",2,"test:b",3),plan.ids());
        assertFalse(Files.exists(file));
        plan.commit();
        String saved = Files.readString(file);
        assertTrue(saved.startsWith("fish-dimensions-v3\n2\ttest:a\t-64\t384"));
        assertThrows(IOException.class,plan::commit);
        assertThrows(IOException.class,() -> DimensionManifest.plan(save,Map.of("test:a",layout),Set.of(),s->s));
        assertThrows(IOException.class,() -> DimensionManifest.plan(save,layouts,Set.of(2),s->s));
        var changed = new DimensionManifest.Layout(heights,heights,384,true,false,64,"test:noise",2,1,"a".repeat(64));
        assertThrows(IOException.class,() -> DimensionManifest.plan(save,Map.of("test:a",changed,"test:b",layout),Set.of(),s->s));
        DimensionManifest.plan(save,layouts,Set.of(),s->s).commit();
        assertEquals(saved,Files.readString(file));
        Files.writeString(file,"fish-dimensions-v2\n");
        assertThrows(IOException.class,() -> DimensionManifest.plan(save,layouts,Set.of(),s->s));
        assertEquals("fish-dimensions-v2\n",Files.readString(file));
    }

    @Test void rejectInvalidRangeBeforePlanning() {
        assertThrows(IllegalArgumentException.class,() -> new DimensionManifest.Layout(heights,new HeightRange(-80,16),
                384,true,false,64,"test:noise",1,1,"a".repeat(64)));
    }
}
