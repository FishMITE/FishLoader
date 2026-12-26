package net.minecraft.world.level.biome;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

/** Expects an already obfuscated zoom seed. Noise biome coordinates are in quarts. */
public record BiomeManager<T>(NoiseBiomeResolver<T> source, long biomeZoomSeed) implements NoiseBiomeResolver<T> {
    public BiomeManager { Objects.requireNonNull(source); }

    public static long obfuscateSeed(long seed) {
        try {
            byte[] bytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(seed).array();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return ByteBuffer.wrap(digest).order(ByteOrder.LITTLE_ENDIAN).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override public T getNoiseBiome(int x, int y, int z) { return source.getNoiseBiome(x,y,z); }

    public T getBiome(int x, int y, int z) {
        int px = (x-2) >> 2, py = (y-2) >> 2, pz = (z-2) >> 2;
        double fx = ((x-2)&3) / 4d, fy = ((y-2)&3) / 4d, fz = ((z-2)&3) / 4d;
        double best = Double.POSITIVE_INFINITY;
        int corner = 0;
        for (int i = 0; i < 8; i++) {
            int a = i >> 2, b = (i >> 1)&1, d = i&1;
            long r = mix(biomeZoomSeed,px+a,py+b,pz+d);
            double dx = fx-a + jitter(r);
            r = next(r,biomeZoomSeed);
            double dy = fy-b + jitter(r);
            double dz = fz-d + jitter(next(r,biomeZoomSeed));
            double distance = dz*dz + dy*dy + dx*dx;
            if (distance < best) {
                best = distance;
                corner = i;
            }
        }
        return source.getNoiseBiome(px+(corner>>2), py+((corner>>1)&1), pz+(corner&1));
    }

    private static long next(long r, long salt) { return r * (r * 6364136223846793005L + 1442695040888963407L) + salt; }

    private static long mix(long r, int x, int y, int z) {
        for (int i = 0; i < 2; i++) r = next(next(next(r,x),y),z);
        return r;
    }

    private static double jitter(long r) { return (((r >> 24) & 1023) / 1024d - 0.5) * 0.9; }
}
