/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.registries.datamaps.builtin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

/// Data map value for [fluid temperatures][NeoForgeDataMaps#FLUID_TEMPERATURES].
///
/// @param kelvin The temperature of the fluid in Kelvin.
public record FluidTemperature(int kelvin) {
    public FluidTemperature {
        if (kelvin < 0) throw new IllegalArgumentException("Negative kelvin");
    }
    public static final Codec<FluidTemperature> KELVIN_CODEC = Codec.intRange(0, Integer.MAX_VALUE)
            .xmap(FluidTemperature::new, FluidTemperature::kelvin);
    public static final Codec<FluidTemperature> CODEC = Codec.withAlternative(
            RecordCodecBuilder.create(in -> in.group(
                    Codec.intRange(0, Integer.MAX_VALUE).fieldOf("temperature").forGetter(FluidTemperature::kelvin)).apply(in, FluidTemperature::new)),
            KELVIN_CODEC);
    public static final int WATER_TEMPERATURE = 300;
    public static final int LAVA_TEMPERATURE = 1300;

    /// {@return the temperature of the fluid in degree Celcius}
    public int celcius() {
        return kelvin - 273;
    }

    /// {@return the temperature of the fluid in degree Fahrenheit}
    public int fahrenheit() {
        return Math.round(celcius() * 9F / 5F + 32);
    }

    static void buildClientDefaults(BiConsumer<ResourceKey<Fluid>, FluidTemperature> appender) {
        appender.accept(ResourceKey.create(Registries.FLUID, Identifier.withDefaultNamespace("water")), new FluidTemperature(WATER_TEMPERATURE));
        appender.accept(ResourceKey.create(Registries.FLUID, Identifier.withDefaultNamespace("flowing_water")), new FluidTemperature(WATER_TEMPERATURE));
        appender.accept(ResourceKey.create(Registries.FLUID, Identifier.withDefaultNamespace("lava")), new FluidTemperature(LAVA_TEMPERATURE));
        appender.accept(ResourceKey.create(Registries.FLUID, Identifier.withDefaultNamespace("flowing_lava")), new FluidTemperature(LAVA_TEMPERATURE));
    }
}
