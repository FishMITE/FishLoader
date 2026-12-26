package net.minecraft.world.level.levelgen;

import net.minecraft.util.RandomSource;

public final class MarsagliaPolarGaussian {
    private final RandomSource source;
    private double spare = Double.NaN;

    public MarsagliaPolarGaussian(RandomSource source) { this.source = source; }
    public void reset() { spare = Double.NaN; }

    public double nextGaussian() {
        if (!Double.isNaN(spare)) {
            double result = spare;
            spare = Double.NaN;
            return result;
        }
        double x, y, radius;
        do {
            x = source.nextDouble() * 2 - 1;
            y = source.nextDouble() * 2 - 1;
            radius = x * x + y * y;
        } while (radius >= 1 || radius == 0);
        double scale = Math.sqrt(-2 * Math.log(radius) / radius);
        spare = y * scale;
        return x * scale;
    }
}
