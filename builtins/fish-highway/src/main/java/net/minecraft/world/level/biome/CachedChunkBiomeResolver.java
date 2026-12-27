package net.minecraft.world.level.biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** One 16-cube. Fetches a one-quart margin, never a neighboring terrain chunk. */
public final class CachedChunkBiomeResolver<T> {
    private final int x0, y0, z0;
    private final BiomeManager<T> zoom;
    private final T uniform;

    public CachedChunkBiomeResolver(int sectionX, int sectionY, int sectionZ,
                                    NoiseBiomeResolver<T> source, long zoomSeed) {
        x0 = sectionX * 16;
        y0 = sectionY * 16;
        z0 = sectionZ * 16;
        int a = sectionX*4-1, b = sectionY*4-1, d = sectionZ*4-1;
        var margin = new ArrayList<T>(216);
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) for (int y = 0; y < 6; y++) {
            margin.add(Objects.requireNonNull(source.getNoiseBiome(a+x,b+y,d+z), "Missing adjacent noise biome"));
        }
        T first = margin.getFirst();
        uniform = margin.stream().allMatch(value -> value == first) ? first : null;
        zoom = new BiomeManager<>((x,y,z) -> margin.get(((x-a)*6 + z-d)*6 + y-b), zoomSeed);
    }

    /** Absolute quart queries within one 4x4x4 section. */
    public static <T> NoiseBiomeResolver<T> noiseSection(int sectionX, int sectionY, int sectionZ,
                                                         NoiseBiomeResolver<T> source) {
        int a = sectionX*4, b = sectionY*4, d = sectionZ*4;
        var samples = new ArrayList<T>(64);
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) for (int y = 0; y < 4; y++) {
            samples.add(Objects.requireNonNull(source.getNoiseBiome(a+x,b+y,d+z)));
        }
        return (x,y,z) -> samples.get((Objects.checkIndex(x-a,4)*4 + Objects.checkIndex(z-d,4))*4
                + Objects.checkIndex(y-b,4));
    }

    /** Same Y-fastest order as DensityVolume. */
    public List<T> fillSection() {
        if (uniform != null) return java.util.Collections.nCopies(4096,uniform);
        var result = new ArrayList<T>(4096);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
            result.add(zoom.getBiome(x0+x,y0+y,z0+z));
        }
        return List.copyOf(result);
    }
}
