package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import net.minecraft.world.attribute.modifier.AttributeModifier;

public record AttributeType<T>(Codec<T> valueCodec, LerpFunction<T> keyframeLerp) {
    public static <T> AttributeType<T> ofNotInterpolated(Codec<T> codec) {
        return new AttributeType<>(codec, LerpFunction.ofConstant());
    }

    public void checkAllowedModifier(AttributeModifier<T, ?> modifier) {
        if (modifier != AttributeModifier.OVERRIDE) throw new IllegalArgumentException("Only override tracks supported");
    }
}
