package net.minecraft.world.level.levelgen.densityfunction.op;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record UnaryFunction(Type type, DensityFunction input) implements DensityFunction {
    public enum Type { ABS, SQUARE, CUBE, SQRT, HALF_NEGATIVE, QUARTER_NEGATIVE, RECIPROCAL, NEGATE, SQUEEZE, LOG, SIGN }

    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        float v = input.sampleValue(c,x,y,z);
        return switch (type) {
            case ABS -> Math.abs(v);
            case SQUARE -> v*v;
            case CUBE -> v*v*v;
            case SQRT -> (float) Math.sqrt(v);
            case HALF_NEGATIVE -> v > 0 ? v : v * 0.5f;
            case QUARTER_NEGATIVE -> v > 0 ? v : v * 0.25f;
            case RECIPROCAL -> 1 / v;
            case NEGATE -> -v;
            case SQUEEZE -> {
                float t = Math.clamp(v, -1, 1);
                yield t / 2 - t*t*t / 24;
            }
            case LOG -> (float) Math.log(v);
            case SIGN -> Math.signum(v);
        };
    }
}
