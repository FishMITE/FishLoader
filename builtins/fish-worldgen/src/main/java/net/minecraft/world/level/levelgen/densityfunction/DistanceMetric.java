package net.minecraft.world.level.levelgen.densityfunction;

public enum DistanceMetric {
    EUCLIDEAN, EUCLIDEAN_SQUARED, MANHATTAN, CHEBYSHEV;

    public float compute(float x, float y, float z) {
        return switch (this) {
            case EUCLIDEAN -> (float) Math.sqrt(x*x + y*y + z*z);
            case EUCLIDEAN_SQUARED -> x*x + y*y + z*z;
            case MANHATTAN -> Math.abs(x) + Math.abs(y) + Math.abs(z);
            case CHEBYSHEV -> Math.max(Math.max(Math.abs(x), Math.abs(y)), Math.abs(z));
        };
    }
}
