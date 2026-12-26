package net.minecraft.world.level.levelgen.synth;

import net.minecraft.util.RandomSource;

public abstract class GradientNoise implements Noise {
    private static final int[][] GRADIENTS = {
            {1,1,0}, {-1,1,0}, {1,-1,0}, {-1,-1,0},
            {1,0,1}, {-1,0,1}, {1,0,-1}, {-1,0,-1},
            {0,1,1}, {0,-1,1}, {0,1,-1}, {0,-1,-1},
            {1,1,0}, {0,-1,1}, {-1,1,0}, {0,-1,-1}
    };
    final double ox, oy, oz;
    private final byte[] permutation = new byte[256];

    GradientNoise(RandomSource random, boolean discard) {
        double scale = discard ? 0 : 256;
        ox = random.nextDouble() * scale;
        oy = random.nextDouble() * scale;
        oz = random.nextDouble() * scale;
        for (int i = 0; i < 256; i++) permutation[i] = (byte) i;
        for (int i = 0; i < 256; i++) {
            int j = i + random.nextInt(256 - i);
            byte temp = permutation[j];
            permutation[j] = permutation[i];
            permutation[i] = temp;
        }
    }

    final int perm(int i) { return permutation[i & 255] & 255; }

    static float dot(int index, float x, float y, float z) {
        int[] g = GRADIENTS[index & 15];
        return x * g[0] + y * g[1] + z * g[2];
    }

    static double corner(int index, double x, double y, double z, double radius) {
        double t = radius - x*x - y*y - z*z;
        if (t < 0) return 0;
        int[] g = GRADIENTS[index % 12];
        t *= t;
        return t * t * (x * g[0] + y * g[1] + z * g[2]);
    }
}
