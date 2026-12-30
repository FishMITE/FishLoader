package net.minecraft.world.attribute;

@FunctionalInterface
public interface LerpFunction<T> {
    T apply(float alpha, T from, T to);

    static <T> LerpFunction<T> ofStep(float threshold) {
        return (alpha, from, to) -> alpha >= threshold ? to : from;
    }
    static <T> LerpFunction<T> ofConstant() { return ofStep(1.0F); }
    static LerpFunction<Float> ofFloat() { return (a, from, to) -> from + (to - from) * a; }
}
