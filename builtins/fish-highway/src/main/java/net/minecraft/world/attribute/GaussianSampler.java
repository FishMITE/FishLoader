package net.minecraft.world.attribute;

import net.minecraft.world.phys.Vec3;

public class GaussianSampler {
    private static final int GAUSSIAN_SAMPLE_RADIUS = 2;
    private static final int GAUSSIAN_SAMPLE_BREADTH = 6;
    private static final double[] GAUSSIAN_SAMPLE_KERNEL = new double[]{0.0, 1.0, 4.0, 6.0, 4.0, 1.0, 0.0};

    public static void sample(Vec3 position, GaussianSampler.Accumulator accumulator) {
        position = position.subtract(new Vec3(0.5, 0.5, 0.5));
        int integralX = (int)Math.floor(position.x);
        int integralY = (int)Math.floor(position.y);
        int integralZ = (int)Math.floor(position.z);
        double relativeX = position.x - integralX;
        double relativeY = position.y - integralY;
        double relativeZ = position.z - integralZ;

        for (int z = 0; z < GAUSSIAN_SAMPLE_BREADTH; z++) {
            double weightZ = lerp(relativeZ, GAUSSIAN_SAMPLE_KERNEL[z + 1], GAUSSIAN_SAMPLE_KERNEL[z]);
            int sampleZ = integralZ - GAUSSIAN_SAMPLE_RADIUS + z;

            for (int x = 0; x < GAUSSIAN_SAMPLE_BREADTH; x++) {
                double weightX = lerp(relativeX, GAUSSIAN_SAMPLE_KERNEL[x + 1], GAUSSIAN_SAMPLE_KERNEL[x]);
                int sampleX = integralX - GAUSSIAN_SAMPLE_RADIUS + x;

                for (int y = 0; y < GAUSSIAN_SAMPLE_BREADTH; y++) {
                    double weightY = lerp(relativeY, GAUSSIAN_SAMPLE_KERNEL[y + 1], GAUSSIAN_SAMPLE_KERNEL[y]);
                    int sampleY = integralY - GAUSSIAN_SAMPLE_RADIUS + y;
                    double sampleWeight = weightX * weightY * weightZ;
                    accumulator.accumulate(sampleX, sampleY, sampleZ, sampleWeight);
                }
            }
        }
    }

    private static double lerp(double t, double a, double b) { return a + t * (b - a); }

    @FunctionalInterface
    public interface Accumulator {
        void accumulate(int sampleX, int sampleY, int sampleZ, double weight);
    }
}
