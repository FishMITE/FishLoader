package net.minecraft.world.level.levelgen.densityfunction.op.upscale;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public final class UpscaleFunction implements DensityFunction {
    public enum Mode { NEAREST_NEIGHBOR, INTERPOLATE_LINEAR, INTERPOLATE_COSINE, INTERPOLATE_CUBIC, B_SPLINE_CUBIC }

    public record Axis(Mode mode, int cellSize) {
        public Axis {
            if (cellSize < 1 || cellSize > 64) throw new IllegalArgumentException("cell_size outside [1,64]");
            java.util.Objects.requireNonNull(mode);
        }

        private float[] coefficients(float t) {
            float t2 = t*t, t3 = t2*t, u = 1-t;
            return switch (mode) {
                case NEAREST_NEIGHBOR -> new float[]{1};
                case INTERPOLATE_LINEAR -> new float[]{u,t};
                case INTERPOLATE_COSINE -> {
                    // Reproduce Mth.cos's quantized sine table without loading the game.
                    double units = 10430.378350470453;
                    int i = (int) ((float) Math.PI * t * units + 16384.5) & 65535;
                    float a = -((float) Math.sin(i / units) - 1) / 2;
                    yield new float[]{1-a,a};
                }
                case INTERPOLATE_CUBIC -> new float[]{-0.5f*t3+t2-0.5f*t, 1.5f*t3-2.5f*t2+1,
                        -1.5f*t3+2*t2+0.5f*t, 0.5f*t3-0.5f*t2};
                case B_SPLINE_CUBIC -> new float[]{u*u*u/6, (3*t3-6*t2+4)/6, (-3*t3+3*t2+3*t+1)/6, t3/6};
            };
        }

        private float[][] table() {
            float[][] weights = new float[cellSize][];
            for (int i = 0; i < cellSize; i++) {
                weights[i] = i == 0 && mode != Mode.B_SPLINE_CUBIC ? new float[]{1} : coefficients((float) i / cellSize);
            }
            return weights;
        }
    }

    private final DensityFunction input;
    private final float[][] wx, wy, wz;

    public UpscaleFunction(DensityFunction input, Axis x, Axis y, Axis z) {
        this.input = input.cached();
        wx = x.table();
        wy = y.table();
        wz = z.table();
    }

    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        int dx = Math.floorMod(x, wx.length), dy = Math.floorMod(y, wy.length), dz = Math.floorMod(z, wz.length);
        float[] a = wx[dx], b = wy[dy], d = wz[dz];
        int startX = x - dx - (a.length == 4 ? wx.length : 0);
        int startY = y - dy - (b.length == 4 ? wy.length : 0);
        int startZ = z - dz - (d.length == 4 ? wz.length : 0);
        // The 26.4 point sampler reduces X, then Z, then Y.
        float sum = 0;
        for (int j = 0; j < b.length; j++) {
            float plane = 0;
            for (int k = 0; k < d.length; k++) {
                float row = 0;
                for (int i = 0; i < a.length; i++) {
                    float value = a[i] * input.sampleValue(c, startX+i*wx.length, startY+j*wy.length, startZ+k*wz.length);
                    row = i == 0 ? value : row + value;
                }
                plane = k == 0 ? d[k]*row : plane + d[k]*row;
            }
            sum = j == 0 ? b[j]*plane : sum + b[j]*plane;
        }
        return sum;
    }
}
