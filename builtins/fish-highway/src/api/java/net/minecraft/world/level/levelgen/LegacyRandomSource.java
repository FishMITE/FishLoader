package net.minecraft.world.level.levelgen;

import net.minecraft.util.RandomSource;

/** Mutable stream for a single caller. Positional factories may be shared. */
public class LegacyRandomSource implements BitRandomSource {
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

    public double nextGaussian() { return gaussian.nextGaussian(); }

    public RandomSource fork() { return new LegacyRandomSource(nextLong()); }
    public PositionalRandomFactory forkPositional() { return new LegacyPositionalRandomFactory(nextLong()); }

    public record LegacyPositionalRandomFactory(long seed) implements PositionalRandomFactory {
        public RandomSource at(int x, int y, int z) {
            return fromSeed(seed ^ PositionalRandomFactory.positionSeed(x, y, z));
        }
        public RandomSource fromSeed(long value) { return new LegacyRandomSource(value); }
        public RandomSource fromHashOf(String name) { return fromSeed(seed ^ name.hashCode()); }
    }
}
