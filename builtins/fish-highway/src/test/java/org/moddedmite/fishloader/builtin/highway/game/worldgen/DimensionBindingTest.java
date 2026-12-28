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

    @Test void offlineAndNamedDimensionsShareTheLegacyIdSpace() throws IOException {
        var file = save.resolve("fish-dimensions.tsv");
        DimensionManifest.plan(save,Map.of("test:legacy",layout),Set.of(),s -> s).commit();
        var marker = Files.writeString(Files.createDirectory(save.resolve("DIM2")).resolve("keep"),"original");
        var before = Files.readString(file);
        var catalog = DimensionManifest.load(save,Set.of(),s -> s);
        var offline = catalog.reconcile(Map.of(),Map.of());
        assertTrue(offline.ids().isEmpty());
        assertEquals(2,offline.entries().get("test:legacy").id());
        offline.commit();
        assertEquals(before,Files.readString(file));

        var moon = "test:space/moon";
        var plan = catalog.reconcile(Map.of(moon,layout),Map.of(moon,layout.configDigest()));
        assertEquals(Map.of(moon,3),plan.ids());
        var dir = plan.entries().get(moon).directory(save,moon);
        assertEquals(save.resolve("dimensions/test/space/moon"),dir);
        plan.commit();
        assertTrue(Files.readString(file).startsWith("fish-dimensions-v4\n"));
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("marker"),"saved");
        var restored = DimensionManifest.load(save,Set.of(),s -> s);
        var legacyOnly = restored.reconcile(Map.of("test:legacy",layout),Map.of());
        assertEquals(Map.of("test:legacy",2),legacyOnly.ids());
        assertEquals(layout.configDigest(),legacyOnly.entries().get(moon).snapshot());
        assertEquals(save.resolve("DIM2"),legacyOnly.entries().get("test:legacy").directory(save,"test:legacy"));
        legacyOnly.commit();
        var both = restored.reconcile(Map.of("test:legacy",layout,moon,layout),Map.of());
        assertEquals(Map.of("test:legacy",2,moon,3),both.ids());
        assertEquals("original",Files.readString(marker));
        assertEquals("saved",Files.readString(dir.resolve("marker")));
        assertThrows(IOException.class,() -> DimensionManifest.load(save,Set.of(3),s -> s));
        assertThrows(IOException.class,() -> restored.reconcile(Map.of(moon+"/region",layout),Map.of()));
        Files.writeString(file,Files.readString(file).replace("named","legacy"));
        assertThrows(IOException.class,() -> DimensionManifest.load(save,Set.of(),s -> s));
    }

    @Test void namedDirectoriesRejectTraversalLinksAndOrphans() throws IOException {
        var catalog = DimensionManifest.load(save,Set.of(),s -> s);
        for (var key : List.of("test:/root","test:../escape","test:a/./b","..:moon","test:moon//other"))
            assertThrows(IOException.class,() -> catalog.reconcile(Map.of(key,layout),Map.of()));
        var ns = Files.createDirectories(save.resolve("dimensions/test"));
        Files.createDirectory(ns.resolve("orphan"));
        Files.createSymbolicLink(ns.resolve("link"),save);
        for (var key : List.of("test:orphan","test:link/moon"))
            assertThrows(IOException.class,() -> catalog.reconcile(Map.of(key,layout),Map.of()));
        assertFalse(Files.exists(save.resolve("fish-dimensions.tsv")));
    }

    @Test void optInKeepsExactGenerationTuplesAndRejectsMigrations() throws IOException {
        var key = "test:a";
        DimensionManifest.plan(save,Map.of(key,layout),Set.of(),s -> s).commit();
        var catalog = DimensionManifest.load(save,Set.of(),s -> s);
        var next = new DimensionManifest.Layout(heights,heights,384,true,false,64,"test:noise",2,3,"b".repeat(64));
        assertThrows(IOException.class,() -> catalog.reconcile(Map.of(key,next),Map.of()));
        var plan = catalog.reconcile(Map.of(key,next),Map.of(),Set.of(key));
        assertTrue(plan.entries().get(key).accepts(layout.identity()));
        assertFalse(plan.entries().get(key).accepts(new DimensionManifest.Generation(2,3,layout.configDigest())));
        plan.commit();
        var restored = DimensionManifest.load(save,Set.of(),s -> s);
        var entry = restored.entries().get(key);
        assertEquals(List.of(layout.identity()),entry.history());
        assertEquals(next,entry.layout());
        assertEquals(save.resolve("DIM2"),entry.directory(save,key));
        var before = Files.readString(save.resolve("fish-dimensions.tsv"));
        assertTrue(before.startsWith("fish-dimensions-v5"));
        restored.reconcile(Map.of(),Map.of()).commit();
        var shorter = new HeightRange(0,256);
        for (var invalid : List.of(layout,
                new DimensionManifest.Layout(heights,heights,384,false,false,64,"test:noise",2,3,next.configDigest()),
                new DimensionManifest.Layout(heights,heights,384,true,false,64,"test:flat",2,3,next.configDigest()),
                new DimensionManifest.Layout(heights,shorter,384,true,false,64,"test:noise",2,3,next.configDigest()),
                new DimensionManifest.Layout(shorter,shorter,256,true,false,64,"test:noise",2,3,next.configDigest()))) {
            assertThrows(IOException.class,() -> restored.reconcile(Map.of(key,invalid),Map.of(),Set.of(key)));
        }
        assertEquals(before,Files.readString(save.resolve("fish-dimensions.tsv")));
    }
}
