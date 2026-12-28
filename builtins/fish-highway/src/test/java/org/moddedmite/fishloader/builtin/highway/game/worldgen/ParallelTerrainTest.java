package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenBaseline.*;

class ParallelTerrainTest {
    static final ProtoChunk.Tags<Void> NO_TAGS = new ProtoChunk.Tags<>() {
        public Void copy(Void tag) { throw new AssertionError(); }
        public Pos position(Void tag) { throw new AssertionError(); }
    };

    @Test void productionBindingRestrictsCallbacksAndReplaysIntegerPalette(@TempDir Path data) throws IOException {
        var fixture = fixture(data);
        var id = BiomeSourceBindingTest.DIM;
        try (var session = fixture.loader.session(SEED,WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(fixture.packs(),WorldgenBaseline::generator);
            // The general material rule is allowed in the controlled benchmark only.
            assertTrue(generator(loaded).prefetchWork(id,STATES).isEmpty());
            var file = data.resolve("test/worldgen/noise_settings/demo.json");
            var settings = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
            settings.remove("material_rule");
            fixture.put("test/worldgen/noise_settings/demo",settings.toString());
            var source = generator(session.load(fixture.packs(),WorldgenBaseline::generator));
            assertTrue(source.prefetchWork(id,STATES.reversed()).isEmpty());
            assertTrue(source.prefetchWork(Identifier.parse("test:other"),STATES).isEmpty());
            var work = source.prefetchWork(id,STATES).orElseThrow();
            var c = new Chunk(-1,0);
            var terrain = work.compute(c,() -> {});
            var replay = ProtoChunk.generate(source,SEED,c.x(),c.z(),STATES,NO_TAGS,Optional.of(terrain));
            assertTrue(source.lastGeneration().isEmpty());
            var sync = ProtoChunk.generate(source,c.x(),c.z(),STATES);
            assertEquals(digest(c,sync).sha256(),digest(c,replay).sha256());
        }
    }

    @Test void shuffledRidgeMatchesM4WithOneTwoAndFourWorkers(@TempDir Path data) throws IOException {
        var fixture = fixture(data);
        try (var session = fixture.loader.session(SEED,WorldgenRandom.Algorithm.LEGACY)) {
            var loaded = session.load(fixture.packs(),WorldgenBaseline::generator);
            var generator = generator(loaded);
            var dimension = BiomeSourceBindingTest.DIM;
            var work = new TerrainWork<>(dimension,loaded.snapshot().pipelineInput(dimension),STATES,PALETTE,-64);
            var columns = new ArrayList<Chunk>();
            for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) columns.add(new Chunk(x,z));
            var expected = new HashMap<Chunk,String>();
            for (var c : columns) {
                var proto = ProtoChunk.generate(generator,c.x(),c.z(),STATES);
                expected.put(c,digest(c,proto).sha256());
            }
            for (int workers : List.of(1,2,4)) {
                Collections.shuffle(columns,new Random(SEED+workers));
                var input = new TerrainScheduler.Binding(work,8L<<20,1L<<20);
                var limits = new TerrainScheduler.Limits(workers,9,9,9,81L<<20,20);
                var grid = new WorldgenDigest();
                try (var scheduler = new TerrainScheduler(limits)) {
                    for (int i=0;i<columns.size();i+=9) {
                        var batch = columns.subList(i,i+9);
                        for (var c : batch) scheduler.request(input,c).orElseThrow();
                        long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
                        while (scheduler.stats().ready()!=batch.size()) {
                            if (System.nanoTime()-deadline>=0) fail("Missing batch "+scheduler.stats());
                            LockSupport.parkNanos(100_000);
                        }
                        for (var c : batch.reversed()) {
                            var terrain = scheduler.claim(input,c).orElseThrow();
                            var proto = ProtoChunk.generate(generator,SEED,c.x(),c.z(),STATES,NO_TAGS,Optional.of(terrain));
                            String hash = digest(c,proto).sha256();
                            assertEquals(expected.get(c),hash,workers+" workers at "+c);
                            grid.put(c.x()+"/"+c.z(),hash);
                        }
                        assertEquals(0,scheduler.stats().reservedBytes());
                        assertEquals(0,scheduler.stats().slots());
                    }
                    assertEquals(81,scheduler.stats().claimed());
                    assertEquals(M4_DIGEST,grid.sha256(),workers+" workers");
                }
            }
        }
    }
}
