package net.neoforged.neoforge.client.extensions.common;

public final class RegisterClientExtensionsEvent extends net.neoforged.bus.api.Event implements net.neoforged.fml.event.IModBusEvent {
    public void registerFluidType(IClientFluidExtensions extensions, net.minecraft.world.level.material.FlowingFluid... fluids) {
        for (var fluid : fluids) IClientFluidExtensions.register(fluid, extensions);
    }
}
