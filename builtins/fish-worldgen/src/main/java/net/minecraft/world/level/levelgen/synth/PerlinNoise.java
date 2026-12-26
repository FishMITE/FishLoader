package net.minecraft.world.level.levelgen.synth;

import net.minecraft.util.RandomSource;

/** Smearing changes the gradient displacement but leaves the interpolation weights intact. */
public final class PerlinNoise extends GradientNoise {
    private final double smear;

    public PerlinNoise(RandomSource random) { this(random, 0); }

    PerlinNoise(RandomSource random, double smear) {
        super(random, false);
        this.smear = smear;
    }

    private static double wrap(double value) {
        return value - Math.floor(value / 33554432 + 0.5) * 33554432;
    }

    private static float fade(float t) { return t*t*t * (t * (t * 6 - 15) + 10); }
    private static float lerp(float t, float a, float b) { return a + t * (b - a); }

    private float row(int a, int b, int z, float x, float y, float dz, float t) {
        return lerp(t, dot(perm(a + z), x, y, dz), dot(perm(b + z), x - 1, y, dz));
    }

    @Override public float get(double x, double y, double z) {
        double u = wrap(x) + ox, v = wrap(y) + oy, w = wrap(z) + oz;
        int ix = (int) Math.floor(u), iy = (int) Math.floor(v), iz = (int) Math.floor(w);
        float dx = (float) (u - ix), dz = (float) (w - iz);
        double dy = v - iy;
        float tx = fade(dx), ty = fade((float) dy), tz = fade(dz);
        if (smear != 0) {
            double limit = y >= 0 && y < dy ? y : dy;
            dy -= Math.floor(limit / smear + 1e-7f) * smear;
        }
        float h = (float) dy;
        int a = perm(ix) + iy, b = perm(ix + 1) + iy;
        int a0 = perm(a), b0 = perm(b), a1 = perm(a + 1), b1 = perm(b + 1);
        return lerp(tz,
                lerp(ty, row(a0,b0,iz,dx,h,dz,tx), row(a1,b1,iz,dx,h-1,dz,tx)),
                lerp(ty, row(a0,b0,iz+1,dx,h,dz-1,tx), row(a1,b1,iz+1,dx,h-1,dz-1,tx)));
    }
}
