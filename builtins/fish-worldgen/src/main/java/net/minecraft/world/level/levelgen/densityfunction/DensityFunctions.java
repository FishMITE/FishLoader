package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Objects;
import net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.UnaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;

/** Absolute-coordinate generators. No registry or active game world is required. */
public final class DensityFunctions {
    private DensityFunctions() {}

    public enum Axis { X, Y, Z }
    public enum Tiling { CLAMP_TO_EDGE, REPEAT, MIRRORED_REPEAT }

    private static void checkValue(float value) {
        if (!(Math.abs(value) <= 1_000_000f)) throw new IllegalArgumentException("Invalid density " + value);
    }

    public record Constant(float value) implements DensitySampler {
        public Constant { checkValue(value); }

        @Override public float sampleValue(int x, int y, int z) { return value; }
    }

    public record Gradient(Axis axis, Tiling tiling, int fromCoordinate, int toCoordinate,
                           float fromValue, float toValue) implements DensitySampler {
        public Gradient {
            Objects.requireNonNull(axis);
            Objects.requireNonNull(tiling);
            if (fromCoordinate == toCoordinate) throw new IllegalArgumentException("$.from_coordinate equals $.to_coordinate");
            checkValue(fromValue);
            checkValue(toValue);
        }

        public Gradient(Axis axis, int fromCoordinate, int toCoordinate, float fromValue, float toValue) {
            this(axis, Tiling.CLAMP_TO_EDGE, fromCoordinate, toCoordinate, fromValue, toValue);
        }

        @Override public float sampleValue(int x, int y, int z) {
            int coordinate = switch (axis) {
                case X -> x;
                case Y -> y;
                case Z -> z;
            };
            long span = (long) toCoordinate - fromCoordinate;
            long delta = (long) coordinate - fromCoordinate;
            long relative = switch (tiling) {
                case CLAMP_TO_EDGE -> Math.clamp(delta, Math.min(0L, span), Math.max(0L, span));
                case REPEAT -> Math.floorMod(delta, span);
                case MIRRORED_REPEAT -> {
                    long local = Math.floorMod(delta, span);
                    yield (Math.floorDiv(delta, span) & 1) == 0 ? local : span - local;
                }
            };
            return fromValue + relative * ((toValue - fromValue) / span);
        }
    }

    public static DensityFunction constant(float value) { return new DensityFunction.Leaf(new Constant(value)); }
    public static DensityFunction zero() { return constant(0); }
    public static DensityFunction cache(DensityFunction input) { return input.cached(); }

    public static DensityFunction yClampedGradient(int fromY, int toY, float fromValue, float toValue) {
        return new DensityFunction.Leaf(new Gradient(Axis.Y, fromY, toY, fromValue, toValue));
    }

    public static DensityFunction clamp(DensityFunction input, float min, float max) {
        if (min > max) throw new IllegalArgumentException("Inverted clamp");
        return (c,x,y,z) -> Math.clamp(input.sampleValue(c,x,y,z), min, max);
    }

    public static DensityFunction pow(DensityFunction base, DensityFunction exponent) {
        if (!(base instanceof DensityFunction.Leaf(Constant ignored))
                && exponent instanceof DensityFunction.Leaf(Constant(float power))) {
            float magnitude = Math.abs(power);
            DensityFunction special = null;
            if (magnitude == 0.5f) special = sqrt(base);
            if (magnitude == 1) special = base;
            if (magnitude == 2) special = square(base);
            if (magnitude == 3) special = cube(base);
            if (special != null) return power < 0 ? reciprocal(special) : special;
        }
        return (c,x,y,z) -> (float) Math.pow(base.sampleValue(c,x,y,z), exponent.sampleValue(c,x,y,z));
    }

    public static DensityFunction abs(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.ABS, input);
    }

    public static DensityFunction square(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.SQUARE, input);
    }

    public static DensityFunction cube(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.CUBE, input);
    }

    public static DensityFunction sqrt(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.SQRT, input);
    }

    public static DensityFunction halfNegative(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.HALF_NEGATIVE, input);
    }

    public static DensityFunction quarterNegative(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.QUARTER_NEGATIVE, input);
    }

    public static DensityFunction reciprocal(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.RECIPROCAL, input);
    }

    public static DensityFunction negate(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.NEGATE, input);
    }

    public static DensityFunction squeeze(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.SQUEEZE, input);
    }

    public static DensityFunction log(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.LOG, input);
    }

    public static DensityFunction sign(DensityFunction input) {
        return new UnaryFunction(UnaryFunction.Type.SIGN, input);
    }

    public static DensityFunction add(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.ADD, a, b);
    }

    public static DensityFunction sub(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.SUB, a, b);
    }

    public static DensityFunction mul(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.MUL, a, b);
    }

    public static DensityFunction div(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.DIV, a, b);
    }

    public static DensityFunction min(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.MIN, a, b);
    }

    public static DensityFunction max(DensityFunction a, DensityFunction b) {
        return new BinaryFunction(BinaryFunction.Type.MAX, a, b);
    }

    private static DensityFunction upscale(DensityFunction input, UpscaleFunction.Mode mode, int xz, int y) {
        var horizontal = new UpscaleFunction.Axis(mode, xz);
        return new UpscaleFunction(input, horizontal, new UpscaleFunction.Axis(mode, y), horizontal);
    }

    public static DensityFunction nearestNeighborUpscale(DensityFunction input, int xz, int y) {
        return upscale(input, UpscaleFunction.Mode.NEAREST_NEIGHBOR, xz, y);
    }

    public static DensityFunction linearUpscale(DensityFunction input, int xz, int y) {
        return upscale(input, UpscaleFunction.Mode.INTERPOLATE_LINEAR, xz, y);
    }

    public static DensityFunction cubicUpscale(DensityFunction input, int xz, int y) {
        return upscale(input, UpscaleFunction.Mode.INTERPOLATE_CUBIC, xz, y);
    }

    public static DensityFunction cubicBSplineUpscale(DensityFunction input, int xz, int y) {
        return upscale(input, UpscaleFunction.Mode.B_SPLINE_CUBIC, xz, y);
    }
}
