package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenBaseline.*;

/** Upper bound on useful prefetch: all submitted columns are consumed. No timing assertions. */
final class PrefetchBenchmark {
    private static final java.lang.management.ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

    public static void main(String[] args) throws IOException {
        if (!CPU.isCurrentThreadCpuTimeSupported() || !CPU.isThreadCpuTimeEnabled())
            throw new IllegalStateException("Current thread CPU time required");
        var dir = Files.createTempDirectory(Files.createDirectories(Path.of(args[0])),"prefetch-");
        System.out.println("M5 "+dir);
        var fixture = fixture(dir.resolve("data"));
        var path = fixture.data.resolve("test/worldgen/noise_settings/demo.json");
        var settings = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        settings.remove("material_rule");
        Files.writeString(path,settings.toString());
        var order = new ArrayList<Chunk>();
        for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) order.add(new Chunk(x,z));
        Collections.shuffle(order,new Random(SEED));
        var expected = new HashMap<Chunk,String>();
        var summary = new StringBuilder("workers,count,owner_p50_ns,owner_p95_ns,owner_p99_ns,prepare_total_ns,owner_total_ns,compute_cpu_total_ns\n");
        try (var session = fixture.loader.session(SEED,WorldgenRandom.Algorithm.LEGACY);
             var samples = Files.newBufferedWriter(dir.resolve("samples.csv"))) {
            var loaded = session.load(fixture.packs(),WorldgenBaseline::generator);
            samples.write("workers,cx,cz,owner_ns,owner_cpu_ns,batch_prepare_ns,batch_worker_cpu_ns,batch_size,sha256\n");
            for (int n : List.of(0,1,2,4)) {
                var ownerTimes = new ArrayList<Long>();
                long totalPrepare = 0, totalCpu = 0, totalOwner = 0;
                var gen = generator(loaded);
                var work = gen.prefetchWork(BiomeSourceBindingTest.DIM,STATES).orElseThrow();
                var workerCpu = new LongAdder();
                var binding = new TerrainScheduler.Binding((c,check) -> {
                    long start = CPU.getCurrentThreadCpuTime();
                    var result = work.compute(c,check);
                    workerCpu.add(CPU.getCurrentThreadCpuTime()-start);
                    return result;
                },16L<<20,1L<<20);
                try (var pool = new TerrainScheduler(new TerrainScheduler.Limits(Math.max(1,n),6,8,32,96L<<20,60))) {
                    // Warm each mode on disjoint columns. Wait only in the benchmark, never in the server.
                    for (int i=-16;i<order.size();i+=4) {
                        var batch = i<0 ? List.of(new Chunk(i,40),new Chunk(i+1,40),new Chunk(i+2,40),new Chunk(i+3,40))
                                : order.subList(i,Math.min(order.size(),i+4));
                        long prepare = 0;
                        if (n>0) {
                            long start = System.nanoTime();
                            for (var c : batch) pool.request(binding,c).orElseThrow();
                            while (pool.stats().ready()!=batch.size()) {
                                if (System.nanoTime()-start>TimeUnit.SECONDS.toNanos(10)) throw new AssertionError(pool.stats());
                                LockSupport.parkNanos(100_000);
                            }
                            prepare = System.nanoTime()-start;
                        }
                        long cost = workerCpu.sumThenReset();
                        if (i>=0) {
                            totalPrepare += prepare;
                            totalCpu += cost;
                        }
                        for (var c : batch) {
                            long cpu = CPU.getCurrentThreadCpuTime(), start = System.nanoTime();
                            var result = n==0 ? Optional.<PreparedTerrain>empty() : pool.claim(binding,c);
                            if (n>0 && result.isEmpty()) throw new AssertionError("Missing terrain");
                            var proto = ProtoChunk.generate(gen,SEED,c.x(),c.z(),STATES,ParallelTerrainTest.NO_TAGS,result);
                            long elapsed = System.nanoTime()-start;
                            cpu = CPU.getCurrentThreadCpuTime()-cpu;
                            if (i<0) continue;
                            totalCpu += cpu;
                            totalOwner += elapsed;
                            ownerTimes.add(elapsed);
                            var hash = digest(c,proto).sha256();
                            if (n==0) expected.put(c,hash);
                            else if (!expected.get(c).equals(hash)) throw new AssertionError(n+" workers at "+c);
                            samples.write(n+","+c.x()+","+c.z()+","+elapsed+","+cpu+","+prepare+","+cost+","+batch.size()+","+hash+"\n");
                        }
                    }
                    if (pool.stats().reservedBytes()!=0) throw new AssertionError(pool.stats());
                }
                ownerTimes.sort(null);
                summary.append(n).append(',').append(ownerTimes.size());
                for (int p : List.of(50,95,99)) summary.append(',').append(ownerTimes.get((p*ownerTimes.size()-1)/100));
                summary.append(',').append(totalPrepare).append(',').append(totalOwner).append(',').append(totalCpu).append('\n');
            }
        }
        Files.writeString(dir.resolve("summary.csv"),summary);
        System.out.print(summary);
    }
}
