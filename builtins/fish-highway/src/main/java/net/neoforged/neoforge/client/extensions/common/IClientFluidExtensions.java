package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public interface IClientFluidExtensions {
    static IClientFluidExtensions of(FluidState state) { return of(state.getType()); }
    static IClientFluidExtensions of(Fluid value) { return RegisterClientExtensionsEvent.FLUIDS.get(value); }

    default String getStillTexture(FlowingFluid f) { return f.block().still; }
    default String getFlowingTexture(FlowingFluid f) { return f.block().flowing; }
    default int getTintColor(FlowingFluid f) { return f.block().tint; }
    default int getFogColor(FlowingFluid f) { return getTintColor(f); }
    default boolean renderOverlay() { return true; }
}
