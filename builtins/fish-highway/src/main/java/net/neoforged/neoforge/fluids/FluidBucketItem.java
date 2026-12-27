package net.neoforged.neoforge.fluids;

import net.minecraft.Item;
import net.minecraft.Item$Properties;
import net.minecraft.world.level.material.Fluid;

public class FluidBucketItem extends Item {
    @Override public net.minecraft.IBehaviorDispenseItem getDispenserBehavior() {
        return new net.neoforged.neoforge.transfer.fluid.FluidDispenser();
    }
    public final java.util.function.Supplier<? extends Fluid> fluid;
    public FluidBucketItem(java.util.function.Supplier<? extends Fluid> fluid, Item$Properties properties) {
        super(properties.stacksTo(1));
        this.fluid = fluid;
    }
}
