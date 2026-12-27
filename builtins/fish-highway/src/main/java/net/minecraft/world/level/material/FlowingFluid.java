package net.minecraft.world.level.material;

import net.minecraft.Entity;
import net.minecraft.world.level.block.LiquidBlock;

public abstract class FlowingFluid extends Fluid {
    protected FlowingFluid(Properties properties) { super(properties); }
    public abstract LiquidBlock block();
    public FluidState getSource() { return defaultFluidState(); }
    public FluidState getFlowing(int amount) {
        if (amount<1 || amount>8) throw new IllegalArgumentException();
        return state(amount==8 ? 8 : 8-amount);
    }
    public void entityInside(Entity entity, double depth) {}
}
