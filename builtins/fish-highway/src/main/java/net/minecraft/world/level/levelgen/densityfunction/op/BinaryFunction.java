package net.minecraft.world.level.levelgen.densityfunction.op;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Constant;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record BinaryFunction(Type type, DensityFunction left, DensityFunction right) implements DensityFunction {
    public enum Type { ADD, SUB, MUL, DIV, MIN, MAX }

    @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
        float a = left.sampleValue(c,x,y,z);
        if (type == Type.MUL || type == Type.DIV) {
            boolean constantLeft = left instanceof Leaf(Constant ignored);
            if (!constantLeft && right instanceof Leaf(Constant(float b))) {
                return a * (type == Type.DIV ? 1 / b : b);
            }
            if (!constantLeft && a == 0) return 0;
        }
        float b = right.sampleValue(c,x,y,z);
        return switch (type) {
            case ADD -> a+b;
            case SUB -> a-b;
            case MUL -> a*b;
            case DIV -> a/b;
            case MIN -> Math.min(a,b);
            case MAX -> Math.max(a,b);
        };
    }
}
