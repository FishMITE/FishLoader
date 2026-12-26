package net.minecraft.world.level.levelgen.synth;

import net.minecraft.util.RandomSource;

public final class SimplexNoise extends GradientNoise {
    private static final double SKEW = (Math.sqrt(3) - 1) / 2, UNSKEW = (3 - Math.sqrt(3)) / 6;

    public SimplexNoise(RandomSource random) { this(random, false); }
    public SimplexNoise(RandomSource random, boolean discardOffset) { super(random, discardOffset); }

    @Override public float get(double x, double y) {
        x += ox;
        y += oy;
        double skew = (x + y) * SKEW;
        int i = (int) Math.floor(x + skew), j = (int) Math.floor(y + skew);
        double shift = (i + j) * UNSKEW;
        x -= i - shift;
        y -= j - shift;
        int a = x > y ? 1 : 0, b = 1 - a;
        double first = corner(perm(i + perm(j)), x, y, 0, 0.5);
        double middle = corner(perm(i+a + perm(j+b)), x-a+UNSKEW, y-b+UNSKEW, 0, 0.5);
        double last = corner(perm(i+1 + perm(j+1)), x-1+2*UNSKEW, y-1+2*UNSKEW, 0, 0.5);
        return (float) (70 * (first + middle + last));
    }

    private double vertex(int i, int j, int k, double x, double y, double z) {
        return corner(perm(i + perm(j + perm(k))), x, y, z, 0.6);
    }

    @Override public float get(double x, double y, double z) {
        x += ox;
        y += oy;
        z += oz;
        double skew = (x + y + z) * (1.0 / 3);
        int i = (int) Math.floor(x + skew), j = (int) Math.floor(y + skew), k = (int) Math.floor(z + skew);
        double shift = (i + j + k) * (1.0 / 6);
        x -= i - shift;
        y -= j - shift;
        z -= k - shift;
        // Descending axis order, ties prefer X then Y then Z.
        int a = x >= y && x >= z ? 1 : 0, b = y > x && y >= z ? 1 : 0, c = 1 - a - b;
        int d = x < y && x < z ? 0 : 1, e = y <= x && y < z ? 0 : 1, f = 2 - d - e;
        double sum = vertex(i,j,k,x,y,z);
        sum += vertex(i+a,j+b,k+c,x-a+1.0/6,y-b+1.0/6,z-c+1.0/6);
        sum += vertex(i+d,j+e,k+f,x-d+1.0/3,y-e+1.0/3,z-f+1.0/3);
        sum += vertex(i+1,j+1,k+1,x-1+0.5,y-1+0.5,z-1+0.5);
        return (float) (32 * sum);
    }
}
