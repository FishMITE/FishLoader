package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainCache;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.spawn.SpawnCandidates;

import java.util.*;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.ticks.TickContainerAccess;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.*;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.*;
import static org.junit.jupiter.api.Assertions.*;

class WorldgenPipelineTest {
    private static final Chunk CENTER = new Chunk(0,0);
    private final MemoryRegion<String> region = new MemoryRegion<>(new HeightRange(0,16),0,0,2,2,
            List.of("air","rock","brick","plant"));
    private final AtomicInteger writes = new AtomicInteger();

    @Test void biomeFilterRequiresTopFeature() {
        var context = new PlacementContext<String>(PlacementContext.BlockInfo.fallback(), (x,y,z) -> "plain", null);
        var placer = new FeaturePlacer<>(PlacementContext.wrap(region, context));
        var feature = new BoundPlacement<String>((level, random, pos) -> true, List.of(BiomeFilter.biome()));
        var origin = new net.minecraft.core.BlockPos(0, 4, 0);
        var random = new LegacyRandomSource(1);
        context.setFeatureBiomes(Set.of("plain"));
        assertThrows(IllegalStateException.class, () -> placer.place(feature, random, origin));
        assertTrue(placer.placeWithBiomeCheck(feature, random, origin));
        context.setFeatureBiomes(Set.of("desert"));
        assertFalse(placer.placeWithBiomeCheck(feature, random, origin));
    }

    private WorldgenPipeline<String,String> session(List<BoundPlacement<String>> features) {
        return session(features,(x,y,z) -> "plain");
    }

    private WorldgenPipeline<String,String> session(List<BoundPlacement<String>> features,
            net.minecraft.world.level.biome.NoiseBiomeResolver<String> source) {
        return session(region,features,source);
    }

    private WorldgenPipeline<String,String> session(MemoryRegion<String> region,List<BoundPlacement<String>> features,
            net.minecraft.world.level.biome.NoiseBiomeResolver<String> source) {
        var template = new StructureTemplate<>(List.of(new Block<>(new Pos(0,0,0),"brick"),
                new Block<>(new Pos(1,0,0),"brick"),new Block<>(new Pos(0,0,1),"brick"),
                new Block<>(new Pos(1,0,1),"brick")),List.of());
        var entry = new StructureSet.Entry<String,String>("house",1,0,true,
                ctx -> List.of(template.piece(new Pos(15,8,15),0,false)),
                List.of((p,state) -> { writes.incrementAndGet(); return state; }));
        var base = new ChunkTerrainBuilder<String>((x,y,z) -> -0.1f,
                Aquifer.createDisabled(Aquifer.FluidPicker.global(0,-8)),
                new ChunkTerrainBuilder.Palette<>("air","air","air","rock","rock"::equals,s -> false),
                (x,y,z) -> "unused",ctx -> null);
        return new WorldgenPipeline<>(31,region,source,base,(x,z) -> List.of(),
                List.of(new StructureSet<>(StructurePlacement.dimensionOrigin(),List.of(entry))),
                new FeatureSorter<>(features.isEmpty() ? List.of() : List.of(new FeatureSorter.Step<>("plain",0,features))), 0);
    }

    static class Recorder implements ChunkAccess<String,Void> {
        final List<String> events = new ArrayList<>();
        public void setBlockState(int x,int y,int z,String state) { events.add(state+" "+x+" "+y+" "+z); }
        public void setStartForStructure(StructureStartData start) { events.add("start "+start.key()); }
        public void addStructureBounds(String key,int[] data) {
            events.add(key+" "+Arrays.toString(data));
            Arrays.fill(data,-1);
        }
        public void addReferenceForStructure(String key,int x,int z) { events.add("ref "+key+" "+x+" "+z); }
        public void markPosForPostProcessing(int x,int y,int z) { events.add("update "+x+" "+y+" "+z); }
        public void setBlockEntityNbt(Void tag) { throw new AssertionError(); }
        public void addEntity(Void tag) { throw new AssertionError(); }
        public TickContainerAccess getBlockTicks() { throw new AssertionError(); }
        public TickContainerAccess getFluidTicks() { throw new AssertionError(); }
    }

    @Test void detachedTargetPreservesStructureOrderAndCrossChunkBounds() {
        var states = List.of("air","rock","brick","plant");
        for (var target : List.of(CENTER,new Chunk(1,0))) {
            var work = new MemoryRegion<>(region.heights(),target.x(),0,2,2,states);
            var prepared = session(work,List.of(),(x,y,z) -> "plain")
                    .prepareTerrain(target,"test:demo",new TerrainCache<>());
            // Capture all M4 writes, including rock added by the structure's Beardifier.
            var expected = new ArrayList<String>();
            for (int x=0;x<16;x++) for (int z=0;z<16;z++) for (int y=0;y<16;y++) {
                var state = work.get(target.x()*16+x,y,z);
                if (!state.equals("air")) expected.add(state+" "+x+" "+y+" "+z);
            }
            assertTrue(expected.contains(target.equals(CENTER) ? "brick 15 8 15" : "brick 0 8 15"));
            if (target.equals(CENTER)) expected.add("start house");
            expected.add("house [15, 8, 15, 16, 8, 16, 15, 8, 15, 16, 8, 16]");
            expected.add("ref house 0 0");
            work.set(15+target.x(),8,15,"plant");
            var wrong = new Recorder();
            assertThrows(IllegalArgumentException.class,() ->
                    prepared.write(new Chunk(0,1),work.heights(),states,wrong));
            assertThrows(IllegalArgumentException.class,() ->
                    prepared.write(target,new HeightRange(-16,16),states,wrong));
            assertTrue(wrong.events.isEmpty());
            for (int pass=0;pass<2;pass++) {
                var recorder = new Recorder();
                prepared.write(target,work.heights(),states,recorder);
                assertEquals(expected,recorder.events);
            }
        }
    }

    @Test void structureOnlyTargetWithoutFeatureSteps() {
        var pipeline = session(List.of());
        pipeline.finishTarget(CENTER,new TerrainCache<>());
        assertEquals("brick",region.get(15,8,15));
        assertEquals(1,writes.get());
        assertEquals(1,pipeline.computedChunks());
        assertEquals(Stage.FEATURES,pipeline.status(CENTER));
        pipeline.request(List.of(CENTER),Stage.FEATURES);
        assertEquals(1,writes.get());
    }

    @Test void targetOrderAndAbortedDecorationDoNotChangeCachedBases() {
        var targets = List.of(CENTER,new Chunk(-1,-1),new Chunk(1,0),new Chunk(0,1));
        var shuffled = new ArrayList<>(targets);
        Collections.shuffle(shuffled,new Random(42));
        var expected = new HashMap<Chunk,String>();
        var cross = new BoundPlacement<String>((window,random,pos) -> {
            window.set(pos.x()+16,12,pos.z(),"plant");
            return true;
        },List.of());
        for (var order : List.of(targets,targets.reversed(),shuffled)) {
            var cache = new TerrainCache<String>();
            for (var target : order) {
                var output = new MemoryRegion<>(region.heights(),target.x(),target.z(),2,2,
                        List.of("air","rock","brick","plant"));
                var pipeline = session(output,List.of(cross),(x,y,z) -> "plain");
                pipeline.finishTarget(target,cache);
                var digest = new WorldgenDigest();
                for (int x=0;x<16;x++) for (int z=0;z<16;z++) for (int y=0;y<16;y++)
                    digest.put(x+"/"+y+"/"+z,output.get(target.x()*16+x,y,target.z()*16+z));
                String actual = digest.sha256();
                expected.putIfAbsent(target,actual);
                assertEquals(expected.get(target),actual);
            }
        }
        var cache = new TerrainCache<String>();
        var abort = new BoundPlacement<String>((window,random,pos) -> {
            window.set(pos.x()+16,12,pos.z(),"plant");
            if (pos.x()==0 && pos.z()==0) throw new IllegalStateException("abort");
            return true;
        },List.of());
        var failed = session(List.of(abort));
        assertThrows(IllegalStateException.class,() -> failed.finishTarget(CENTER,cache));
        assertEquals(Stage.TERRAIN,failed.status(CENTER));
        assertEquals("air",region.get(0,12,0));
        assertEquals("air",region.get(16,12,0));
        var retry = session(List.of(cross));
        retry.finishTarget(CENTER,cache);
        assertEquals(0,retry.computedChunks());
        assertEquals("plant",region.get(0,12,0));
    }

    @Test void isolatedOriginsOnlyCommitTarget() {
        var cross = new BoundPlacement<String>((window,random,pos) -> {
            window.set(pos.x()+16,12,pos.z(),"plant");
            assertEquals("plant",window.get(pos.x()+16,12,pos.z()));
            assertEquals("air",window.get(pos.x(),12,pos.z()));
            return true;
        },List.of());
        var pipeline = session(List.of(cross));
        pipeline.finishTarget(CENTER,new TerrainCache<>());
        assertEquals("plant",region.get(0,12,0));
        assertEquals("air",region.get(16,12,0));
        assertEquals("brick",region.get(15,8,15));
        assertThrows(IllegalStateException.class,() -> pipeline.finishTarget(CENTER,new TerrainCache<>()));
    }

    @Test void rejectsUnboundedDecoration() {
        var invalid = new BoundPlacement<String>((window,random,pos) -> {
            window.set(pos.x(),12,pos.z(),"plant");
            window.set(pos.x()+32,12,pos.z(),"plant");
            return true;
        },List.of());
        assertThrows(IndexOutOfBoundsException.class,() ->
                session(List.of(invalid)).finishTarget(CENTER,new TerrainCache<>()));
        assertEquals("air",region.get(0,12,0));
    }

    @Test void verticalJointsRequireOppositeFaces() {
        var origin = new Pos(0,0,0);
        var blocks = List.of(new Block<>(origin,"brick"));
        for (int face : List.of(4,5)) {
            var parent = new StructureTemplate<>(blocks,List.of(new Connector(origin,face,"a","b","children")));
            assertEquals(face,parent.piece(origin,3,true).connectors().getFirst().face());
            for (int other : List.of(0,4,5)) {
                var child = new StructureTemplate<>(blocks,List.of(new Connector(origin,other,"b","","")));
                var layout = new JigsawPlacement<>(Map.of("parent",parent,"child",child),
                        Map.of("children",new JigsawPlacement.Pool(List.of("child"),"")));
                var pieces = layout.layout("parent",origin,1,2,WorldgenRandom.Algorithm.LEGACY.newInstance(1));
                boolean matches = other == (face ^ 1);
                assertEquals(matches ? 2 : 1,pieces.size());
                if (matches) assertEquals(new Pos(0,face == 4 ? 1 : -1,0),pieces.getLast().blocks().getFirst().pos());
            }
        }
    }

    @Test void stagedAndClipped() {
        var pipeline = session(List.of());
        var chunks = List.of(new Chunk(1,1),new Chunk(1,0),new Chunk(0,1),CENTER);
        pipeline.request(chunks,Stage.TERRAIN);
        var start = pipeline.locate("house",CENTER).orElseThrow();
        for (var c : chunks) assertSame(start,pipeline.references(c).getFirst());
        assertEquals("rock",region.get(15,7,15));
        assertEquals("air",region.get(15,8,15));
        assertEquals(0,writes.get());
        pipeline.request(chunks,Stage.FEATURES);
        pipeline.request(chunks.reversed(),Stage.FEATURES);
        assertEquals(4,writes.get());
        for (int x = 15; x <= 16; x++) for (int z = 15; z <= 16; z++) assertEquals("brick",region.get(x,8,z));
    }

    @Test void independentCrossBorderWritesSurviveEitherTraversal() {
        var chunks = List.of(new Chunk(-1,0),CENTER,new Chunk(1,0));
        var feature = new BoundPlacement<String>((window,random,pos) -> {
            window.set(pos.x()-1,12,0,"plant");
            window.set(pos.x()+16,12,0,"plant");
            return true;
        },List.of());
        var other = new WorldgenPipelineTest();
        var forward = session(List.of(feature));
        var reverse = other.session(List.of(feature));
        for (var c : chunks) forward.request(List.of(c),Stage.FEATURES);
        for (var c : chunks.reversed()) reverse.request(List.of(c),Stage.FEATURES);
        for (int x = -32; x < 48; x++) {
            String expected = switch (x) {
                case -17,-1,0,15,16,32 -> "plant";
                default -> "air";
            };
            assertEquals(expected,region.get(x,12,0));
            assertEquals(expected,other.region.get(x,12,0));
        }
    }

    @Test void retryAndRadius() {
        var attempts = new ArrayList<Integer>();
        var pipeline = session(List.of(new BoundPlacement<>((window,random,pos) -> {
            assertEquals("brick",window.get(15,8,15));
            attempts.add(random.nextInt());
            window.set(-1,8,0,"plant");
            if (attempts.size() == 1) window.set(32,8,0,"plant");
            return true;
        },List.of())));
        assertThrows(IndexOutOfBoundsException.class,() -> pipeline.request(List.of(new Chunk(2,0)),Stage.FEATURES));
        assertEquals(0,pipeline.count(Stage.EMPTY));
        assertThrows(IndexOutOfBoundsException.class,() -> pipeline.profile(List.of(CENTER),Stage.FEATURES));
        assertEquals(Stage.TERRAIN,pipeline.status(CENTER));
        assertEquals("air",region.get(-1,8,0));
        assertEquals("air",region.get(15,8,15));
        pipeline.clearBiomeCaches();
        var retry = pipeline.profile(List.of(CENTER),Stage.FEATURES);
        assertEquals(0,retry.stages().get(Stage.TERRAIN).chunks());
        assertEquals(1,retry.stages().get(Stage.FEATURES).chunks());
        assertEquals(attempts.getFirst(),attempts.get(1));
        assertEquals("plant",region.get(-1,8,0));
        assertEquals(441,pipeline.count(Stage.STRUCTURE_STARTS));
        assertEquals(25,pipeline.count(Stage.NOISE_BIOMES));
        assertEquals(9,pipeline.count(Stage.TERRAIN));
        assertEquals(1,pipeline.count(Stage.FEATURES));
    }

    @Test void clearBetweenBatchesPreservesTerrainAndDoesNotReplayDecoration() {
        var pipeline = session(List.of());
        pipeline.request(List.of(CENTER),Stage.TERRAIN);
        var result = pipeline.terrain(CENTER).orElseThrow();
        pipeline.clearBiomeCaches();
        assertEquals(new WorldgenPipeline.CacheStats(0,0,1),pipeline.cacheStats());
        assertThrows(IllegalStateException.class,() -> pipeline.biome(32,0,0));
        assertEquals("plain",pipeline.biome(0,0,0));
        pipeline.request(List.of(CENTER,CENTER),Stage.FEATURES);
        assertEquals(1,writes.get());
        pipeline.clearBiomeCaches();
        pipeline.request(List.of(CENTER),Stage.FEATURES);
        assertEquals(new WorldgenPipeline.CacheStats(0,0,9),pipeline.cacheStats());
        assertSame(result,pipeline.terrain(CENTER).orElseThrow());
        pipeline.request(List.of(new Chunk(1,0)),Stage.FEATURES);
        assertEquals(2,writes.get());
        assertEquals(2,pipeline.count(Stage.FEATURES));
    }

    @Test void mixedBiomeBorderSurvivesCacheClear() {
        var pipeline = session(List.of(),(x,y,z) -> x < 0 ? "west" : "east");
        pipeline.request(List.of(new Chunk(-1,0),CENTER),Stage.BIOMES);
        var before = new ArrayList<String>();
        for (int x = -16; x < 16; x++) for (int y = 0; y < 16; y++)
            before.add(pipeline.biome(x,y,0));
        assertEquals(Set.of("west","east"),new HashSet<>(before));
        pipeline.clearBiomeCaches();
        int i = 0;
        for (int x = -16; x < 16; x++) for (int y = 0; y < 16; y++)
            assertEquals(before.get(i++),pipeline.biome(x,y,0));
        assertEquals(2,pipeline.count(Stage.BIOMES));
    }

    @Test void featureOrder() {
        var a = new BoundPlacement<String>((r,g,p) -> true,List.of());
        var b = new BoundPlacement<String>((r,g,p) -> false,List.of());
        var first = new FeatureSorter.Step<>("a",0,List.of(a,b));
        var second = new FeatureSorter.Step<>("b",0,List.of(b));
        var sorted = new FeatureSorter<>(List.of(second,first));
        assertEquals(1,sorted.at(0,Set.of("b")).getFirst().index());
        assertEquals(2,sorted.at(0,Set.of("a","b")).size());
        assertThrows(IllegalArgumentException.class,() -> new FeatureSorter<>(List.of(first,
                new FeatureSorter.Step<>("b",0,List.of(b,a)))));
    }

    @Test void jigsawFallbackAndDepth() {
        var origin = new Pos(0,0,0);
        var root = new StructureTemplate<>(List.of(new Block<>(origin,"rock")),
                List.of(new Connector(origin,1,"start","door","first")));
        var door = new StructureTemplate<>(root.blocks(),List.of(new Connector(origin,0,"door","","")));
        var layout = new JigsawPlacement<>(Map.of("root",root,"door",door),Map.of(
                "first",new JigsawPlacement.Pool(List.of("root"),"fallback"),
                "fallback",new JigsawPlacement.Pool(List.of("door"),"")));
        var random = WorldgenRandom.Algorithm.LEGACY.newInstance(0);
        assertThrows(IllegalArgumentException.class,() -> layout.layout("missing",origin,1,4,random));
        assertEquals(1,layout.layout("root",origin,0,4,random).size());
        var pieces = layout.layout("root",origin,1,4,random);
        assertEquals(new Pos(1,0,0),pieces.getLast().blocks().getFirst().pos());
        assertEquals(3,pieces.getLast().connectors().getFirst().face());
        assertEquals(1,layout.layout("door",origin,1,4,random).size());
    }

    @Test void placementGrid() {
        var grid = StructurePlacement.randomSpread(8,2,10,true);
        int count = 0;
        for (int x = -8; x < 0; x++) for (int z = -8; z < 0; z++)
            if (grid.isStructureChunk(7,x,z)) count++;
        assertEquals(1,count);
        assertFalse(grid.excluding(StructurePlacement.dimensionOrigin(),8).isStructureChunk(7,0,0));
        var rings = StructurePlacement.concentricRings(7,2,3,3);
        var hits = 0;
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++)
            if (rings.isStructureChunk(7,x,z)) hits++;
        assertEquals(3,hits);
    }

    @Test void candidateQueriesAndTimings() {
        var pools = java.lang.management.ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == java.lang.management.MemoryType.HEAP).toList();
        pools.forEach(java.lang.management.MemoryPoolMXBean::resetPeakUsage);
        long start = System.nanoTime();
        var sampler = new net.minecraft.world.level.levelgen.densityfunction.DensityFunctionCompiler()
                .getSampler(net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.yClampedGradient(0,16,1,-1));
        long compiled = System.nanoTime();
        double sum = 0;
        for (int i = 0; i < 4096; i++) sum += sampler.sampleColumn(i,0,region.heights())[i&15];
        long sampled = System.nanoTime();
        var pipeline = session(List.of());
        pipeline.request(List.of(CENTER),Stage.TERRAIN);
        long terrain = System.nanoTime();
        pipeline.request(List.of(CENTER),Stage.FEATURES);
        long end = System.nanoTime();
        long peak = pools.stream().mapToLong(p -> p.getPeakUsage().getUsed()).sum();
        System.out.printf("WG baseline compile=%.3f sample=%.3f terrain=%.3f features=%.3f ms heapPools=%d bytes%n",
                (compiled-start)/1e6,(sampled-compiled)/1e6,(terrain-sampled)/1e6,(end-terrain)/1e6,peak);
        assertTrue(sum > 0);
        var surface = pipeline.terrain(CENTER).orElseThrow().surface();
        var candidates = SpawnCandidates.initial(31,CENTER,surface,region.heights(),16,p -> true);
        assertFalse(candidates.isEmpty());
        assertEquals(candidates,SpawnCandidates.initial(31,CENTER,surface,region.heights(),16,p -> true));
        assertTrue(SpawnCandidates.origin(candidates,p -> p.y()).isPresent());
    }
}
