package net.minecraft.world.level.levelgen;

import net.minecraft.util.RandomSource;

/** Mutable stream for a single caller. Positional factories may be shared. */
public class LegacyRandomSource implements RandomSource {
    private static final long MULTIPLIER = 0x5deece66dL, MASK = (1L << 48) - 1;
    private long state;
    private final MarsagliaPolarGaussian gaussian = new MarsagliaPolarGaussian(this);

    public LegacyRandomSource(long seed) { state = (seed ^ MULTIPLIER) & MASK; }

    public void setSeed(long seed) {
        gaussian.reset();
        state = (seed ^ MULTIPLIER) & MASK;
    }

    public int next(int bits) {
        state = (state * MULTIPLIER + 11) & MASK;
        return (int) (state >>> (48 - bits));
    }

    public long nextLong() { return ((long) next(32) << 32) + next(32); }
    public int nextInt() { return next(32); }
    public boolean nextBoolean() { return next(1) != 0; }
    public float nextFloat() { return next(24) * 0x1p-24f; }
    public double nextDouble() { return (((long) next(26) << 27) + next(27)) * 0x1p-53; }

    public int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("Expected positive bound");
        if ((bound & (bound - 1)) == 0) return (int) ((long) next(31) * bound >>> 31);
        int sample, result;
        do {
            sample = next(31);
            result = sample % bound;
        } while (sample - result + (bound - 1) < 0);
        return result;
    }

    public double nextGaussian() { return gaussian.nextGaussian(); }

    public RandomSource fork() { return new LegacyRandomSource(nextLong()); }
    public PositionalRandomFactory forkPositional() { return new Factory(nextLong()); }

    private record Factory(long seed) implements PositionalRandomFactory {
        public RandomSource at(int x, int y, int z) {
            return fromSeed(seed ^ PositionalRandomFactory.positionSeed(x, y, z));
        }
        public RandomSource fromSeed(long value) { return new LegacyRandomSource(value); }
        public RandomSource fromHashOf(String name) { return fromSeed(seed ^ name.hashCode()); }
    }
}
