package net.neoforged.neoforge.transfer.fluid;

import net.minecraft.Item;
import net.minecraft.world.level.material.Fluid;

public final class RegisterFluidBucketsEvent extends net.neoforged.bus.api.Event
        implements net.neoforged.fml.event.IModBusEvent {
    RegisterFluidBucketsEvent() {}
    public void register(Item empty, Fluid fluid, Item filled) {
        BucketResourceHandler.bind(empty,fluid,filled);
    }
}
