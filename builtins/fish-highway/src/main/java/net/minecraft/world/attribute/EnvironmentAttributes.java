package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnvironmentAttributes {
    Codec<EnvironmentAttribute<?>> CODEC = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.byNameCodec();
}
