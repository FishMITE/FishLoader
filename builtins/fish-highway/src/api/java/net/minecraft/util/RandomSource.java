package net.minecraft.util;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

public interface RandomSource {
    static RandomSource create() { return create(RandomSupport.generateUniqueSeed()); }

    static RandomSource create(long seed) { return new LegacyRandomSource(seed); }

    static RandomSource createThreadLocalInstance(long seed) { return new SingleThreadedRandomSource(seed); }

    RandomSource fork();
    PositionalRandomFactory forkPositional();
    void setSeed(long seed);
    int nextInt();
    int nextInt(int bound);
    long nextLong();
    float nextFloat();
    double nextDouble();
    boolean nextBoolean();
    double nextGaussian();

    default int nextIntBetweenInclusive(int min, int maxInclusive) { return min + nextInt(maxInclusive - min + 1); }
    default int nextInt(int origin, int bound) {
        if (origin >= bound) throw new IllegalArgumentException("Invalid range");
        return origin + nextInt(bound - origin);
    }
    default double triangle(double mean, double spread) { return mean + spread * (nextDouble() - nextDouble()); }
    default float triangle(float mean, float spread) { return mean + spread * (nextFloat() - nextFloat()); }

    default void consumeCount(int count) {
        for (int i = 0; i < count; i++) nextInt();
    }
}
