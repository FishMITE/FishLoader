package net.minecraft.world.level.chunk;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.PreparedTerrain;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import net.minecraft.world.ticks.TickContainerAccess;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

/** A single unpublished FEATURES result. No live world, sampler or generator is retained. */
public final class ProtoChunk<S,B,T> {
    public record Tick(String key, Pos position, int delay, int priority, long subTickOrder) {}
    public record Reference(String key, int chunkX, int chunkZ) {}
    public interface Tags<T> {
        T copy(T tag);
        Pos position(T tag);
    }

    private final int cx, cz;
    private final HeightRange physical, generation;
    private final MemoryRegion<S> blocks;
    private final Tags<T> tags;
    private final List<B> noise;
    private final List<List<B>> sections = new ArrayList<>();
    private final Map<Pos,T> blockEntities = new LinkedHashMap<>();
    private final List<T> entities = new ArrayList<>();
    private final Set<Pos> updates = new LinkedHashSet<>();
    private final Set<Tick> blockTicks = new LinkedHashSet<>(), fluidTicks = new LinkedHashSet<>();
    private final List<StructureIndex.Reference> boxes = new ArrayList<>();
    private final Map<String,StructureStartData> starts = new LinkedHashMap<>();
    private final Set<Reference> references = new LinkedHashSet<>();

    public static <S,B,T> ProtoChunk<S,B,T> generate(ChunkGenerator<S,B,T> source, long seed,
            int cx, int cz, List<S> states, Tags<T> tags) {
        return generate(source,seed,cx,cz,states,tags,Optional.empty());
    }

    public static <S,B,T> ProtoChunk<S,B,T> generate(ChunkGenerator<S,B,T> source, long seed,
            int cx, int cz, List<S> states, Tags<T> tags, Optional<PreparedTerrain> prepared) {
        return new ProtoChunk<>(source,source.getHeightAccessorForGeneration(),source::getNoiseBiome,
                seed,cx,cz,states,Objects.requireNonNull(tags),prepared);
    }

    public static <S> ProtoChunk<S,Identifier,Void> generate(NoiseBasedChunkGenerator<S,Void> source,
            int cx, int cz, List<S> states) {
        return new ProtoChunk<>(source,source.getHeightAccessorForGeneration(),source::getNoiseBiome,
                source.seed(),cx,cz,states,null,Optional.empty());
    }

    private ProtoChunk(ChunkGenerator<S,B,T> source, HeightRange generation, NoiseBiomeResolver<B> sampler,
                       long seed, int cx, int cz, List<S> states, Tags<T> tags, Optional<PreparedTerrain> prepared) {
        this.cx = cx;
        this.cz = cz;
        this.tags = tags;
        this.generation = generation;
        physical = source.getHeightAccessor();
        if (Math.abs((long)cx)>134217716 || Math.abs((long)cz)>134217716)
            throw new IllegalArgumentException("Block coordinate overflow");
        NoiseSettings.create(physical.minY(),physical.height());
        NoiseSettings.create(generation.minY(),generation.height());
        if (generation.minY() < physical.minY() || generation.endY() > physical.endY())
            throw new IllegalArgumentException("Invalid generation layout");
        blocks = new MemoryRegion<>(physical,cx,cz,0,0,states);
        var keys = Set.copyOf(source.possibleBiomes());
        int rows = physical.height()/4;
        var raw = new ArrayList<B>(Math.multiplyExact(rows,36));
        // 4x4 interior plus a common one-quart ring. Vertical margins clamp to the first/last row.
        for (int y=0;y<rows;y++) for (int x=-1;x<=4;x++) for (int z=-1;z<=4;z++) {
            B biome = sampler.getNoiseBiome(cx*4+x,physical.minY()/4+y,cz*4+z);
            if (!keys.contains(biome)) throw new IllegalArgumentException("Undeclared biome "+biome);
            raw.add(biome);
        }
        noise = List.copyOf(raw);
        long zoom = BiomeManager.obfuscateSeed(seed);
        for (int sy=physical.getMinSectionY();sy<=physical.getMaxSectionY();sy++)
            sections.add(new CachedChunkBiomeResolver<B>(cx,sy,cz,this::getNoiseBiome,zoom).fillSection());
        var sink = new Writer();
        try {
            if (prepared.isPresent()) prepared.get().write(new Chunk(cx,cz),physical,states,sink);
            else source.buildTerrain(cx,cz,sink);
        } finally {
            sink.open = false;
        }
    }

    public B getNoiseBiome(int x, int y, int z) {
        int row = Math.clamp(y,physical.minY()/4,physical.getMaxY() >> 2) - physical.minY()/4;
        return noise.get(row*36 + Objects.checkIndex(x-cx*4+1,6)*6 + Objects.checkIndex(z-cz*4+1,6));
    }
    public B getBiome(int x, int y, int z) {
        if ((x >> 4) != cx || (z >> 4) != cz) throw new IndexOutOfBoundsException("Foreign chunk");
        return sections.get(physical.sectionIndex(y)).get(((x&15)<<8) | ((z&15)<<4) | (y&15));
    }
    public S getBlockState(int x, int y, int z) { return blocks.get(x,y,z); }
    public List<Pos> postProcessing() { return List.copyOf(updates); }
    public List<Tick> getBlockTicks() { return List.copyOf(blockTicks); }
    public List<Tick> getFluidTicks() { return List.copyOf(fluidTicks); }
    public StructureIndex structures() { return new StructureIndex(boxes); }
    public List<StructureStartData> getAllStarts() { return List.copyOf(starts.values()); }
    public List<Reference> getAllReferences() { return List.copyOf(references); }
    public List<T> entities() { return entities.stream().map(t -> tags.copy(t)).toList(); }
    public Map<Pos,T> blockEntities() {
        var result = new LinkedHashMap<Pos,T>();
        blockEntities.forEach((p,t) -> result.put(p,tags.copy(t)));
        return Collections.unmodifiableMap(result);
    }

    private final class Writer implements ChunkAccess<S,T> {
        private final Thread owner = Thread.currentThread();
        private boolean open = true;
        private void check() {
            if (Thread.currentThread()!=owner || !open) throw new IllegalStateException("Expired chunk writer");
        }
        private Pos absolute(Pos p) {
            check();
            if ((p.x()>>4)!=cx || (p.z()>>4)!=cz || !generation.contains(p.y()))
                throw new IndexOutOfBoundsException("Outside target "+p);
            return p;
        }
        private Pos local(int x,int y,int z) {
            return absolute(new Pos(cx*16+Objects.checkIndex(x,16),y,cz*16+Objects.checkIndex(z,16)));
        }
        public void setBlockState(int x,int y,int z,S state) {
            var p = local(x,y,z);
            if (!blocks.get(p.x(),y,p.z()).equals(state)) {
                blocks.set(p.x(),y,p.z(),state);
                blockEntities.remove(p);
                updates.remove(p);
                if (!blockTicks.isEmpty()) blockTicks.removeIf(t -> t.position().equals(p));
                if (!fluidTicks.isEmpty()) fluidTicks.removeIf(t -> t.position().equals(p));
            }
        }
        public void markPosForPostProcessing(int x,int y,int z) { updates.add(local(x,y,z)); }
        public void setBlockEntityNbt(T tag) {
            check();
            T copy = tags.copy(tag);
            blockEntities.put(absolute(tags.position(copy)),copy);
        }
        public void addEntity(T tag) {
            check();
            T copy = tags.copy(tag);
            absolute(tags.position(copy));
            entities.add(copy);
        }
        public void addStructureBounds(String id,int[] data) {
            check();
            boxes.add(StructureIndex.Reference.decode(Identifier.parse(id),data));
        }
        public void setStartForStructure(StructureStartData start) {
            check();
            if (start.chunkX()!=cx || start.chunkZ()!=cz || !generation.contains(start.bounds().y0())
                    || !generation.contains(start.bounds().y1()) || starts.putIfAbsent(start.key(),start)!=null)
                throw new IllegalArgumentException("Invalid structure start "+start.key());
        }
        public void addReferenceForStructure(String key,int x,int z) {
            check();
            if (Math.abs((long)x-cx)>8 || Math.abs((long)z-cz)>8)
                throw new IllegalArgumentException("Reference outside radius");
            references.add(new Reference(Objects.requireNonNull(key),x,z));
        }
        private TickContainerAccess ticks(Set<Tick> target) {
            check();
            return (key,x,y,z,delay,priority,order) -> {
                if (delay<0) throw new IllegalArgumentException("Negative tick delay");
                target.add(new Tick(Objects.requireNonNull(key),absolute(new Pos(x,y,z)),delay,priority,order));
            };
        }
        public TickContainerAccess getBlockTicks() { return ticks(blockTicks); }
        public TickContainerAccess getFluidTicks() { return ticks(fluidTicks); }
    }
}
