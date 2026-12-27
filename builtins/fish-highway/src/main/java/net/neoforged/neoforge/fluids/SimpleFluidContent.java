package net.neoforged.neoforge.fluids;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

public record SimpleFluidContent(FluidResource resource, int amount) implements FluidInstance {
    public static final SimpleFluidContent EMPTY = new SimpleFluidContent(FluidResource.EMPTY, 0);
    public static final Codec<SimpleFluidContent> CODEC = FluidStack.OPTIONAL_CODEC.xmap(
            SimpleFluidContent::copyOf, SimpleFluidContent::copy);

    public SimpleFluidContent {
        if (amount < 0 || resource.isEmpty() != (amount == 0)) throw new IllegalArgumentException("Invalid fluid amount");
    }
    public static SimpleFluidContent copyOf(FluidStack stack) {
        return new SimpleFluidContent(FluidResource.of(stack), stack.getAmount());
    }
    public FluidStack copy() { return resource.toStack(amount); }
    public Fluid getFluid() { return resource.getFluid(); }
    public int getAmount() { return amount; }
    public boolean isEmpty() { return amount == 0; }
}
