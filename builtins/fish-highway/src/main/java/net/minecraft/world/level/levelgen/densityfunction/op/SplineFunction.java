package net.minecraft.world.level.levelgen.densityfunction.op;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import java.util.List;

public record SplineFunction(DensityFunction coordinate, List<Point> points) implements DensityFunction {
    public record Point(float location, DensityFunction value, float derivative) {}

    public SplineFunction {
        points = List.copyOf(points);
        if (points.isEmpty()) throw new IllegalArgumentException("Missing spline points");
        float previous = Float.NEGATIVE_INFINITY;
        for (var p : points) {
            if (!(previous < p.location)) throw new IllegalArgumentException("Spline locations must increase");
            previous = p.location;
        }
    }

    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        float v = coordinate.sampleValue(c,x,y,z);
        if (Float.isNaN(v)) return v;
        int i = 0;
        while (i < points.size() && v >= points.get(i).location) i++;
        if (i == 0 || i == points.size()) {
            Point p = i == 0 ? points.getFirst() : points.getLast();
            float edge = p.value.sampleValue(c,x,y,z);
            return p.derivative == 0 ? edge : edge + p.derivative * (v - p.location);
        }
        Point left = points.get(i-1), right = points.get(i);
        float dx = right.location - left.location, t = (v - left.location) / dx;
        float low = left.value.sampleValue(c,x,y,z), delta = right.value.sampleValue(c,x,y,z) - low;
        float a = left.derivative * dx - delta, b = -right.derivative * dx + delta;
        return low + t * delta + t * (1-t) * (a + t * (b-a));
    }
}
