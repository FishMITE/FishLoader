package net.minecraft.world.level.levelgen;

import net.minecraft.util.RandomSource;
import java.util.Objects;

/** Placement streams read the high bits of separate draws even on Xoroshiro. */
public final class WorldgenRandom extends LegacyRandomSource {
    public enum Algorithm {
        LEGACY, XOROSHIRO;
        public RandomSource newInstance(long seed) {
            return this == LEGACY ? new LegacyRandomSource(seed) : new XoroshiroRandomSource(seed);
        }
    }

    private final RandomSource source;
    private int count;

    public WorldgenRandom(RandomSource source) {
        super(0);
        this.source = Objects.requireNonNull(source);
    }

    public int getCount() { return count; }
    @Override public void setSeed(long seed) { source.setSeed(seed); }
    @Override public RandomSource fork() { return source.fork(); }
    @Override public PositionalRandomFactory forkPositional() { return source.forkPositional(); }

    @Override public int next(int bits) {
        count++;
        return source instanceof LegacyRandomSource legacy ? legacy.next(bits) : (int) (source.nextLong() >>> (64 - bits));
    }

    public long setDecorationSeed(long seed, int x, int z) {
        setSeed(seed);
        long result = x * (nextLong() | 1) + z * (nextLong() | 1) ^ seed;
        setSeed(result);
        return result;
    }

    public void setFeatureSeed(long seed, int index, int step) { setSeed(seed + index + 10000 * step); }

    public void setLargeFeatureSeed(long seed, int chunkX, int chunkZ) {
        setSeed(seed);
        setSeed(seed ^ chunkX * nextLong() ^ chunkZ * nextLong());
    }

    public void setLargeFeatureWithSalt(long seed, int chunkX, int chunkZ, int salt) {
        setSeed(chunkX * 341873128712L + chunkZ * 132897987541L + seed + salt);
    }

    public static WorldgenRandom forCarver(long seed, int index, int chunkX, int chunkZ) {
        var result = new WorldgenRandom(new LegacyRandomSource(0));
        result.setLargeFeatureSeed(seed + index, chunkX, chunkZ);
        return result;
    }
}
