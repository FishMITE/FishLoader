package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarvingMask;
import java.util.function.Function;
import net.minecraft.world.level.biome.NoiseBiomeChunk;
import net.minecraft.server.level.WorldGenRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.structure.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.*;

/** One synchronous session per seed, immutable configuration and destination. */
public final class WorldgenPipeline<S,B> {
    @FunctionalInterface
    public interface CarverSources {
        List<WorldCarver> at(int chunkX, int chunkZ);
    }

    public static CarvingMask createCarvingMask(long seed, ChunkPos pos, VerticalAnchor.Context context,
                                                 HeightRange physical, CarverSources sources) {
        int minY = Math.max(context.minY(), physical.minY()) + 1;
        int maxY = Math.min(context.maxY(), physical.endY() - 1) - 7;
        if (maxY <= minY) return null;
        CarvingMask mask = new CarvingMask(minY, maxY);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0));
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                ChunkPos source = new ChunkPos(pos.x() + dx, pos.z() + dz);
                int index = 0;
                for (WorldCarver carver : sources.at(source.x(), source.z())) {
                    random.setLargeFeatureSeed(seed + index++, source.x(), source.z());
                    if (carver.isStartChunk(random)) carver.carve(context, random, pos, source, mask);
                }
            }
        }
        return mask.isEmpty() ? null : mask;
    }

    private final long seed, zoom;
    private final MemoryRegion<S> region;
    private final NoiseBiomeResolver<B> source;
    private final NoiseBiomeResolver<B> boundedNoise;
    private final Function<Chunk,NoiseBiomeResolver<B>> chunkSource;
    private final HeightRange generation;
    private final VerticalAnchor.Context anchors;
    private int computedChunks;
    private Runnable checkpoint = () -> {};
    private final ChunkTerrainBuilder<S> base;
    private final CarverSources carvers;
    private final List<StructureSet<S,B>> sets;
    private final FeatureSorter<S,B> features;
    private PlacementContext.BlockInfo<S> blockInfo;
    private final ChunkScheduler scheduler = new ChunkScheduler(this::run);
    private final Map<Chunk,List<StructureStart<S>>> starts = new HashMap<>(), references = new HashMap<>();
    private final Map<Chunk,List<NoiseBiomeResolver<B>>> coarse = new HashMap<>();
    private record Biomes<B>(List<List<B>> sections, Set<B> present) {}
    private final Map<Chunk,Biomes<B>> fine = new HashMap<>();
    private final Map<Chunk,ChunkTerrainBuilder.Result> results = new HashMap<>();

    public WorldgenPipeline(long seed, MemoryRegion<S> region, NoiseBiomeResolver<B> source,
                            ChunkTerrainBuilder<S> base, CarverSources carvers,
                            List<StructureSet<S,B>> sets, FeatureSorter<S,B> features, int seaLevel) {
        this(seed,region,source,base,carvers,sets,features,new VerticalAnchor.Context(region.heights().minY(), region.heights().height(), seaLevel),chunk -> source);
    }

    public WorldgenPipeline(long seed, MemoryRegion<S> region, NoiseBiomeResolver<B> source,
                     ChunkTerrainBuilder<S> base, CarverSources carvers,
                     List<StructureSet<S,B>> sets, FeatureSorter<S,B> features,
                     VerticalAnchor.Context anchors, Function<Chunk,NoiseBiomeResolver<B>> chunkSource) {
        this.anchors = anchors;
        this.generation = new HeightRange(anchors.minY(), anchors.height());
        this.chunkSource = chunkSource;
        this.boundedNoise = new NoiseBiomeChunk<>(region.heights(),this::noise);
        this.seed = seed;
        this.zoom = BiomeManager.obfuscateSeed(seed);
        this.region = region;
        this.source = new NoiseBiomeChunk<>(region.heights(),source);
        this.base = base;
        this.carvers = carvers;
        this.sets = List.copyOf(sets);
        this.features = features;
    }
    public void request(Collection<Chunk> chunks, Stage target) {
        int radius = target == Stage.FEATURES ? 1 : 0;
        var batch = List.copyOf(chunks);
        for (var c : batch) {
            if (Math.abs((long)c.x()) > 134217716 || Math.abs((long)c.z()) > 134217716)
                throw new IllegalArgumentException("Block coordinate overflow");
            if (target.compareTo(Stage.TERRAIN) >= 0 && (!region.canWriteChunk(c.x()-radius,c.z()-radius)
                    || !region.canWriteChunk(c.x()+radius,c.z()+radius)))
                throw new IndexOutOfBoundsException("Missing terrain window " + c);
        }
        scheduler.request(batch,target);
    }
    public int computedChunks() { return computedChunks; }
    public long count(Stage stage) { return scheduler.count(stage); }
    public Stage status(Chunk c) { return scheduler.status(c); }
    public Optional<ChunkTerrainBuilder.Result> terrain(Chunk c) { return Optional.ofNullable(results.get(c)); }
    public List<StructureStart<S>> references(Chunk c) {
        return Objects.requireNonNull(references.get(c),"References not generated");
    }
    /** Include chunks in the gaps between pieces without changing placement or terrain adaptation. */
    public List<StructureStart<S>> createStructures(int x,int z) {
        var selected = new LinkedHashMap<String,StructureStart<S>>();
        for (var set : sets) set.select(seed,x,z,source,(u,v) -> base.getBaseColumn(u,v,generation))
                .filter(s -> generation.contains(s.bounds().minY()) && generation.contains(s.bounds().maxY()))
                .ifPresent(s -> selected.putIfAbsent(s.id(),s));
        return List.copyOf(selected.values());
    }

    public PreparedTerrain prepareTerrain(Chunk c, String dimension, TerrainCache<S> cache, Runnable checkpoint) {
        this.checkpoint = Objects.requireNonNull(checkpoint);
        try {
            return prepareTerrain(c,dimension,cache);
        } finally {
            this.checkpoint = () -> {};
        }
    }

    public PreparedTerrain prepareTerrain(Chunk c, String dimension, TerrainCache<S> cache) {
        finishTarget(c,cache);
        var local = starts.get(c).stream().map(start -> start.data(dimension)).toList();
        var links = new ArrayList<PreparedTerrain.Reference>();
        // Include gaps in a structure's overall bounds, even when no individual piece intersects.
        for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) {
            for (var start : starts.get(new Chunk(c.x()+i,c.z()+j))) {
                var bounds = start.bounds();
                if (!bounds.intersectsChunk(c.x(),c.z(),0)) continue;
                var boxes = new ArrayList<BoundingBox>();
                boxes.add(bounds);
                for (var piece : start.pieces())
                    if (piece.bounds().intersectsChunk(c.x(),c.z(),0)) boxes.add(piece.bounds());
                links.add(new PreparedTerrain.Reference(start.id(),start.x(),start.z(),boxes));
            }
        }
        return new PreparedTerrain(c,region,local,links,results.get(c).updates());
    }

    public Optional<StructureStart<S>> locate(String id, Chunk from) {
        return starts.values().stream().flatMap(List::stream).filter(s -> s.id().equals(id))
                .min(Comparator.<StructureStart<S>>comparingDouble(s -> Math.hypot((double)s.x()-from.x(),(double)s.z()-from.z()))
                        .thenComparingInt(StructureStart::x).thenComparingInt(StructureStart::z));
    }
    public record Resources(CacheStats caches, int startChunks, int referenceChunks,
                            int allocatedSections, long usedHeapBytes) {}
    public record StageCost(long chunks, long nanos) {}
    public record Profile(Resources before, Resources after, long elapsedNanos, Map<Stage,StageCost> stages) {}

    private Resources resources() {
        var runtime = Runtime.getRuntime();
        return new Resources(cacheStats(),starts.size(),references.size(),region.allocatedSections(),
                runtime.totalMemory()-runtime.freeMemory());
    }

    private long[] timings;

    /** Per-request deltas. Stage time excludes prerequisite stages. Heap usage is JVM-wide. */
    public Profile profile(Collection<Chunk> chunks, Stage target) {
        if (scheduler.running() || timings != null) throw new IllegalStateException("Generation in progress");
        var stages = Stage.values();
        var counts = new long[stages.length];
        for (var stage : stages) counts[stage.ordinal()] = count(stage);
        var before = resources();
        timings = new long[stages.length];
        try {
            long start = System.nanoTime();
            request(chunks,target);
            long elapsed = System.nanoTime()-start;
            var after = resources();
            var costs = new EnumMap<Stage,StageCost>(Stage.class);
            for (var stage : stages) {
                int i = stage.ordinal();
                costs.put(stage,new StageCost(count(stage)-counts[i],timings[i]));
            }
            return new Profile(before,after,elapsed,Collections.unmodifiableMap(costs));
        } finally {
            timings = null;
        }
    }

    private void run(Chunk c, Stage stage) {
        checkpoint.run();
        if (timings == null) {
            generate(c,stage);
            return;
        }
        long start = System.nanoTime();
        generate(c,stage);
        timings[stage.ordinal()] += System.nanoTime()-start;
    }

    private void generate(Chunk c, Stage stage) {
        int x = c.x(), z = c.z();
        switch (stage) {
            case EMPTY -> {}
            case STRUCTURE_STARTS -> {
                starts.put(c,createStructures(x,z));
            }
            case STRUCTURE_REFERENCES -> references.put(c,nearby(c,0));
            case NOISE_BIOMES -> {
                var samples = new ArrayList<NoiseBiomeResolver<B>>();
                var resolver = chunkSource.apply(c);
                for (int i = 0; i < region.heights().sectionCount(); i++)
                    samples.add(CachedChunkBiomeResolver.noiseSection(x,(region.heights().minY() >> 4)+i,z,resolver));
                coarse.put(c,samples);
            }
            case BIOMES -> resolveBiomes(c);
            case TERRAIN -> build(c);
            case FEATURES -> {
                region.transaction(x,z,1,window -> decorate(c,new WorldGenRegion<>(window,generation)));
                coarse.remove(c);
            }
        }
    }
    private List<StructureStart<S>> nearby(Chunk c, int margin) {
        var found = new ArrayList<StructureStart<S>>();
        for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++)
            for (var start : starts.get(new Chunk(c.x()+i,c.z()+j)))
                if (start.intersects(c.x(),c.z(),margin)) found.add(start);
        return List.copyOf(found);
    }
    private B noise(int x, int y, int z) {
        int i = (y >> 2)-(region.heights().minY() >> 4);
        var sections = coarse.get(new Chunk(x >> 2,z >> 2));
        if (sections == null || i < 0 || i >= sections.size()) return source.getNoiseBiome(x,y,z);
        return sections.get(i).getNoiseBiome(x,y,z);
    }
    public record CacheStats(int coarseChunks, int biomeChunks, int terrainChunks) {}
    public CacheStats cacheStats() { return new CacheStats(coarse.size(),fine.size(),results.size()); }

    /** Between batches only. Rebuilds biome samples on demand from the same deterministic source. */
    public void clearBiomeCaches() {
        if (scheduler.running()) throw new IllegalStateException("Generation in progress");
        coarse.clear();
        fine.clear();
    }

    private Biomes<B> resolveBiomes(Chunk c) {
        return fine.computeIfAbsent(c,key -> {
            var sections = new ArrayList<List<B>>();
            var present = new HashSet<B>();
            for (int i = 0; i < region.heights().sectionCount(); i++) {
                var section = new CachedChunkBiomeResolver<>(key.x(),(region.heights().minY() >> 4)+i,
                        key.z(),boundedNoise,zoom).fillSection();
                sections.add(section);
                present.addAll(section);
            }
            return new Biomes<>(sections,present);
        });
    }

    public B biome(int x, int y, int z) {
        var c = new Chunk(x >> 4,z >> 4);
        var data = fine.get(c);
        if (data == null) {
            var stage = scheduler.status(c);
            if (stage == null || stage.compareTo(Stage.BIOMES) < 0) throw new IllegalStateException("Biomes not generated");
            data = resolveBiomes(c);
        }
        return data.sections().get(region.heights().sectionIndex(y)).get(((x&15)*16+(z&15))*16+(y&15));
    }
    private TerrainCache<S> baseCache;

    private void build(Chunk c) {
        if (baseCache != null) {
            var cached = baseCache.restore(c,region);
            if (cached != null) {
                results.put(c,cached);
                return;
            }
        }
        var beard = new Beardifier(nearby(c,12));
        var builder = new ChunkTerrainBuilder<S>(beard.addTo(base.density()),
                base.aquifer(), base.palette(), this::biome, base.materials(), base.surface());
        var mask = createCarvingMask(seed, new ChunkPos(c.x(), c.z()), anchors, region.heights(), carvers);
        var result = new ChunkTerrainBuilder.Result[1];
        region.transaction(c.x(),c.z(),0,window -> result[0] = builder.fillChunk(
                new WorldGenRegion<>(window,generation),c.x(),c.z(),mask,null));
        results.put(c,result[0]);
        computedChunks++;
        if (baseCache != null) baseCache.capture(c,region,result[0]);
    }
    /**
     * One fresh session per destination. Every decoration origin reads its own 3x3
     * terrain snapshot. Merge writes in absolute origin order, never reading a
     * previously decorated neighbor or an existing player chunk.
     */
    public void finishTarget(Chunk target, TerrainCache<S> cache) {
        if (count(Stage.EMPTY) != 0) throw new IllegalStateException("Requires a fresh terrain session");
        int radius = features.steps().isEmpty() ? 0 : 1;
        var terrain = new ArrayList<Chunk>();
        for (int x=-2*radius;x<=2*radius;x++) for (int z=-2*radius;z<=2*radius;z++)
            terrain.add(new Chunk(target.x()+x,target.z()+z));
        baseCache = cache;
        try {
            request(terrain,Stage.TERRAIN);
        } finally {
            baseCache = null;
        }
        scheduler.finishFeatures(target,() -> mergeFeatures(target,radius));
        coarse.remove(target);
    }

    private void mergeFeatures(Chunk target, int radius) {
        var output = new LinkedHashMap<Pos,S>();
        for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++) {
            checkpoint.run();
            var origin = new Chunk(target.x()+x,target.z()+z);
            var changes = new LinkedHashMap<Pos,S>();
            decorate(origin,new GenerationRegion<S>() {
                public HeightRange heights() { return generation; }
                public boolean canWriteChunk(int cx,int cz) {
                    return Math.abs((long)cx-origin.x()) <= radius && Math.abs((long)cz-origin.z()) <= radius;
                }
                private Pos checked(int x,int y,int z) {
                    if (!canWriteChunk(x>>4,z>>4) || !heights().contains(y))
                        throw new IndexOutOfBoundsException("Decoration outside window "+origin+" at "+x+","+y+","+z);
                    return new Pos(x,y,z);
                }
                public S get(int x,int y,int z) {
                    var state = changes.get(checked(x,y,z));
                    return state == null ? region.get(x,y,z) : state;
                }
                public void set(int x,int y,int z,S state) {
                    changes.put(checked(x,y,z),Objects.requireNonNull(state));
                }
            });
            changes.forEach((pos,state) -> {
                if ((pos.x()>>4)==target.x() && (pos.z()>>4)==target.z()) output.put(pos,state);
            });
        }
        var original = results.get(target);
        var remaining = original.updates().stream().filter(update -> {
            var replacement = output.get(new Pos(update.x(),update.y(),update.z()));
            return replacement == null || replacement.equals(region.get(update.x(),update.y(),update.z()));
        }).toList();
        if (!output.isEmpty()) region.transaction(target.x(),target.z(),0,window ->
                output.forEach((pos,state) -> window.set(pos.x(),pos.y(),pos.z(),state)));
        if (remaining.size() != original.updates().size())
            results.put(target,new ChunkTerrainBuilder.Result(original.base(),original.surface(),original.floor(),remaining));
    }

    public WorldgenPipeline<S,B> withBlockInfo(PlacementContext.BlockInfo<S> info) {
        this.blockInfo = Objects.requireNonNull(info);
        return this;
    }

    private PlacementContext.BlockInfo<S> effectiveBlockInfo() {
        if (this.blockInfo != null) return this.blockInfo;
        var p = base.palette();
        return PlacementContext.BlockInfo.ofPalette(p.air(), p.water(), p.lava(), p.solid());
    }

    private void decorate(Chunk c, GenerationRegion<S> window) {
        var present = new HashSet<B>();
        var steps = new TreeSet<>(features.steps());
        if (!steps.isEmpty()) {
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++)
                present.addAll(resolveBiomes(new Chunk(c.x()+i,c.z()+j)).present());
        }
        for (var start : references(c)) steps.add(start.step());
        var origin = new net.minecraft.core.BlockPos(c.x()*16,generation.minY(),c.z()*16);
        var random = new WorldgenRandom(WorldgenRandom.Algorithm.XOROSHIRO.newInstance(0));
        long decoration = random.setDecorationSeed(seed,origin.getX(),origin.getZ());
        var ctx = new PlacementContext<>(effectiveBlockInfo(), this::biome, anchors);
        var wrapped = PlacementContext.wrap(window, ctx);
        var placer = new FeaturePlacer<>(wrapped);
        for (int step : steps) {
            for (var start : references(c)) if (start.step() == step) start.placeInChunk(wrapped,c.x(),c.z());
            for (var entry : features.at(step,present)) {
                ctx.setFeatureBiomes(entry.biomes());
                random.setFeatureSeed(decoration,entry.index(),step);
                placer.placeWithBiomeCheck(entry.feature(),random,origin);
            }
        }
        ctx.setFeatureBiomes(null);
    }
}
