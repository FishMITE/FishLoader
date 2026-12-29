package net.neoforged.neoforge.fluids;

import net.minecraft.Entity;
import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluid;

@FunctionalInterface
public interface InFluidPredicate<E extends Entity> {
    boolean test(E entity, Holder<Fluid> fluid, double height);
}
