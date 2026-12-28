package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

import static org.junit.jupiter.api.Assertions.*;

class WorldgenBaselineTest {
    @Test void failedReplayReleasesRecursionGuard(@TempDir Path data) throws IOException {
        var fixture = WorldgenBaseline.fixture(data);
        try (var session = fixture.loader.session(WorldgenBaseline.SEED,WorldgenRandom.Algorithm.LEGACY)) {
            var gen = WorldgenBaseline.generator(session.load(fixture.packs(),WorldgenBaseline::generator));
            var recursive = new WorldgenPipelineTest.Recorder() {
                public void setBlockState(int x,int y,int z,String state) {
                    gen.buildTerrain(0,0,this);
                }
            };
            var error = assertThrows(IllegalStateException.class,() -> gen.buildTerrain(0,0,recursive));
            assertEquals("Recursive chunk generation",error.getMessage());
            assertTrue(gen.lastGeneration().isEmpty());
            var proto = ProtoChunk.generate(gen,0,0,WorldgenBaseline.STATES);
            assertEquals("da61c0fe7975f10bf4d88f2d8260245a4cd65ade61f0c900dc41e7fb6139f1e5",
                    WorldgenBaseline.digest(new Chunk(0,0),proto).sha256());
        }
    }

    @Test void m4ColdAndWarmColumns(@TempDir Path data) throws IOException {
        var fixture = WorldgenBaseline.fixture(data);
        var golden = Map.of(
                new Chunk(-1,-1),"9b111451d09e3c97a47f2f10aa36b558d0c47eb0e9d0587c810bd6047e244698",
                new Chunk(0,0),"da61c0fe7975f10bf4d88f2d8260245a4cd65ade61f0c900dc41e7fb6139f1e5",
                new Chunk(1,0),"66fcb7943860ffc92a80e69253eb97a5c9cae1100d031e3aba00024b77ba85e5");
        try (var session = fixture.loader.session(WorldgenBaseline.SEED,WorldgenRandom.Algorithm.LEGACY)) {
            var gen = WorldgenBaseline.generator(session.load(fixture.packs(),WorldgenBaseline::generator));
            for (int pass=0;pass<2;pass++) for (var c : golden.keySet()) {
                var proto = ProtoChunk.generate(gen,c.x(),c.z(),WorldgenBaseline.STATES);
                assertEquals(1-pass,gen.lastGeneration().orElseThrow().computedChunks());
                assertEquals(golden.get(c),WorldgenBaseline.digest(c,proto).sha256(),c.toString());
            }
        }
    }
}
