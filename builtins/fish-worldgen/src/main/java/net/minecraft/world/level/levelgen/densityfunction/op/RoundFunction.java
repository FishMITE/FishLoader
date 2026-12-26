package net.minecraft.world.level.levelgen.densityfunction.op;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record RoundFunction(Type type, DensityFunction input, DensityFunction multiple) implements DensityFunction {
    public enum Type { FLOOR, ROUND, CEIL, TRUNCATE }

    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        float v = input.sampleValue(c,x,y,z), m = multiple.sampleValue(c,x,y,z);
        if (m == 0) return v;
        float units = v / m;
        return m * switch (type) {
            case FLOOR -> (float) Math.floor(units);
            case ROUND -> Math.round(units);
            case CEIL -> (float) Math.ceil(units);
            case TRUNCATE -> (float) (units > 0 ? Math.floor(units) : Math.ceil(units));
        };
    }
}
