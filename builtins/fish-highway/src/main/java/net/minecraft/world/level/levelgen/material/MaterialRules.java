package net.minecraft.world.level.levelgen.material;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

public final class MaterialRules {
    private MaterialRules() {}

    public record Context(int x, int y, int z, int stoneAbove, int stoneBelow, int waterHeight,
                          int gradientX, int gradientZ, Object biome,
                          int surfaceDepth, double surfaceSecondary, int preliminarySurface) {
        public Context(int x, int y, int z, int stoneAbove, int stoneBelow, int waterHeight,
                       int gradientX, int gradientZ, Object biome) {
            this(x, y, z, stoneAbove, stoneBelow, waterHeight, gradientX, gradientZ, biome,
                    3, 0.0, Integer.MIN_VALUE);
        }
        public boolean steep() { return Math.max(Math.abs(gradientX), Math.abs(gradientZ)) >= 4; }
        public boolean dry() { return waterHeight == Integer.MIN_VALUE || y >= waterHeight; }
        public boolean hole() { return surfaceDepth <= 0; }
        public boolean abovePreliminarySurface() { return preliminarySurface != Integer.MIN_VALUE && y >= preliminarySurface; }
        public float sample(DensitySampler sampler) { return sampler.sampleValue(x,y,z); }
    }

    /** null means that the next rule should be tried. */
    @FunctionalInterface public interface Rule<S> { S apply(Context context); }

    public static <S> Rule<S> block(S block) { return c -> block; }

    public static <S> Rule<S> condition(Predicate<Context> test, Rule<S> rule) {
        return c -> test.test(c) ? rule.apply(c) : null;
    }

    public static <S> Rule<S> sequence(List<Rule<S>> rules) {
        var ordered = List.copyOf(rules);
        return c -> {
            for (var rule : ordered) {
                S state = rule.apply(c);
                if (state != null) return state;
            }
            return null;
        };
    }

    public static <S> Rule<S> bandlands(List<S> bands, DensitySampler offset) {
        var states = List.copyOf(bands);
        if (states.isEmpty()) throw new IllegalArgumentException("Empty bands");
        return c -> states.get(Math.floorMod(c.y + Math.round(offset.sampleValue(c.x,0,c.z)*4), states.size()));
    }

    public static Predicate<Context> noiseThreshold(DensitySampler noise, float min, float max) {
        return c -> {
            float value = c.sample(noise);
            return value >= min && value <= max;
        };
    }

    public static Predicate<Context> verticalGradient(PositionalRandomFactory random, int bottom, int top) {
        if (bottom >= top) throw new IllegalArgumentException("Empty gradient");
        return c -> c.y <= bottom || c.y < top && random.at(c.x,c.y,c.z).nextFloat() < (top-c.y)/(float)(top-bottom);
    }
}
