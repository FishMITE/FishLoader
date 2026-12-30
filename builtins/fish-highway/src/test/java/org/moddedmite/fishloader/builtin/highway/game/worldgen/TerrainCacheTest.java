package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainCache;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.placement.BoundPlacement;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;
import static org.junit.jupiter.api.Assertions.*;

class TerrainCacheTest {
    static final Chunk TARGET = new Chunk(-1,-1);
    static final HeightRange HEIGHTS = new HeightRange(-64,384);
    final TerrainCache<String> cache = new TerrainCache<>();
    final AtomicInteger samples = new AtomicInteger();
    final Aquifer.Sample water = new Aquifer.Sample(Aquifer.State.WATER,true);
    final Aquifer.Sample air = new Aquifer.Sample(Aquifer.State.AIR,false);

    WorldgenPipeline<String,String> pipeline(MemoryRegion<String> region, NoiseBiomeResolver<String> source,
                                              List<FeatureSorter.Step<String,String>> steps) {
        var builder = new ChunkTerrainBuilder<String>((x,y,z) -> 0f,
                (x,y,z,d) -> {
                    samples.incrementAndGet();
                    return y == -1 ? water : y < -1 ? Aquifer.SOLID : air;
                }, BiomeSourceBindingTest.PALETTE,(x,y,z) -> "plain", c -> null);
        return new WorldgenPipeline<>(42,region,source,builder,(x,z)->List.of(),List.of(),new FeatureSorter<>(steps), 0);
    }

    WorldgenDigest generate(Chunk target, boolean replace) {
        return generate(target,replace,cache);
    }

    WorldgenDigest generate(Chunk target, boolean replace, TerrainCache<String> cache) {
        var region = new MemoryRegion<>(HEIGHTS,target.x(),target.z(),2,2,BiomeSourceBindingTest.STATES);
        var cover = new BoundPlacement<String>((window,random,p) -> {
            window.set(p.x(),-1,p.z(),"rock");
            return true;
        },List.of());
        var pipeline = pipeline(region,(x,y,z) -> "plain", replace ?
                List.of(new FeatureSorter.Step<>("plain",0,List.of(cover))) : List.of());
        pipeline.finishTarget(target,cache);
        var result = pipeline.terrain(target).orElseThrow();
        assertEquals(replace ? 255 : 256,result.updates().size());
        var digest = new WorldgenDigest();
        for (int i=0;i<256;i++) {
            int x=target.x()*16+i%16, z=target.z()*16+i/16;
            digest.put("layer/"+i,region.get(x,-1,z));
            digest.put("height/"+i,Integer.toString(result.surface().getFirstAvailable(x,z)));
        }
        for (var update : result.updates()) {
            assertEquals("water",region.get(update.x(),update.y(),update.z()));
            digest.put("update/"+update,"water");
        }
        return digest;
    }

    @Test void negativeHeightAndDeferredUpdatesUseLocalCoordinates() {
        var states = BiomeSourceBindingTest.STATES;
        var work = new MemoryRegion<>(HEIGHTS,-1,-1,2,2,states);
        var prepared = pipeline(work,(x,y,z) -> "plain",List.of()).prepareTerrain(TARGET,"test:demo",cache);
        var recorder = new WorldgenPipelineTest.Recorder();
        prepared.write(TARGET,HEIGHTS,states,recorder);
        assertEquals("rock 0 -64 0",recorder.events.getFirst());
        assertEquals("water 15 -1 15",recorder.events.get(64*256-1));
        assertEquals(65*256,recorder.events.size());
        for (int i=0;i<256;i++)
            assertEquals("update "+(i%16)+" -1 "+(i/16),recorder.events.get(64*256+i));
    }

    @Test void byteBudgetAndAccessOrder() {
        assertThrows(IllegalArgumentException.class,() -> new TerrainCache<>(1,-1));
        var expected = generate(TARGET,false).sha256();
        long cost = cache.estimatedBytes();
        assertTrue(cost > 256L*384*8);
        for (var small : List.of(new TerrainCache<String>(49,cost-1),new TerrainCache<String>(0,cost))) {
            assertEquals(expected,generate(TARGET,false,small).sha256());
            assertEquals(0,small.size());
            assertEquals(0,small.estimatedBytes());
        }
        var bounded = new TerrainCache<String>(49,2*cost);
        var other = new Chunk(1,0);
        generate(TARGET,false,bounded);
        generate(other,false,bounded);
        assertEquals(2*cost,bounded.estimatedBytes());
        generate(TARGET,false,bounded);
        generate(new Chunk(2,0),false,bounded);
        assertEquals(2,bounded.size());
        assertEquals(2*cost,bounded.estimatedBytes());
        int count = samples.get();
        assertEquals(expected,generate(TARGET,false,bounded).sha256());
        assertEquals(count,samples.get());
        generate(other,false,bounded);
        assertTrue(samples.get()>count);
    }

    @Test void coldWarmEvictionAndFinalState() {
        var first = generate(TARGET,false);
        int count = samples.get();
        assertEquals(first.sha256(),generate(TARGET,false).sha256());
        assertEquals(count,samples.get());
        for (int i=0;i<49;i++) generate(new Chunk(i,0),false);
        assertEquals(49,cache.size());
        count = samples.get();
        assertEquals(first.sha256(),generate(TARGET,false).sha256());
        assertTrue(samples.get()>count);
        generate(TARGET,true);
        assertEquals(first.sha256(),generate(TARGET,false).sha256());
    }
}
