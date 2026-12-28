package net.minecraft.world.attribute;

import net.minecraft.Vec3;

public sealed interface EnvironmentAttributeLayer<Value>
    permits EnvironmentAttributeLayer.Constant,
    EnvironmentAttributeLayer.Positional,
    EnvironmentAttributeLayer.TimeBased {
    @FunctionalInterface
    non-sealed interface Constant<Value> extends EnvironmentAttributeLayer<Value> {
        Value applyConstant(Value baseValue);
    }

    @FunctionalInterface
    non-sealed interface Positional<Value> extends EnvironmentAttributeLayer<Value> {
        Value applyPositional(Value baseValue, Vec3 pos, SpatialAttributeInterpolator biomeInterpolator);
    }

    @FunctionalInterface
    non-sealed interface TimeBased<Value> extends EnvironmentAttributeLayer<Value> {
        Value applyTimeBased(Value baseValue, int cacheTickId);
    }
}
