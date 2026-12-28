package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import java.util.*;
import org.junit.jupiter.api.Test;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkPyramid.*;
import static org.junit.jupiter.api.Assertions.*;
import static net.minecraft.world.level.chunk.status.ChunkPyramid.*;
import static net.minecraft.world.level.chunk.status.ChunkStatus.*;

class ChunkPyramidTest {
    @Test void reopenSkipsTerrainDecorationAndSpawning() {
        var log = new ArrayList<String>();
        var backend = new ChunkStatusTasks<String>() {
            public void loadStructureStarts(String c) { log.add("starts"); }
            public void dropNoiseBiomes(String c) { log.add("drop"); }
            public void initializeLight(String c) { log.add("init"); }
            public void light(String c) { log.add("light"); }
            public void generateSpawn(String c) { log.add("spawn"); }
            public void full(String c) { log.add("full"); }
        };
        var fresh = backend.run(Optional.empty(),() -> {
            log.add("generate");
            return "decorated";
        });
        assertEquals(List.of("generate","init","light","spawn","full"),log);
        log.clear();
        assertSame(fresh,backend.run(Optional.of(fresh),() -> fail("Regenerated saved chunk")));
        assertEquals(List.of("starts","drop","init","light","full"),log);
        log.clear();
        assertThrows(IllegalStateException.class,() -> backend.run(Optional.empty(),() -> {
            throw new IllegalStateException("Decoration failed");
        }));
        assertTrue(log.isEmpty());
    }

    @Test void generationAndLoading() {
        var generation = new ArrayList<ChunkStep>();
        GENERATION_PYRAMID.advance(null,FULL,generation::add);
        var loading = new ArrayList<ChunkStep>();
        LOADING_PYRAMID.advance(null,FULL,loading::add);
        for (var steps : List.of(generation,loading)) {
            assertEquals(List.of(ChunkStatus.values()),steps.stream().map(ChunkStep::status).toList());
            for (var step : steps) {
                var dependencies = switch (step.status()) {
                    case STRUCTURE_REFERENCES, TERRAIN -> Map.of(STRUCTURE_STARTS,8);
                    case NOISE_BIOMES -> Map.of(EMPTY,8);
                    case BIOMES -> Map.of(NOISE_BIOMES,1);
                    case FEATURES -> Map.of(STRUCTURE_STARTS,8,TERRAIN,1);
                    case LIGHT -> Map.of(INITIALIZE_LIGHT,1);
                    case SPAWN -> Map.of(FEATURES,1);
                    default -> Map.of();
                };
                assertEquals(steps==loading && step.status()!=LIGHT ? Map.of() : dependencies,step.requirements());
                int radius = steps==loading ? -1 : switch (step.status()) {
                    case TERRAIN -> 0;
                    case FEATURES -> 1;
                    default -> -1;
                };
                assertEquals(radius,step.blockStateWriteRadius());
            }
        }
        assertEquals(List.of(Task.passThrough,Task.generateStructureStarts,Task.generateStructureReferences,
                Task.generateNoiseBiomes,Task.upscaleBiomes,Task.buildTerrain,Task.generateFeatures,
                Task.initializeLight,Task.light,Task.generateSpawn,Task.full),generation.stream().map(ChunkStep::task).toList());
        assertEquals(List.of(Task.passThrough,Task.loadStructureStarts,Task.passThrough,Task.passThrough,
                Task.passThrough,Task.passThrough,Task.dropNoiseBiomes,Task.initializeLight,Task.light,
                Task.passThrough,Task.full),loading.stream().map(ChunkStep::task).toList());
        LOADING_PYRAMID.advance(FULL,FULL,step -> fail("Replayed "+step));
    }
}
