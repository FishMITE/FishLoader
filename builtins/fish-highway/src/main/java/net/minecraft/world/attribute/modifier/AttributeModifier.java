package net.minecraft.world.attribute.modifier;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.LerpFunction;

public interface AttributeModifier<T, A> {
    T apply(T previous, A argument);
    LerpFunction<A> argumentKeyframeLerp(EnvironmentAttribute<T> attribute);

    AttributeModifier<Object, Object> OVERRIDE = new AttributeModifier<>() {
        public Object apply(Object previous, Object argument) { return argument; }
        public LerpFunction<Object> argumentKeyframeLerp(EnvironmentAttribute<Object> attribute) {
            return attribute.type().keyframeLerp();
        }
    };

    @SuppressWarnings("unchecked")
    static <T> AttributeModifier<T, T> override() { return (AttributeModifier<T, T>) OVERRIDE; }
}
