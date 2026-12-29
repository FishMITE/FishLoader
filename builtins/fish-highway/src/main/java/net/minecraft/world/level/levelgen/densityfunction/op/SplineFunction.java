package net.minecraft.world.level.levelgen.densityfunction.op;

import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.CompiledSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record SplineFunction(DensityFunction coordinate, List<Point> points) implements DensityFunction {
    public record Point(float location, DensityFunction value, float derivative) {
        public Point {
            Objects.requireNonNull(value);
        }
    }

    public SplineFunction {
        Objects.requireNonNull(coordinate);
        points = List.copyOf(points);
        if (points.isEmpty()) throw new IllegalArgumentException("Missing spline points");
        float previous = Float.NEGATIVE_INFINITY;
        for (var p : points) {
            if (!(previous < p.location)) throw new IllegalArgumentException("Spline locations must increase");
            previous = p.location;
        }
    }

    @Override
    public int domainAxes() {
        int axes = this.coordinate.domainAxes();
        for (Point p : this.points) axes |= p.value.domainAxes();
        return axes;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction coord = rule.rewrite(this.coordinate);
        boolean changed = coord != this.coordinate;
        Point[] rewritten = new Point[this.points.size()];
        for (int i = 0; i < rewritten.length; i++) {
            Point p = this.points.get(i);
            DensityFunction next = rule.rewrite(p.value);
            rewritten[i] = next == p.value ? p : new Point(p.location, next, p.derivative);
            if (next != p.value) changed = true;
        }
        return changed ? new SplineFunction(coord, List.of(rewritten)) : this;
    }

    private static float evalPoint(float v, int n, float[] locs, float[] derivs, float[] edges) {
        if (Float.isNaN(v)) return v;
        int i = 0;
        while (i < n && v >= locs[i]) i++;
        if (i == 0 || i == n) {
            int k = i == 0 ? 0 : n - 1;
            float edge = edges[k];
            return derivs[k] == 0 ? edge : edge + derivs[k] * (v - locs[k]);
        }
        float dx = locs[i] - locs[i - 1], t = (v - locs[i - 1]) / dx;
        float low = edges[i - 1], delta = edges[i] - low;
        float a = derivs[i - 1] * dx - delta, b = -derivs[i] * dx + delta;
        return low + t * delta + t * (1 - t) * (a + t * (b - a));
    }

    @Override
    public float sampleValue(SamplerContext c, int x, int y, int z) {
        float v = this.coordinate.sampleValue(c, x, y, z);
        if (Float.isNaN(v)) return v;
        int n = this.points.size();
        int i = 0;
        while (i < n && v >= this.points.get(i).location) i++;
        if (i == 0 || i == n) {
            Point p = i == 0 ? this.points.getFirst() : this.points.getLast();
            float edge = p.value.sampleValue(c, x, y, z);
            return p.derivative == 0 ? edge : edge + p.derivative * (v - p.location);
        }
        Point left = this.points.get(i - 1), right = this.points.get(i);
        float dx = right.location - left.location, t = (v - left.location) / dx;
        float low = left.value.sampleValue(c, x, y, z), delta = right.value.sampleValue(c, x, y, z) - low;
        float a = left.derivative * dx - delta, b = -right.derivative * dx + delta;
        return low + t * delta + t * (1 - t) * (a + t * (b - a));
    }

    @Override
    public CompiledSampler compileSampler(CompileContext context) {
        CompiledSampler coord = context.compile(this.coordinate);
        int n = this.points.size();
        float[] locs = new float[n];
        float[] derivs = new float[n];
        CompiledSampler[] vals = new CompiledSampler[n];
        for (int i = 0; i < n; i++) {
            Point p = this.points.get(i);
            locs[i] = p.location;
            derivs[i] = p.derivative;
            vals[i] = context.compile(p.value);
        }
        return new CompiledSampler() {
            @Override
            public void sampleVolume(SamplerContext ctx, DensityBuffer outputBuffer, DensityVolume volume) {
                int size = volume.size();
                try (ScopedDensityBuffer coordBuf = ctx.acquireBuffer(volume)) {
                    coord.sampleVolume(ctx, coordBuf, volume);
                    float[] cv = coordBuf.asArrayUnsafe();
                    boolean[] needed = new boolean[n];
                    for (int idx = 0; idx < size; idx++) {
                        float v = cv[idx];
                        if (Float.isNaN(v)) continue;
                        int i = 0;
                        while (i < n && v >= locs[i]) i++;
                        if (i == 0) needed[0] = true;
                        else if (i == n) needed[n - 1] = true;
                        else {
                            needed[i - 1] = true;
                            needed[i] = true;
                        }
                    }
                    ScopedDensityBuffer[] buffers = new ScopedDensityBuffer[n];
                    try {
                        for (int k = 0; k < n; k++) {
                            if (needed[k]) {
                                buffers[k] = ctx.acquireBuffer(volume);
                                vals[k].sampleVolume(ctx, buffers[k], volume);
                            }
                        }
                        float[] out = outputBuffer.asArrayUnsafe();
                        for (int idx = 0; idx < size; idx++) {
                            float v = cv[idx];
                            if (Float.isNaN(v)) {
                                out[idx] = v;
                                continue;
                            }
                            int i = 0;
                            while (i < n && v >= locs[i]) i++;
                            if (i == 0 || i == n) {
                                int k = i == 0 ? 0 : n - 1;
                                float edge = buffers[k].get(idx);
                                out[idx] = derivs[k] == 0 ? edge : edge + derivs[k] * (v - locs[k]);
                            } else {
                                float dx = locs[i] - locs[i - 1], t = (v - locs[i - 1]) / dx;
                                float low = buffers[i - 1].get(idx), delta = buffers[i].get(idx) - low;
                                float a = derivs[i - 1] * dx - delta, b = -derivs[i] * dx + delta;
                                out[idx] = low + t * delta + t * (1 - t) * (a + t * (b - a));
                            }
                        }
                    } finally {
                        for (ScopedDensityBuffer b : buffers) {
                            if (b != null) b.close();
                        }
                    }
                }
            }

            @Override
            public float sampleValue(SamplerContext ctx, int blockX, int blockY, int blockZ) {
                float v = coord.sampleValue(ctx, blockX, blockY, blockZ);
                if (Float.isNaN(v)) return v;
                int i = 0;
                while (i < n && v >= locs[i]) i++;
                if (i == 0 || i == n) {
                    int k = i == 0 ? 0 : n - 1;
                    float edge = vals[k].sampleValue(ctx, blockX, blockY, blockZ);
                    return derivs[k] == 0 ? edge : edge + derivs[k] * (v - locs[k]);
                }
                float dx = locs[i] - locs[i - 1], t = (v - locs[i - 1]) / dx;
                float low = vals[i - 1].sampleValue(ctx, blockX, blockY, blockZ);
                float delta = vals[i].sampleValue(ctx, blockX, blockY, blockZ) - low;
                float a = derivs[i - 1] * dx - delta, b = -derivs[i] * dx + delta;
                return low + t * delta + t * (1 - t) * (a + t * (b - a));
            }
        };
    }
}
