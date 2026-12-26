package net.minecraft.world.level.levelgen;

import net.minecraft.util.RandomSource;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class XoroshiroRandomSource implements RandomSource {
    private static final long GOLD = 0x9e3779b97f4a7c15L, SILVER = 0x6a09e667f3bcc909L;
    private long lo, hi;
    private final MarsagliaPolarGaussian gaussian = new MarsagliaPolarGaussian(this);

    public XoroshiroRandomSource(long seed) { setSeed(seed); }
    public XoroshiroRandomSource(long low, long high) { setPair(low, high); }

    private void setPair(long low, long high) {
        lo = (low | high) == 0 ? GOLD : low;
        hi = (low | high) == 0 ? SILVER : high;
    }

    public void setSeed(long seed) {
        gaussian.reset();
        setPair(mix(seed ^ SILVER), mix((seed ^ SILVER) + GOLD));
    }

    private static long mix(long x) {
        x = (x ^ x >>> 30) * 0xbf58476d1ce4e5b9L;
        x = (x ^ x >>> 27) * 0x94d049bb133111ebL;
        return x ^ x >>> 31;
    }

    public long nextLong() {
        long result = Long.rotateLeft(lo + hi, 17) + lo;
        hi ^= lo;
        lo = Long.rotateLeft(lo, 49) ^ hi ^ (hi << 21);
        hi = Long.rotateLeft(hi, 28);
        return result;
    }

    public int nextInt() { return (int) nextLong(); }
    public boolean nextBoolean() { return (nextLong() & 1) != 0; }
    public float nextFloat() { return (nextLong() >>> 40) * 0x1p-24f; }
    public double nextDouble() { return (nextLong() >>> 11) * 0x1p-53; }

    public int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("Expected positive bound");
        long product;
        do {
            product = Integer.toUnsignedLong(nextInt()) * bound;
        } while ((product & 0xffffffffL) < Integer.remainderUnsigned(-bound, bound));
        return (int) (product >>> 32);
    }

    public double nextGaussian() { return gaussian.nextGaussian(); }

    public RandomSource fork() { return new XoroshiroRandomSource(nextLong(), nextLong()); }
    public PositionalRandomFactory forkPositional() { return new Factory(nextLong(), nextLong()); }

    private record Factory(long lo, long hi) implements PositionalRandomFactory {
        public RandomSource at(int x, int y, int z) {
            return new XoroshiroRandomSource(lo ^ PositionalRandomFactory.positionSeed(x, y, z), hi);
        }
        public RandomSource fromSeed(long seed) { return new XoroshiroRandomSource(lo ^ seed, hi ^ seed); }
        public RandomSource fromHashOf(String name) {
            try {
                var digest = MessageDigest.getInstance("MD5");
                var bytes = ByteBuffer.wrap(digest.digest(name.getBytes(StandardCharsets.UTF_8)));
                return new XoroshiroRandomSource(lo ^ bytes.getLong(), hi ^ bytes.getLong());
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
