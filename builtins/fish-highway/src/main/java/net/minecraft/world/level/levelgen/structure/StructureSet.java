package net.minecraft.world.level.levelgen.structure;

import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.*;

public record StructureSet<S,B>(StructurePlacement placement, List<Entry<S,B>> entries) {
    public record Context<B>(int chunkX, int chunkZ, NoiseBiomeResolver<B> biomes,
                             BiFunction<Integer,Integer,NoiseColumn> column, RandomSource random) {}
    public interface Layout<S,B> { List<Piece<S>> pieces(Context<B> context); }
    public record Entry<S,B>(String id, int weight, int step, TerrainAdjustment adjustment, Layout<S,B> layout,
                             List<Processor<S>> processors) {
        public Entry(String id, int weight, int step, boolean adapt, Layout<S,B> layout,
                     List<Processor<S>> processors) {
            this(id, weight, step, adapt ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE, layout, processors);
        }
        public Entry {
            if (weight <= 0 || step < 0) throw new IllegalArgumentException("Weight or step");
            if (adjustment == null) adjustment = TerrainAdjustment.NONE;
            processors = List.copyOf(processors);
        }
        public boolean adapt() { return adjustment != TerrainAdjustment.NONE; }
    }
    public StructureSet {
        entries = List.copyOf(entries);
        if (entries.isEmpty()) throw new IllegalArgumentException("Empty structure set");
    }
    public Optional<StructureStart<S>> select(long seed, int x, int z, NoiseBiomeResolver<B> biomes,
                                              BiFunction<Integer,Integer,NoiseColumn> column) {
        if (!placement.isStructureChunk(seed,x,z)) return Optional.empty();
        var random = new WorldgenRandom(WorldgenRandom.Algorithm.LEGACY.newInstance(0));
        random.setLargeFeatureSeed(seed,x,z);
        var choices = new ArrayList<>(entries);
        int total = entries.stream().mapToInt(Entry::weight).reduce(0,Math::addExact);
        while (!choices.isEmpty()) {
            int n = choices.size() == 1 ? 0 : random.nextInt(total);
            int i = 0;
            while (n >= choices.get(i).weight) n -= choices.get(i++).weight;
            var entry = choices.remove(i);
            total -= entry.weight;
            var pieces = entry.layout.pieces(new Context<>(x,z,biomes,column,random));
            if (!pieces.isEmpty()) return Optional.of(new StructureStart<>(entry.id,x,z,entry.step,
                    entry.adjustment,pieces,entry.processors));
        }
        return Optional.empty();
    }
}
