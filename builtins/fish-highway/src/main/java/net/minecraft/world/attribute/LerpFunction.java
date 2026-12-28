package net.minecraft.world.attribute;

@FunctionalInterface
public interface LerpFunction<T> {
    T apply(float alpha, T from, T to);

    static <T> LerpFunction<T> ofConstant() { return (a, from, to) -> a < 1 ? from : to; }
    static LerpFunction<Float> ofFloat() { return (a, from, to) -> from + (to - from) * a; }
}
