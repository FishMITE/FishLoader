package net.neoforged.neoforge.fluids;

import net.minecraft.world.level.material.Fluid;

public interface FluidInstance {
    int BUCKET_VOLUME = 1000;
    Fluid getFluid();
    int getAmount();
    default int amount() { return getAmount(); }
    default net.minecraft.core.Holder<Fluid> typeHolder() {
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.wrapAsHolder(getFluid());
    }
    boolean isEmpty();
}
