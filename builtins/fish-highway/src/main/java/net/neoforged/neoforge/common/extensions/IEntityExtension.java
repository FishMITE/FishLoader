package net.neoforged.neoforge.common.extensions;

import net.minecraft.Entity;
import net.neoforged.neoforge.capabilities.EntityCapability;

public interface IEntityExtension {
    default boolean isInFluid(net.minecraft.world.level.material.Fluid fluid) {
        return getFluidHeight(fluid)>0;
    }
    default boolean isInFluid(net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> tag) {
        return net.neoforged.neoforge.fluids.FluidContact.matches((Entity)this,tag);
    }
    default double getFluidHeight(net.minecraft.world.level.material.Fluid fluid) {
        return net.neoforged.neoforge.fluids.FluidContact.depth((Entity)this,fluid);
    }
    default net.minecraft.world.level.material.Fluid getEyeInFluid() {
        return net.neoforged.neoforge.fluids.FluidContact.eye((Entity)this);
    }
    default <T, C> T getCapability(EntityCapability<T, C> capability, C context) {
        return capability.getCapability((Entity) this, context);
    }

    default <T> T getCapability(EntityCapability<T, Void> capability) {
        return capability.getCapability((Entity) this, null);
    }

    default boolean shouldRiderSit() { return true; }
    default boolean canRiderInteract() { return true; }
}
