package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Stage;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Single-threaded reference workload. Digesting and report IO are outside the timed interval. */
final class WorldgenBaseline {
    static final String M4_DIGEST = "d9a44a82002791aa2309c0b912fc15be1efd4fc68acd8a37e14c6ec3e6fc5749";
    static final long SEED = 42;
    static final List<String> STATES = List.of("air","rock","water","lava","base");
    static final ChunkTerrainBuilder.Palette<String> PALETTE =
            new ChunkTerrainBuilder.Palette<>("air","water","lava","rock",
                    s -> s.equals("rock") || s.equals("base"),s -> false);
    private final Map<Chunk,WorldgenDigest> expected = new LinkedHashMap<>();
    private final Map<String,List<Long>> timings = new LinkedHashMap<>();
    private final BufferedWriter samples;

    private WorldgenBaseline(BufferedWriter samples) { this.samples = samples; }

    static BiomeSourceBindingTest fixture(Path data) throws IOException {
        var fixture = new BiomeSourceBindingTest();
        fixture.data = data;
        fixture.prepare(0,256,0,256,true);
        fixture.source("""
                {"type":"fixed","biome":"the_end"}
                """);
        for (String name : List.of("noise/relief","noise_settings/ridge")) {
            try (var input = WorldgenBaseline.class.getResourceAsStream("/dimensions/data/probe/worldgen/"+name+".json")) {
                fixture.put(name.startsWith("noise/") ? "probe/worldgen/"+name : "test/worldgen/noise_settings/demo",
                        new String(Objects.requireNonNull(input,name).readAllBytes(),UTF_8));
            }
        }
        return fixture;
    }

    static NoiseBasedChunkGenerator<String,Void> generator(WorldgenPacks.Loaded<String> loaded) {
        return new NoiseBasedChunkGenerator<>(loaded.snapshot(),BiomeSourceBindingTest.DIM,STATES,PALETTE,-64);
    }

    static WorldgenDigest digest(Chunk c, ProtoChunk<String,Identifier,Void> proto) {
        var out = new WorldgenDigest();
        for (int y=0;y<256;y+=16) {
            var blocks = new StringBuilder(4096);
            var biomes = new StringBuilder();
            for (int dy=0;dy<16;dy++) for (int z=c.z()*16;z<c.z()*16+16;z++)
                for (int x=c.x()*16;x<c.x()*16+16;x++) {
                    blocks.append(STATES.indexOf(proto.getBlockState(x,y+dy,z)));
                    biomes.append(proto.getBiome(x,y+dy,z)).append('\n');
                }
            out.put("blocks/"+y,blocks.toString());
            out.put("biomes/"+y,biomes.toString());
        }
        out.put("updates",proto.postProcessing().toString());
        out.put("starts",proto.getAllStarts().toString());
        out.put("references",proto.getAllReferences().toString());
        return out;
    }

    private void sample(String scenario, String phase, NoiseBasedChunkGenerator<String,Void> gen, Chunk c)
            throws IOException {
        long start = System.nanoTime();
        var proto = ProtoChunk.generate(gen,c.x(),c.z(),STATES);
        long elapsed = System.nanoTime()-start;
        var metrics = gen.lastGeneration().orElseThrow();
        if (metrics.computedChunks() != (phase.equals("warm") ? 0 : 1))
            throw new AssertionError(scenario+" "+phase+" "+c+" "+metrics);
        var result = digest(c,proto);
        var previous = expected.putIfAbsent(c,result);
        if (previous != null) previous.firstDifference(result).ifPresent(field -> {
            throw new AssertionError(scenario+" "+phase+" "+c+" "+field);
        });
        timings.computeIfAbsent(scenario+","+phase,k -> new ArrayList<>()).add(elapsed);
        samples.write(scenario+","+phase+","+c.x()+","+c.z()+","+elapsed+","+metrics.nanos()+","
                +metrics.computedChunks()+","+metrics.cachedChunks()+","+metrics.sections()+","+metrics.cachedBytes()+","+result.sha256()+"\n");
        samples.flush();
    }

    private void grid(String name, WorldgenPacks.Loaded<String> loaded, List<Chunk> order) throws IOException {
        var gen = generator(loaded);
        for (var c : order) {
            sample(name,"cold",gen,c);
            sample(name,"warm",gen,c);
        }
        // Replaying 81 distinct columns in the same order exceeds the 49-entry LRU reuse distance.
        for (var c : order) sample(name,"evicted",gen,c);
    }

    // Independent of the measured generator. This fixture has no decoration or carving.
    private void stages(WorldgenPacks.Loaded<String> loaded, Path dir) throws IOException {
        var heights = generator(loaded).getHeightAccessor();
        try (var rows = Files.newBufferedWriter(dir.resolve("stages.csv"))) {
            rows.write("cx,cz,stage,chunks,nanos,sections,surface_floor_sha256\n");
            for (var c : expected.keySet()) {
                var region = new MemoryRegion<>(heights,c.x(),c.z(),2,2,STATES);
                var pipeline = loaded.snapshot().pipeline(BiomeSourceBindingTest.DIM,region,PALETTE,-64);
                var profile = pipeline.profile(List.of(c),Stage.TERRAIN);
                var terrain = pipeline.terrain(c).orElseThrow();
                var maps = new WorldgenDigest();
                for (int i=0;i<256;i++) {
                    int x=c.x()*16+i%16, z=c.z()*16+i/16;
                    maps.put("surface/"+i,Integer.toString(terrain.surface().getFirstAvailable(x,z)));
                    maps.put("floor/"+i,Integer.toString(terrain.floor().getFirstAvailable(x,z)));
                }
                for (var entry : profile.stages().entrySet()) {
                    var cost = entry.getValue();
                    if (cost.chunks()==0) continue;
                    rows.write(c.x()+","+c.z()+","+entry.getKey()+","+cost.chunks()+","+cost.nanos()+","
                            +profile.after().allocatedSections()+","+(entry.getKey()==Stage.TERRAIN ? maps.sha256() : "")+"\n");
                }
            }
        }
    }

    private void run(WorldgenPacks.Loaded<String> loaded, Path dir) throws IOException {
        var order = new ArrayList<Chunk>();
        for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) order.add(new Chunk(x,z));
        var warmup = generator(loaded);
        for (var c : order.subList(0,16)) ProtoChunk.generate(warmup,c.x(),c.z(),STATES);
        grid("ordered",loaded,order);
        Collections.shuffle(order,new Random(SEED));
        grid("shuffled",loaded,order);
        var gen = generator(loaded);
        // Discard each ProtoChunk, retaining only the generator's undecorated cache.
        for (int i=0;i<82;i++) sample("adjacent",i<2 ? "cold" : "warm",gen,new Chunk(i%2,0));

        stages(loaded,dir);
        var content = new WorldgenDigest();
        expected.forEach((c,d) -> content.put(c.x()+"/"+c.z(),d.sha256()));
        var summary = new StringBuilder("scenario,phase,count,p50_ns,p95_ns,p99_ns\n");
        timings.forEach((key,values) -> {
            values.sort(null);
            summary.append(key).append(',').append(values.size());
            for (int p : List.of(50,95,99)) summary.append(',').append(values.get((values.size()*p-1)/100));
            summary.append('\n');
        });
        Files.writeString(dir.resolve("summary.csv"),summary);
        System.out.print(summary);
        Files.writeString(dir.resolve("terrain.sha256"),content.sha256()+"\n");
        System.out.println("terrain "+content.sha256());
        if (!content.sha256().equals(M4_DIGEST))
            throw new AssertionError("M4 terrain mismatch in "+dir);
    }

    public static void main(String[] args) throws IOException {
        var dir = Files.createTempDirectory(Files.createDirectories(Path.of(args[0])),"sync-");
        System.out.println("M5 "+dir);
        var data = dir.resolve("data");
        var fixture = fixture(data);
        var resources = new WorldgenDigest();
        try (var files = Files.walk(data)) {
            for (var path : files.filter(Files::isRegularFile).toList())
                resources.put(data.relativize(path).toString().replace(File.separatorChar,'/'),Files.readString(path));
        }
        Files.writeString(dir.resolve("run.txt"),"seed="+SEED+"\nalgorithm=LEGACY\nresources="+resources.sha256()
                +"\njvm="+Runtime.version()+"\nos="+System.getProperty("os.name")+" "+System.getProperty("os.arch")
                +"\nheap="+Runtime.getRuntime().maxMemory()+"\n");
        try (var session = fixture.loader.session(SEED,WorldgenRandom.Algorithm.LEGACY);
             var samples = Files.newBufferedWriter(dir.resolve("samples.csv"))) {
            var loaded = session.load(fixture.packs(),WorldgenBaseline::generator);
            samples.write("scenario,phase,cx,cz,proto_ns,terrain_ns,computed,cached,sections,cached_bytes,sha256\n");
            new WorldgenBaseline(samples).run(loaded,dir);
        }
    }
}
